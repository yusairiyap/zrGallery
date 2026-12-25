package com.zr.zr_gallery.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.EditDoc
import com.zr.zr_gallery.model.EditMath
import com.zr.zr_gallery.model.Fill
import com.zr.zr_gallery.model.Focus
import com.zr.zr_gallery.model.FocusMath
import com.zr.zr_gallery.model.Geometry
import com.zr.zr_gallery.model.Heal
import com.zr.zr_gallery.model.Inpaint
import com.zr.zr_gallery.model.LightMap
import com.zr.zr_gallery.model.Mask
import com.zr.zr_gallery.model.TextItem
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.effectiveVignette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Draws an [EditDoc] with Android's canvas. The same code draws the live
 * preview (small picture, on screen) and the saved photo (full size), so
 * what you see is what you save.
 */
object EditRender {
    /** Decodes [uri] the way it is shown, as a changeable software bitmap no bigger than [maxLong] and [maxArea]. */
    suspend fun decode(ctx: Context, uri: Uri, maxLong: Int = Int.MAX_VALUE, maxArea: Long = Long.MAX_VALUE): Bitmap =
        withContext(Dispatchers.IO) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { dec, info, _ ->
                val w = info.size.width; val h = info.size.height
                var k = 1.0
                val long = max(w, h)
                if (long > maxLong) k = maxLong.toDouble() / long
                val area = w.toLong() * h
                if (area * k * k > maxArea) k = sqrt(maxArea.toDouble() / area)
                if (k < 1.0) dec.setTargetSize(max(1, (w * k).roundToInt()), max(1, (h * k).roundToInt()))
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                dec.isMutableRequired = true
                dec.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }.let { if (it.config == Bitmap.Config.ARGB_8888 && it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }
        }

    /** How big a photo can be decoded for saving without running out of memory. */
    fun saveArea(): Long {
        val max = Runtime.getRuntime().maxMemory()
        return (max / 14).coerceIn(4_000_000L, 64_000_000L)
    }

    /** Goes through [bmp] a band of rows at a time, so big photos don't need a second full copy. */
    private inline fun bands(bmp: Bitmap, work: (buf: IntArray, rows: Int, y0: Int, top: Int) -> Unit) {
        val w = bmp.width; val h = bmp.height
        val band = 256
        var prev: IntArray? = null
        var y0 = 0
        while (y0 < h) {
            val y1 = minOf(h, y0 + band)
            // One extra row above and below, for work that looks at neighbours.
            val top = if (y0 > 0) 1 else 0
            val bottom = if (y1 < h) 1 else 0
            val rows = (y1 - y0) + top + bottom
            val buf = IntArray(w * rows)
            if (top == 1) System.arraycopy(prev!!, 0, buf, 0, w)
            bmp.getPixels(buf, top * w, w, 0, y0, w, (y1 - y0) + bottom)
            // The last real row, before it is changed, for the next band.
            val last = IntArray(w)
            System.arraycopy(buf, (top + (y1 - y0) - 1) * w, last, 0, w)
            work(buf, rows, y0, top)
            bmp.setPixels(buf, top * w, w, 0, y0, w, y1 - y0)
            prev = last
            y0 = y1
        }
    }

    /** The pixels of a smaller copy, [long] pixels on its longer side, halved step by step so nothing is skipped. */
    private fun small(bmp: Bitmap, long: Int): Triple<IntArray, Int, Int> {
        val k = minOf(1f, long.toFloat() / max(bmp.width, bmp.height))
        val w = max(1, (bmp.width * k).roundToInt()); val h = max(1, (bmp.height * k).roundToInt())
        var cur = bmp
        while (cur.width >= w * 3 && cur.height >= h * 3) {
            val next = Bitmap.createScaledBitmap(cur, cur.width / 2, cur.height / 2, true)
            if (cur !== bmp) cur.recycle()
            cur = next
        }
        val out = Bitmap.createScaledBitmap(cur, w, h, true)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        if (cur !== bmp && cur !== out) cur.recycle()
        if (out !== bmp) out.recycle()
        return Triple(px, w, h)
    }

    /** Rubs out [heals] from [bmp] in place, oldest first. */
    fun heal(bmp: Bitmap, heals: List<Heal>) {
        for (s in heals) {
            val (x0, y0, x1, y1) = Inpaint.region(s, bmp.width, bmp.height) ?: continue
            val w = x1 - x0; val h = y1 - y0
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, x0, y0, w, h)
            Inpaint.healRegion(px, w, h, x0, y0, bmp.width, bmp.height, s)
            bmp.setPixels(px, 0, w, x0, y0, w, h)
        }
    }

    /** Applies the colour work of [tone] and then [focus] to [bmp] in place. [subject] is what the phone found, if asked. */
    fun develop(bmp: Bitmap, tone: Tone, focus: Focus, subject: Mask?) {
        val w = bmp.width; val h = bmp.height
        if (tone != Tone()) {
            val light = if (tone.clarity != 0f) small(bmp, 300).let { (px, sw, sh) -> LightMap.of(px, sw, sh) } else null
            bands(bmp) { buf, rows, y0, top -> ColorMath.apply(buf, w, rows, tone, light, y0 - top, h) }
        }
        if (focus.isOn && (focus.shape != "subject" || subject != null)) {
            val blurred = if (focus.effect == "blur") small(bmp, 500).let { (px, sw, sh) -> FocusMath.blur(px, sw, sh, focus, subject) } else null
            bands(bmp) { buf, rows, y0, top -> FocusMath.apply(buf, w, rows, y0 - top, h, focus, subject, blurred) }
        }
    }

    /** A tiny copy for the blurred fill behind perspective. */
    fun blurSeed(bmp: Bitmap): Bitmap {
        val k = 24f / max(bmp.width, bmp.height)
        val s1 = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * k * 2).roundToInt()), max(1, (bmp.height * k * 2).roundToInt()), true)
        val s2 = Bitmap.createScaledBitmap(s1, max(1, (bmp.width * k).roundToInt()), max(1, (bmp.height * k).roundToInt()), true)
        if (s1 !== s2) s1.recycle()
        return s2
    }

    private val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    fun matrix(values: FloatArray) = Matrix().apply { setValues(values) }

    /**
     * Draws [bmp] (the source, already toned) onto the canvas area
     * (0,0)-(cw,ch) with [g]'s turns, flips and perspective, filling the
     * empty corners as [g] says.
     */
    fun drawGeometry(c: Canvas, bmp: Bitmap, g: Geometry, blur: Bitmap?) {
        val sw = bmp.width.toFloat(); val sh = bmp.height.toFloat()
        val (cwI, chI) = g.canvasSize(bmp.width, bmp.height)
        val cw = cwI.toFloat(); val ch = chI.toFloat()
        val m = matrix(EditMath.full(g, sw, sh))
        if (g.hasPerspective) {
            when (g.fill) {
                Fill.Mirror, Fill.Stretch -> {
                    val mode = if (g.fill == Fill.Mirror) Shader.TileMode.MIRROR else Shader.TileMode.CLAMP
                    val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                    p.shader = BitmapShader(bmp, mode, mode).also { it.setLocalMatrix(m) }
                    c.drawRect(0f, 0f, cw, ch, p)
                    return
                }
                Fill.Blur -> {
                    if (blur != null) {
                        val o = matrix(EditMath.orientation(g, blur.width.toFloat(), blur.height.toFloat()))
                        val (bw, bh) = g.canvasSize(blur.width, blur.height)
                        // Cover the canvas, a little larger so the soft edge never shows.
                        val k = max(cw / bw, ch / bh) * 1.12f
                        o.postScale(k, k)
                        o.postTranslate((cw - bw * k) / 2f, (ch - bh * k) / 2f)
                        c.drawBitmap(blur, o, filterPaint)
                        c.drawColor(Color.argb(40, 0, 0, 0))
                    } else c.drawColor(Color.BLACK)
                }
                Fill.White -> c.drawColor(Color.WHITE)
                Fill.Black, Fill.Crop -> c.drawColor(Color.BLACK)
            }
        }
        c.drawBitmap(bmp, m, filterPaint)
    }

    private var grainTile: Bitmap? = null

    private fun grain(): Bitmap = grainTile ?: run {
        val n = 192
        val r = Random(7)
        val px = IntArray(n * n) {
            val v = (128 + r.nextGaussian() * 46).roundToInt().coerceIn(0, 255)
            Color.argb(255, v, v, v)
        }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).also { grainTile = it }
    }

    /**
     * Draws what sits on top of the photo: vignette and grain over the
     * [crop] (canvas parts), then pen lines and text. Canvas size [cw] x [ch].
     */
    fun drawOverlays(c: Canvas, doc: EditDoc, cw: Float, ch: Float, crop: Crop) {
        val left = crop.l * cw; val top = crop.t * ch
        val w = crop.w * cw; val h = crop.h * ch
        val v = effectiveVignette(doc.tone)
        if (v != 0f && w > 0f && h > 0f) {
            val cx = left + w / 2; val cy = top + h / 2
            val radius = hypot(w, h) / 2f
            val color = if (v > 0f) Color.argb((v.coerceAtMost(1f) * 215).roundToInt(), 0, 0, 0)
            else Color.argb((-v * 180).roundToInt(), 255, 255, 255)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            p.shader = RadialGradient(cx, cy, radius, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, color), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(left, top, left + w, top + h, p)
        }
        if (doc.tone.grain > 0f && w > 0f) {
            val p = Paint()
            val shader = BitmapShader(grain(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            val k = max(1f, max(w, h) / 1400f)
            shader.setLocalMatrix(Matrix().apply { setScale(k, k) })
            p.shader = shader
            p.alpha = (doc.tone.grain * 110).roundToInt().coerceIn(0, 255)
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
            c.drawRect(left, top, left + w, top + h, p)
        }
        val long = max(cw, ch)
        for (s in doc.strokes) {
            if (s.points.size < 2) continue
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = s.width * long
                strokeCap = if (s.highlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = s.color
                alpha = ((if (s.highlighter) 0.45f else 1f) * s.alpha * 255).roundToInt()
            }
            val path = Path()
            path.moveTo(s.points[0] * cw, s.points[1] * ch)
            if (s.points.size == 2) path.lineTo(s.points[0] * cw + 0.01f, s.points[1] * ch)
            var i = 2
            while (i + 1 < s.points.size) {
                // Smooth through the midpoints.
                val x0 = s.points[i - 2] * cw; val y0 = s.points[i - 1] * ch
                val x1 = s.points[i] * cw; val y1 = s.points[i + 1] * ch
                path.quadTo(x0, y0, (x0 + x1) / 2, (y0 + y1) / 2)
                i += 2
            }
            path.lineTo(s.points[s.points.size - 2] * cw, s.points[s.points.size - 1] * ch)
            c.drawPath(path, p)
        }
        for (t in doc.texts) drawText(c, t, cw, ch)
    }

    fun textPaint(t: TextItem, long: Float) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = t.size * long
        typeface = Typeface.create(Typeface.SANS_SERIF, if (t.bold) Typeface.BOLD else Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
        color = t.color
    }

    /** The text's box before turning, centred on (0,0), in canvas pixels. */
    fun textBox(t: TextItem, cw: Float, ch: Float): RectF {
        val p = textPaint(t, max(cw, ch))
        val lines = t.text.split('\n')
        val lineH = p.textSize * 1.22f
        val width = lines.maxOf { p.measureText(it) }
        val pad = p.textSize * 0.35f
        val height = lineH * lines.size
        return RectF(-width / 2 - pad, -height / 2 - pad * 0.6f, width / 2 + pad, height / 2 + pad * 0.6f)
    }

    fun drawText(c: Canvas, t: TextItem, cw: Float, ch: Float) {
        if (t.text.isBlank()) return
        val long = max(cw, ch)
        val p = textPaint(t, long)
        val lines = t.text.split('\n')
        val lineH = p.textSize * 1.22f
        val box = textBox(t, cw, ch)
        c.save()
        c.translate(t.x * cw, t.y * ch)
        c.rotate(t.rotation)
        if (t.style == 2) {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                // A dark box behind light text, a light box behind dark text.
                val light = Color.luminance(t.color) > 0.5f
                color = if (light) Color.argb(150, 0, 0, 0) else Color.argb(220, 255, 255, 255)
            }
            c.drawRoundRect(box, p.textSize * 0.3f, p.textSize * 0.3f, bg)
        }
        val fm = p.fontMetrics
        val firstBaseline = -lineH * lines.size / 2f + (lineH - (fm.descent - fm.ascent)) / 2f - fm.ascent
        for ((i, line) in lines.withIndex()) {
            val y = firstBaseline + i * lineH
            when (t.style) {
                1 -> p.setShadowLayer(p.textSize * 0.09f, 0f, p.textSize * 0.03f, Color.argb(170, 0, 0, 0))
                3 -> {
                    val o = Paint(p).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = p.textSize * 0.12f
                        strokeJoin = Paint.Join.ROUND
                        color = if (Color.luminance(t.color) > 0.5f) Color.BLACK else Color.WHITE
                    }
                    c.drawText(line, 0f, y, o)
                }
            }
            c.drawText(line, 0f, y, p)
        }
        c.restore()
    }

    /** Draws the whole edit of [toned] (full canvas, no crop). */
    fun drawAll(c: Canvas, toned: Bitmap, doc: EditDoc, blur: Bitmap?) {
        val (cw, ch) = doc.geometry.canvasSize(toned.width, toned.height)
        drawGeometry(c, toned, doc.geometry, blur)
        val crop = EditMath.effectiveCrop(doc.geometry, cw.toFloat(), ch.toFloat())
        drawOverlays(c, doc, cw.toFloat(), ch.toFloat(), crop)
    }

    /** The saved picture: the full-size photo with every change, cropped. */
    suspend fun export(ctx: Context, uri: Uri, doc: EditDoc, subject: Mask? = null): Bitmap = withContext(Dispatchers.Default) {
        val src = decode(ctx, uri, maxArea = saveArea())
        heal(src, doc.heals)
        develop(src, doc.tone, doc.focus, subject)
        val blur = if (doc.geometry.fill == Fill.Blur) blurSeed(src) else null
        val g = doc.geometry
        val (cwI, chI) = g.canvasSize(src.width, src.height)
        val cw = cwI.toFloat(); val ch = chI.toFloat()
        val crop = EditMath.effectiveCrop(g, cw, ch)
        val ow = max(1, (crop.w * cw).roundToInt()); val oh = max(1, (crop.h * ch).roundToInt())
        val out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.BLACK)
        c.translate(-crop.l * cw, -crop.t * ch)
        drawGeometry(c, src, g, blur)
        drawOverlays(c, doc, cw, ch, crop)
        src.recycle()
        blur?.recycle()
        out
    }
}
