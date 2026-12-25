package com.zr.zr_gallery.ui.sticker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.os.Build
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.decodeUpright
import com.zr.zr_gallery.model.AnimatedWebp
import com.zr.zr_gallery.model.Cutout
import com.zr.zr_gallery.model.GifEncoder
import com.zr.zr_gallery.model.boomerang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How an animated sticker or GIF looks. */
data class AnimateLook(
    /** whole, square, round (corners), circle or cutout. */
    val shape: String = "whole",
    val outline: Boolean = true,
    val caption: String = "",
    val speed: Float = 1f,
    /** Plays forwards, then backwards. */
    val boomerang: Boolean = false,
)

/** One picture of the animation as it came from the video, GIF or photo, and how long it stays. */
class RawFrame(val bitmap: Bitmap, val durationMs: Int, /** Subject cut-out, one value per pixel. */ var mask: FloatArray? = null)

/** Turns part of a video, a GIF or a row of photos into an animated sticker or GIF. All on the phone. */
object AnimateMaker {
    /** WhatsApp's rules for animated stickers. */
    const val SIZE = 512
    const val MAX_BYTES = 500 * 1024
    const val MAX_MS = 10_000
    const val MAX_FRAMES = 60

    private fun argb(b: Bitmap): Bitmap = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false).also { b.recycle() }

    private fun shrink(b: Bitmap, maxPx: Int): Bitmap {
        val k = maxPx.toFloat() / max(b.width, b.height)
        if (k >= 1f) return b
        return Bitmap.createScaledBitmap(b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true).also { if (it !== b) b.recycle() }
    }

    /** Pictures from [fromMs] to [toMs] of a video, [fps] a second. */
    suspend fun fromVideo(context: Context, item: MediaItem, fromMs: Long, toMs: Long, fps: Int, progress: (Float) -> Unit): List<RawFrame> = withContext(Dispatchers.IO) {
        val len = (toMs - fromMs).coerceIn(100, MAX_MS.toLong())
        val n = (len * fps / 1000).toInt().coerceIn(2, MAX_FRAMES)
        val each = (len / n).toInt()
        val out = ArrayList<RawFrame>(n)
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, item.uri)
            for (i in 0 until n) {
                coroutineContext.ensureActive()
                val at = (fromMs + len * i / n) * 1000
                r.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST, SIZE, SIZE)?.let { out += RawFrame(shrink(argb(it), SIZE), each) }
                progress((i + 1f) / n)
            }
        } finally {
            r.release()
        }
        out
    }

    /** Every picture of a GIF, or evenly spread ones when it has a lot. */
    @Suppress("DEPRECATION")
    suspend fun fromGif(context: Context, item: MediaItem, fps: Int, progress: (Float) -> Unit): List<RawFrame> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(item.uri)?.use { it.readBytes() } ?: return@withContext emptyList()
        val movie = android.graphics.Movie.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext emptyList()
        val len = movie.duration().let { if (it <= 0) 1000 else it }.coerceAtMost(MAX_MS)
        val n = (len * fps / 1000).coerceIn(2, MAX_FRAMES)
        val k = min(1f, SIZE.toFloat() / max(movie.width(), movie.height()).coerceAtLeast(1))
        val w = max(1, (movie.width() * k).roundToInt()); val h = max(1, (movie.height() * k).roundToInt())
        List(n) { i ->
            coroutineContext.ensureActive()
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(k, k)
            movie.setTime(len * i / n)
            movie.draw(c, 0f, 0f)
            progress((i + 1f) / n)
            RawFrame(b, len / n)
        }
    }

    /** One picture per photo. */
    suspend fun fromPhotos(context: Context, items: List<MediaItem>, eachMs: Int, progress: (Float) -> Unit): List<RawFrame> = withContext(Dispatchers.IO) {
        val some = items.take(MAX_FRAMES)
        some.mapIndexedNotNull { i, it ->
            coroutineContext.ensureActive()
            val b = decodeUpright(context, it, SIZE)
            progress((i + 1f) / some.size)
            b?.let { RawFrame(shrink(argb(it), SIZE), eachMs) }
        }
    }

    /** The order and time of each picture with the speed, back-and-forth and 10-second limit worked in. */
    fun timeline(raw: List<RawFrame>, look: AnimateLook): List<Pair<Int, Int>> {
        val order = if (look.boomerang) boomerang(raw.size) else raw.indices.toList()
        val list = order.map { it to (raw[it].durationMs / look.speed).roundToInt().coerceAtLeast(16) }
        val total = list.sumOf { it.second }
        if (total <= MAX_MS) return list
        val k = (MAX_MS - 50f) / total
        return list.map { it.first to (it.second * k).toInt().coerceAtLeast(16) }
    }

    /** Shape of the finished picture: stickers are square; a GIF keeps the shape of what it was made from. */
    fun gifSize(raw: RawFrame, look: AnimateLook, side: Int): Pair<Int, Int> {
        if (look.shape != "whole" && look.shape != "round") return side to side
        val k = side.toFloat() / max(raw.bitmap.width, raw.bitmap.height)
        return max(2, (raw.bitmap.width * k).roundToInt()) to max(2, (raw.bitmap.height * k).roundToInt())
    }

    /** A picture the subject wasn't found in borrows the nearest cut-out instead of flashing up whole. */
    fun fillGaps(raw: List<RawFrame>) {
        for (i in raw.indices) if (raw[i].mask == null) {
            raw[i].mask = raw.indices.filter { raw[it].mask != null && raw[it].mask!!.size == raw[i].bitmap.width * raw[i].bitmap.height }.minByOrNull { kotlin.math.abs(it - i) }?.let { raw[it].mask }
        }
    }

    /** Draws [f] with [look] into a see-through picture of [w] x [h]. */
    fun compose(f: RawFrame, look: AnimateLook, w: Int, h: Int, margin: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val src = f.bitmap
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val inner = RectF(margin.toFloat(), margin.toFloat(), (w - margin).toFloat(), (h - margin).toFloat())
        val mask = f.mask
        if (look.shape == "cutout" && mask != null) {
            val cut = cutOut(src, mask, look.outline)
            val k = min(inner.width() / cut.width, inner.height() / cut.height)
            c.drawBitmap(cut, null, centred(inner, cut.width * k, cut.height * k), paint)
            cut.recycle()
        } else {
            val fill = look.shape == "square" || look.shape == "circle"
            val kx = inner.width() / src.width; val ky = inner.height() / src.height
            val k = if (fill) max(kx, ky) else min(kx, ky)
            val at = centred(inner, src.width * k, src.height * k)
            paint.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(at.left, at.top) })
            }
            val box = if (fill) inner else at
            when (look.shape) {
                "circle" -> c.drawOval(box, paint)
                "whole" -> c.drawRect(box, paint)
                else -> { val r = min(box.width(), box.height()) * 0.12f; c.drawRoundRect(box, r, r, paint) }
            }
        }
        if (look.caption.isNotBlank()) caption(c, look.caption.trim(), w, h)
        return out
    }

    private fun centred(box: RectF, w: Float, h: Float) =
        RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)

    private fun cutOut(src: Bitmap, mask: FloatArray, outline: Boolean): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val a = FloatArray(mask.size) { ((mask[it] - 0.35f) / 0.3f).coerceIn(0f, 1f) }
        val r = max(3, max(w, h) / 70)
        val around = if (outline) Cutout.blur(Cutout.spread(a, w, h, r, true), w, h, 1) else null
        for (i in px.indices) {
            val top = a[i]; val under = around?.get(i) ?: 0f
            val alpha = top + under * (1 - top)
            if (alpha <= 0f) { px[i] = 0; continue }
            fun ch(s: Int) = ((((px[i] shr s) and 255) * top + 255 * under * (1 - top)) / alpha).toInt().coerceIn(0, 255)
            px[i] = ((alpha * 255).toInt() shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun caption(c: Canvas, text: String, w: Int, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); textSize = h * 0.15f }
        val room = w * 0.92f
        val wide = p.measureText(text)
        if (wide > room) p.textSize = (p.textSize * room / wide).coerceAtLeast(h * 0.05f)
        val y = h * 0.955f - p.descent() * 0.6f
        p.style = Paint.Style.STROKE; p.strokeWidth = p.textSize * 0.2f; p.strokeJoin = Paint.Join.ROUND; p.color = Color.BLACK
        c.drawText(text, w / 2f, y, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        c.drawText(text, w / 2f, y, p)
    }

    /**
     * An animated 512 x 512 WebP small enough for WhatsApp. Lowers the
     * quality first, then leaves out every other picture.
     */
    suspend fun sticker(raw: List<RawFrame>, look: AnimateLook, progress: (Float) -> Unit): ByteArray = withContext(Dispatchers.Default) {
        var plan = timeline(raw, look)
        val done = HashMap<Int, Bitmap>()
        try {
            var best: ByteArray? = null
            var round = 0
            while (true) {
                for (q in if (round == 0) listOf(80, 62, 46, 32) else listOf(50, 32, 20)) {
                    val packed = HashMap<Int, ByteArray>()
                    val need = plan.map { it.first }.distinct()
                    for ((n, i) in need.withIndex()) {
                        coroutineContext.ensureActive()
                        val b = done.getOrPut(i) { compose(raw[i], look, SIZE, SIZE, 8) }
                        packed[i] = webp(b, q)
                        progress((n + 1f) / need.size)
                        // Already too big: no need to pack the rest at this quality.
                        if (packed.values.sumOf { it.size } > MAX_BYTES) break
                    }
                    if (packed.size < need.size) continue
                    val file = AnimatedWebp.join(SIZE, SIZE, plan.map { AnimatedWebp.Frame(packed.getValue(it.first), it.second) })
                    if (file.size <= MAX_BYTES) { best = file; break }
                }
                if (best != null) break
                check(plan.size > 3) { "Can't make it small enough" }
                plan = plan.chunked(2).map { p -> p[0].first to p.sumOf { it.second } }
                round++
            }
            best!!
        } finally {
            done.values.forEach { it.recycle() }
        }
    }

    @Suppress("DEPRECATION")
    private fun webp(b: Bitmap, q: Int): ByteArray = ByteArrayOutputStream().also {
        b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, q, it)
    }.toByteArray()

    /** The still shown wherever the animation can't play. */
    fun poster(raw: List<RawFrame>, look: AnimateLook): ByteArray {
        val b = compose(raw.first(), look, SIZE, SIZE, 8)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray()
    }

    /** Writes a GIF, [side] pixels on its longer side. */
    suspend fun gif(raw: List<RawFrame>, look: AnimateLook, side: Int, to: File, progress: (Float) -> Unit) = withContext(Dispatchers.Default) {
        val plan = timeline(raw, look)
        val (w, h) = gifSize(raw.first(), look, side)
        val px = IntArray(w * h)
        to.outputStream().buffered(1 shl 16).use { out ->
            val g = GifEncoder(out, w, h)
            for ((n, f) in plan.withIndex()) {
                coroutineContext.ensureActive()
                val b = compose(raw[f.first], look, w, h, 0)
                b.getPixels(px, 0, w, 0, 0, w, h)
                b.recycle()
                g.frame(px, f.second)
                progress((n + 1f) / plan.size)
            }
            g.finish()
        }
    }
}
