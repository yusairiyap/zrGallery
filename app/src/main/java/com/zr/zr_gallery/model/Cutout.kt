package com.zr.zr_gallery.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the sticker maker's sliders and switches are set to. */
data class CutoutParams(
    /** How sure the cut-out has to be that a pixel is the subject, 0.1 to 0.9. */
    val threshold: Float = 0.5f,
    /** Drop small separate bits and keep the biggest shape. */
    val keepLargest: Boolean = true,
    /** Grows (+) or shrinks (-) the edge, in pixels. */
    val grow: Int = 0,
    /** Softens the edge, in pixels. */
    val feather: Int = 1,
    /** Outline width in pixels, 0 for none. */
    val outline: Int = 0,
    /** Outline colour as ARGB. */
    val outlineColor: Int = 0xFFFFFFFF.toInt(),
)

/**
 * The maths behind the sticker maker, on plain arrays so it can be tested
 * without a phone. Alpha masks are FloatArrays of 0 (see-through) to 1
 * (solid), one per pixel, row by row.
 */
object Cutout {
    /** Empty space kept around the picture so an outline has room. */
    const val PAD = 40

    /** Turns a confidence mask into alpha with a soft step around [t]. */
    fun baseAlpha(conf: FloatArray, t: Float): FloatArray {
        val lo = t - 0.1f
        val out = FloatArray(conf.size)
        for (i in conf.indices) out[i] = ((conf[i] - lo) / 0.2f).coerceIn(0f, 1f)
        return out
    }

    /** Keeps only the biggest connected solid shape. Works in place and returns [a]. */
    fun keepLargest(a: FloatArray, w: Int, h: Int): FloatArray {
        val n = w * h
        val label = IntArray(n)
        val queue = IntArray(n)
        var next = 0
        var best = 0
        var bestSize = 0
        for (start in 0 until n) {
            if (label[start] != 0 || a[start] < 0.5f) continue
            next++
            var head = 0
            var tail = 0
            queue[tail++] = start
            label[start] = next
            while (head < tail) {
                val i = queue[head++]
                val x = i % w
                val y = i / w
                if (x > 0) { val j = i - 1; if (label[j] == 0 && a[j] >= 0.5f) { label[j] = next; queue[tail++] = j } }
                if (x < w - 1) { val j = i + 1; if (label[j] == 0 && a[j] >= 0.5f) { label[j] = next; queue[tail++] = j } }
                if (y > 0) { val j = i - w; if (label[j] == 0 && a[j] >= 0.5f) { label[j] = next; queue[tail++] = j } }
                if (y < h - 1) { val j = i + w; if (label[j] == 0 && a[j] >= 0.5f) { label[j] = next; queue[tail++] = j } }
            }
            if (tail > bestSize) { bestSize = tail; best = next }
        }
        if (best == 0) return a
        // Faint pixels next to the kept shape stay; faint pixels near dropped bits go.
        val keep = BooleanArray(n)
        for (i in 0 until n) keep[i] = label[i] == best
        val near = dilate(keep, w, h, 2)
        for (i in 0 until n) if (!near[i]) a[i] = 0f
        return a
    }

    /**
     * [keepLargest] for each photo of a multi-photo sticker on its own:
     * [regions] are the left and right columns of each photo, so every
     * photo keeps its own subject.
     */
    fun keepLargestIn(a: FloatArray, w: Int, h: Int, regions: List<IntArray>): FloatArray {
        if (regions.size <= 1) return keepLargest(a, w, h)
        for (r in regions) {
            val x0 = r[0].coerceIn(0, w - 1)
            val x1 = r[1].coerceIn(x0, w - 1)
            val rw = x1 - x0 + 1
            val part = FloatArray(rw * h)
            for (y in 0 until h) System.arraycopy(a, y * w + x0, part, y * rw, rw)
            keepLargest(part, rw, h)
            for (y in 0 until h) System.arraycopy(part, y * rw, a, y * w + x0, rw)
        }
        return a
    }

    /**
     * Keeps only the solid shapes the person tapped ([points], x and y in
     * pixels): everything not joined to a tapped spot goes. A tap just off
     * the shape snaps to the nearest solid pixel within [reach].
     */
    fun keepAt(a: FloatArray, w: Int, h: Int, points: List<IntArray>, reach: Int): FloatArray {
        if (points.isEmpty()) return a
        val n = w * h
        val keep = BooleanArray(n)
        val queue = IntArray(n)
        var tail = 0
        for (pt in points) {
            val px = pt[0].coerceIn(0, w - 1)
            val py = pt[1].coerceIn(0, h - 1)
            var seed = -1
            if (a[py * w + px] >= 0.5f) seed = py * w + px
            else {
                var best = Int.MAX_VALUE
                for (y in max(0, py - reach)..min(h - 1, py + reach)) for (x in max(0, px - reach)..min(w - 1, px + reach)) {
                    if (a[y * w + x] < 0.5f) continue
                    val d = (x - px) * (x - px) + (y - py) * (y - py)
                    if (d < best) { best = d; seed = y * w + x }
                }
            }
            if (seed >= 0 && !keep[seed]) { keep[seed] = true; queue[tail++] = seed }
        }
        if (tail == 0) return a
        var head = 0
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            val y = i / w
            if (x > 0) { val j = i - 1; if (!keep[j] && a[j] >= 0.5f) { keep[j] = true; queue[tail++] = j } }
            if (x < w - 1) { val j = i + 1; if (!keep[j] && a[j] >= 0.5f) { keep[j] = true; queue[tail++] = j } }
            if (y > 0) { val j = i - w; if (!keep[j] && a[j] >= 0.5f) { keep[j] = true; queue[tail++] = j } }
            if (y < h - 1) { val j = i + w; if (!keep[j] && a[j] >= 0.5f) { keep[j] = true; queue[tail++] = j } }
        }
        val near = dilate(keep, w, h, 2)
        for (i in 0 until n) if (!near[i]) a[i] = 0f
        return a
    }

    /**
     * "Tap to keep" on the whole photo: each tap in [points] picks one shape.
     * Where the cut-out model saw something under the tap (even faintly), the
     * shape follows its confidence at a low bar; otherwise it grows out over
     * pixels of a similar colour. Everything not picked goes. Returns null when
     * no tap found a shape.
     */
    fun pick(conf: FloatArray, px: IntArray, w: Int, h: Int, points: List<IntArray>, reach: Int): FloatArray? {
        val n = w * h
        val out = FloatArray(n)
        val low = 0.12f
        var any = false
        for (pt in points) {
            val x0 = pt[0].coerceIn(0, w - 1)
            val y0 = pt[1].coerceIn(0, h - 1)
            var seed = -1
            if (conf[y0 * w + x0] >= low) seed = y0 * w + x0
            else {
                var best = Int.MAX_VALUE
                val r = reach / 2
                for (y in max(0, y0 - r)..min(h - 1, y0 + r)) for (x in max(0, x0 - r)..min(w - 1, x0 + r)) {
                    if (conf[y * w + x] < low) continue
                    val d = (x - x0) * (x - x0) + (y - y0) * (y - y0)
                    if (d < best) { best = d; seed = y * w + x }
                }
            }
            val region = if (seed >= 0) flood(w, h, seed, n / 2) { _, j -> conf[j] >= low } else null
            if (region != null) {
                for (i in 0 until n) if (region[i]) out[i] = max(out[i], ((conf[i] - low) / 0.1f).coerceIn(0f, 1f))
                any = true
                continue
            }
            // Nothing the model saw: grow over similar colours instead.
            val c0 = px[y0 * w + x0]
            var sr = 0L; var sg = 0L; var sb = 0L; var cnt = 0L
            val shape = flood(w, h, y0 * w + x0, (n * 0.45f).toInt()) { i, j ->
                val c = px[j]
                val p = px[i]
                if (cnt == 0L) { sr = (c0 shr 16 and 255).toLong(); sg = (c0 shr 8 and 255).toLong(); sb = (c0 and 255).toLong(); cnt = 1 }
                val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
                val mr = (sr / cnt).toInt(); val mg = (sg / cnt).toInt(); val mb = (sb / cnt).toInt()
                val dm = (r - mr) * (r - mr) + (g - mg) * (g - mg) + (b - mb) * (b - mb)
                val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255
                val ds = (r - pr) * (r - pr) + (g - pg) * (g - pg) + (b - pb) * (b - pb)
                val ok = dm <= 52 * 52 && ds <= 20 * 20
                if (ok) { sr += r; sg += g; sb += b; cnt++ }
                ok
            } ?: continue
            // Close small gaps and holes in the coloured shape.
            var a = FloatArray(n) { if (shape[it]) 1f else 0f }
            a = spread(spread(a, w, h, 3, true), w, h, 3, false)
            for (i in 0 until n) out[i] = max(out[i], a[i])
            any = true
        }
        return if (any) out else null
    }

    /**
     * Flood fill from [seed] over 4-neighbours that [ok] lets in (from, to).
     * Returns null if the shape passes [limit] pixels, which means the tap
     * landed on background.
     */
    private inline fun flood(w: Int, h: Int, seed: Int, limit: Int, ok: (Int, Int) -> Boolean): BooleanArray? {
        val seen = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        seen[seed] = true
        queue[tail++] = seed
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            val y = i / w
            if (x > 0) { val j = i - 1; if (!seen[j] && ok(i, j)) { seen[j] = true; queue[tail++] = j } }
            if (x < w - 1) { val j = i + 1; if (!seen[j] && ok(i, j)) { seen[j] = true; queue[tail++] = j } }
            if (y > 0) { val j = i - w; if (!seen[j] && ok(i, j)) { seen[j] = true; queue[tail++] = j } }
            if (y < h - 1) { val j = i + w; if (!seen[j] && ok(i, j)) { seen[j] = true; queue[tail++] = j } }
            if (tail > limit) return null
        }
        return seen
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        val tmp = BooleanArray(m.size)
        val out = BooleanArray(m.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var on = false
                for (k in max(0, x - r)..min(w - 1, x + r)) if (m[row + k]) { on = true; break }
                tmp[row + x] = on
            }
        }
        for (y in 0 until h) for (x in 0 until w) {
            var on = false
            for (k in max(0, y - r)..min(h - 1, y + r)) if (tmp[k * w + x]) { on = true; break }
            out[y * w + x] = on
        }
        return out
    }

    /** Largest (grow) or smallest (shrink) value within [r] pixels, square window. */
    fun spread(a: FloatArray, w: Int, h: Int, r: Int, grow: Boolean): FloatArray {
        if (r <= 0) return a
        val tmp = FloatArray(a.size)
        val out = FloatArray(a.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var v = a[row + x]
                for (k in max(0, x - r)..min(w - 1, x + r)) {
                    val s = a[row + k]
                    if (if (grow) s > v else s < v) v = s
                }
                tmp[row + x] = v
            }
        }
        for (y in 0 until h) for (x in 0 until w) {
            var v = tmp[y * w + x]
            for (k in max(0, y - r)..min(h - 1, y + r)) {
                val s = tmp[k * w + x]
                if (if (grow) s > v else s < v) v = s
            }
            out[y * w + x] = v
        }
        return out
    }

    /** Box blur, run twice so it looks close to a gaussian. */
    fun blur(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        if (r <= 0) return a
        var cur = a
        repeat(2) {
            val tmp = FloatArray(cur.size)
            val out = FloatArray(cur.size)
            val win = 2 * r + 1
            for (y in 0 until h) {
                val row = y * w
                var sum = 0f
                for (k in -r..r) sum += cur[row + k.coerceIn(0, w - 1)]
                for (x in 0 until w) {
                    tmp[row + x] = sum / win
                    sum += cur[row + (x + r + 1).coerceAtMost(w - 1)] - cur[row + (x - r).coerceAtLeast(0)]
                }
            }
            for (x in 0 until w) {
                var sum = 0f
                for (k in -r..r) sum += tmp[k.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) {
                    out[y * w + x] = sum / win
                    sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
                }
            }
            cur = out
        }
        return cur
    }

    /**
     * Brush strokes on top: [paint] holds -127 (fully erased) to 127 (fully
     * kept back), 0 where nothing was painted.
     */
    fun applyPaint(a: FloatArray, paint: ByteArray) {
        for (i in a.indices) {
            val p = paint[i] / 127f
            if (p > 0f) a[i] = a[i] + (1f - a[i]) * p
            else if (p < 0f) a[i] = a[i] * (1f + p)
        }
    }

    /** Paints one round brush dab at ([cx], [cy]) of radius [r] toward [target] (-127 or 127). */
    fun dab(paint: ByteArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, target: Int) {
        val x0 = max(0, (cx - r).toInt())
        val x1 = min(w - 1, (cx + r).toInt() + 1)
        val y0 = max(0, (cy - r).toInt())
        val y1 = min(h - 1, (cy + r).toInt() + 1)
        val soft = max(1f, r * 0.35f)
        for (y in y0..y1) {
            val dy = y - cy
            for (x in x0..x1) {
                val dx = x - cx
                val d = sqrt(dx * dx + dy * dy)
                if (d > r) continue
                val s = ((r - d) / soft).coerceIn(0f, 1f)
                val i = y * w + x
                val cur = paint[i].toInt()
                paint[i] = (cur + (target - cur) * s).roundToInt().coerceIn(-127, 127).toByte()
            }
        }
    }

    /**
     * Distance in pixels from each pixel to the nearest solid one (alpha at
     * least 0.5), using a two-pass chamfer. 0 inside the shape.
     */
    fun distance(a: FloatArray, w: Int, h: Int): FloatArray {
        val inf = 1e9f
        val diag = 1.4142135f
        val d = FloatArray(a.size) { if (a[it] >= 0.5f) 0f else inf }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            var v = d[i]
            if (v == 0f) continue
            if (x > 0) v = min(v, d[i - 1] + 1f)
            if (y > 0) {
                v = min(v, d[i - w] + 1f)
                if (x > 0) v = min(v, d[i - w - 1] + diag)
                if (x < w - 1) v = min(v, d[i - w + 1] + diag)
            }
            d[i] = v
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x
            var v = d[i]
            if (v == 0f) continue
            if (x < w - 1) v = min(v, d[i + 1] + 1f)
            if (y < h - 1) {
                v = min(v, d[i + w] + 1f)
                if (x < w - 1) v = min(v, d[i + w + 1] + diag)
                if (x > 0) v = min(v, d[i + w - 1] + diag)
            }
            d[i] = v
        }
        return d
    }

    /** Puts [a] (w x h) in the middle of a canvas [PAD] pixels bigger on each side. */
    fun pad(a: FloatArray, w: Int, h: Int): FloatArray {
        val pw = w + 2 * PAD
        val out = FloatArray(pw * (h + 2 * PAD))
        for (y in 0 until h) System.arraycopy(a, y * w, out, (y + PAD) * pw + PAD, w)
        return out
    }

    /**
     * The finished sticker, padded by [PAD]: the photo's pixels [src] (ARGB)
     * with alpha [alpha] (w x h), over an outline of [params]. Writes
     * unpremultiplied ARGB into [out], size (w + 2 PAD) x (h + 2 PAD).
     */
    fun compose(src: IntArray, w: Int, h: Int, alpha: FloatArray, params: CutoutParams, out: IntArray) {
        val pw = w + 2 * PAD
        val ph = h + 2 * PAD
        val padded = pad(alpha, w, h)
        val outline = if (params.outline > 0) {
            val dist = distance(padded, pw, ph)
            val o = params.outline.coerceAtMost(PAD - 2).toFloat()
            FloatArray(dist.size) { (o + 0.5f - dist[it]).coerceIn(0f, 1f) }
        } else null
        val oc = params.outlineColor
        val oA = ((oc ushr 24) and 0xFF) / 255f
        val oR = (oc shr 16) and 0xFF
        val oG = (oc shr 8) and 0xFF
        val oB = oc and 0xFF
        for (y in 0 until ph) {
            val sy = y - PAD
            for (x in 0 until pw) {
                val i = y * pw + x
                val sx = x - PAD
                val inside = sx in 0 until w && sy in 0 until h
                val a = padded[i]
                val c = if (inside) src[sy * w + sx] else 0
                val o = (outline?.get(i) ?: 0f) * oA
                val ra = a + o * (1f - a)
                if (ra <= 0.002f) { out[i] = 0; continue }
                val wo = o * (1f - a)
                val r = ((((c shr 16) and 0xFF) * a + oR * wo) / ra).roundToInt().coerceIn(0, 255)
                val g = ((((c shr 8) and 0xFF) * a + oG * wo) / ra).roundToInt().coerceIn(0, 255)
                val b = (((c and 0xFF) * a + oB * wo) / ra).roundToInt().coerceIn(0, 255)
                out[i] = ((ra * 255f).roundToInt().coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /**
     * A fallback when the on-device cut-out can't run: treats colours close
     * to the picture's border colour, reachable from the border, as
     * background. [tolerance] 0 to 1. Returns a confidence mask.
     */
    fun colorKey(src: IntArray, w: Int, h: Int, tolerance: Float): FloatArray {
        val border = ArrayList<Int>()
        for (x in 0 until w) { border += src[x]; border += src[(h - 1) * w + x] }
        for (y in 0 until h) { border += src[y * w]; border += src[y * w + w - 1] }
        fun chan(s: Int, c: Int) = (c shr s) and 0xFF
        val mr = border.map { chan(16, it) }.sorted()[border.size / 2]
        val mg = border.map { chan(8, it) }.sorted()[border.size / 2]
        val mb = border.map { chan(0, it) }.sorted()[border.size / 2]
        val limit = 20 + tolerance * 140
        fun close(c: Int) = abs(chan(16, c) - mr) + abs(chan(8, c) - mg) + abs(chan(0, c) - mb) < limit
        val bg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var tail = 0
        fun seed(i: Int) { if (!bg[i] && close(src[i])) { bg[i] = true; queue[tail++] = i } }
        for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
        for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
        var head = 0
        while (head < tail) {
            val i = queue[head++]
            val x = i % w
            val y = i / w
            if (x > 0) seed(i - 1)
            if (x < w - 1) seed(i + 1)
            if (y > 0) seed(i - w)
            if (y < h - 1) seed(i + w)
        }
        return FloatArray(w * h) { if (bg[it]) 0f else 1f }
    }

    /** The smallest box around pixels that aren't see-through, plus [margin]. Null when empty. */
    fun bounds(out: IntArray, w: Int, h: Int, margin: Int): IntArray? {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) {
            if ((out[y * w + x] ushr 24) > 3) {
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        if (x1 < 0) return null
        return intArrayOf(max(0, x0 - margin), max(0, y0 - margin), min(w - 1, x1 + margin), min(h - 1, y1 + margin))
    }

    /** The whole chain, from confidence mask and brush strokes to alpha. */
    fun alpha(
        conf: FloatArray, paint: ByteArray?, w: Int, h: Int, p: CutoutParams,
        regions: List<IntArray> = emptyList(), focus: List<IntArray> = emptyList(), pixels: IntArray? = null,
    ): FloatArray {
        var a = baseAlpha(conf, p.threshold)
        val picked = if (focus.isNotEmpty() && pixels != null) pick(conf, pixels, w, h, focus, max(w, h) / 25) else null
        if (picked != null) a = picked
        else if (p.keepLargest) keepLargestIn(a, w, h, regions)
        if (p.grow != 0) a = spread(a, w, h, abs(p.grow), p.grow > 0)
        if (paint != null) applyPaint(a, paint)
        if (p.feather > 0) a = blur(a, w, h, p.feather)
        return a
    }
}
