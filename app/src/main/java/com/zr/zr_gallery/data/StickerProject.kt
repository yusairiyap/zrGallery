package com.zr.zr_gallery.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.zr.zr_gallery.model.CutoutParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Everything needed to open a sticker in the maker again: the picture it
 * was cut from (all photos side by side for a multi-photo sticker), the
 * cut-out's confidence, the brush strokes and the slider values.
 * Kept next to the sticker's PNG, so editing works even if the photos are gone.
 */
class StickerProject(
    val source: Bitmap,
    /** 0 to 255 per pixel. */
    val confidence: ByteArray,
    val paint: ByteArray,
    val ai: Boolean,
    val params: CutoutParams,
    /** Slider values in 1000 px units, as the maker shows them. */
    val sliders: Map<String, Float>,
    /** Left and right edge of each photo in [source], for "main subject only" per photo. */
    val regions: List<IntArray>,
) {
    companion object {
        suspend fun save(dir: File, p: StickerProject) = withContext(Dispatchers.IO) {
            File(dir, "source.png").outputStream().use { p.source.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir, "confidence.bin").writeBytes(deflate(p.confidence))
            File(dir, "paint.bin").writeBytes(deflate(p.paint))
            val meta = JSONObject()
                .put("w", p.source.width).put("h", p.source.height)
                .put("ai", p.ai)
                .put("threshold", p.params.threshold.toDouble())
                .put("keepLargest", p.params.keepLargest)
                .put("outlineColor", p.params.outlineColor)
                .put("sliders", JSONObject().apply { p.sliders.forEach { (k, v) -> put(k, v.toDouble()) } })
                .put("regions", JSONArray().apply { p.regions.forEach { put(JSONArray().put(it[0]).put(it[1])) } })
            File(dir, "meta.json").writeText(meta.toString())
        }

        suspend fun load(dir: File): StickerProject? = withContext(Dispatchers.IO) {
            try {
                val meta = JSONObject(File(dir, "meta.json").readText())
                val w = meta.getInt("w")
                val h = meta.getInt("h")
                val src = BitmapFactory.decodeFile(File(dir, "source.png").path, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inMutable = false
                }) ?: return@withContext null
                if (src.width != w || src.height != h) return@withContext null
                val conf = inflate(File(dir, "confidence.bin").readBytes(), w * h)
                val paint = inflate(File(dir, "paint.bin").readBytes(), w * h)
                val sliders = meta.optJSONObject("sliders")?.let { j -> j.keys().asSequence().associateWith { j.getDouble(it).toFloat() } } ?: emptyMap()
                val regions = meta.optJSONArray("regions")?.let { a ->
                    List(a.length()) { i -> a.getJSONArray(i).let { intArrayOf(it.getInt(0), it.getInt(1)) } }
                } ?: listOf(intArrayOf(0, w - 1))
                StickerProject(
                    src, conf, paint, meta.optBoolean("ai", true),
                    CutoutParams(
                        threshold = meta.optDouble("threshold", 0.5).toFloat(),
                        keepLargest = meta.optBoolean("keepLargest", true),
                        outlineColor = meta.optInt("outlineColor", 0xFFFFFFFF.toInt()),
                    ),
                    sliders, regions,
                )
            } catch (_: Exception) {
                null
            }
        }

        private fun deflate(data: ByteArray): ByteArray {
            val d = Deflater(Deflater.BEST_SPEED)
            d.setInput(data)
            d.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (!d.finished()) out.write(buf, 0, d.deflate(buf))
            d.end()
            return out.toByteArray()
        }

        private fun inflate(data: ByteArray, size: Int): ByteArray {
            val i = Inflater()
            i.setInput(data)
            val out = ByteArray(size)
            var n = 0
            while (n < size && !i.finished()) {
                val got = i.inflate(out, n, size - n)
                if (got == 0 && (i.needsInput() || i.needsDictionary())) break
                n += got
            }
            i.end()
            return out
        }
    }
}
