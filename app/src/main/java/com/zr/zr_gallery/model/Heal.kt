package com.zr.zr_gallery.model

import java.util.Random
import kotlin.math.max
import kotlin.math.min

/**
 * One stroke of the Erase tool, in parts of the photo (0..1). What it
 * covers is filled in from the rest of the picture.
 */
data class Heal(val points: List<Float>, /** Width as a part of the longer side. */ val width: Float)

/**
 * Fills a hole with pieces of the picture around it. Works from a tiny
 * copy up to the full one, each time finding for every hole pixel the
 * place in the picture whose surroundings match best (the PatchMatch idea),
 * and averaging what those places suggest.
 */
object Inpaint {
    private const val R = 3

    class Result(
        /** The filled picture. */
        val px: IntArray,
        /** For each hole pixel, the index of the pixel it was matched to; -1 elsewhere. */
        val from: IntArray,
    )

    private class Level(val w: Int, val h: Int, val px: IntArray, val hole: BooleanArray)

    private fun half(l: Level): Level {
        val w = (l.w + 1) / 2; val h = (l.h + 1) / 2
        val px = IntArray(w * h); val hole = BooleanArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var r = 0; var g = 0; var b = 0; var n = 0; var bad = false
            for (dy in 0..1) for (dx in 0..1) {
                val xx = x * 2 + dx; val yy = y * 2 + dy
                if (xx >= l.w || yy >= l.h) continue
                val i = yy * l.w + xx
                if (l.hole[i]) { bad = true; continue }
                val c = l.px[i]
                r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++
            }
            hole[y * w + x] = bad
            px[y * w + x] = if (n == 0) 0 else (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        return Level(w, h, px, hole)
    }

    fun fill(src: IntArray, w: Int, h: Int, hole: BooleanArray, seed: Long = 7): Result {
        val rnd = Random(seed)
        val levels = arrayListOf(Level(w, h, src.copyOf(), hole))
        while (min(levels.last().w, levels.last().h) > 32 && levels.size < 7) levels += half(levels.last())
        var map: IntArray? = null
        var mapW = 0
        for (k in levels.indices.reversed()) {
            val l = levels[k]
            // Pixels whose whole patch is real can be copied from.
            val good = BooleanArray(l.w * l.h)
            var anyGood = false
            for (y in R until l.h - R) for (x in R until l.w - R) {
                var ok = true
                loop@ for (dy in -R..R) for (dx in -R..R) if (l.hole[(y + dy) * l.w + x + dx]) { ok = false; break@loop }
                good[y * l.w + x] = ok
                if (ok) anyGood = true
            }
            if (!anyGood) {
                // Nothing big enough to copy at this size; a finer copy may have it.
                if (k == 0) { spread(l); return Result(l.px, IntArray(w * h) { if (hole[it]) it else -1 }) }
                continue
            }
            val spots = (0 until l.w * l.h).filter { good[it] }.toIntArray()
            val holeIdx = (0 until l.w * l.h).filter { l.hole[it] }.toIntArray()
            // Every pixel whose patch reaches into the hole takes part.
            val target = BooleanArray(l.w * l.h)
            for (i in holeIdx) {
                val x = i % l.w; val y = i / l.w
                for (dy in -R..R) for (dx in -R..R) if (x + dx in 0 until l.w && y + dy in 0 until l.h) target[(y + dy) * l.w + x + dx] = true
            }
            val list = (0 until l.w * l.h).filter { target[it] }.toIntArray()
            val nn = IntArray(l.w * l.h) { -1 }
            val coarse = map
            for (i in list) {
                var s = -1
                if (coarse != null) {
                    val x = i % l.w; val y = i / l.w
                    val c = coarse[(y / 2) * mapW + x / 2]
                    if (c >= 0) {
                        val sx = (c % mapW) * 2 + (x and 1); val sy = (c / mapW) * 2 + (y and 1)
                        if (sx < l.w && sy < l.h && good[sy * l.w + sx]) s = sy * l.w + sx
                    }
                }
                nn[i] = if (s >= 0) s else spots[rnd.nextInt(spots.size)]
            }
            if (coarse == null) spread(l) else for (i in holeIdx) l.px[i] = l.px[nn[i]]
            val rounds = if (k == 0) 3 else 6
            repeat(rounds) { round ->
                match(l, list, nn, good, spots, rnd, round)
                vote(l, holeIdx, nn)
            }
            map = nn; mapW = l.w
        }
        val out = levels[0].px
        val from = IntArray(w * h) { if (hole[it]) map!![it] else -1 }
        return Result(out, from)
    }

    /** A first soft guess: the hole filled inwards from its edge. */
    private fun spread(l: Level) {
        val known = BooleanArray(l.w * l.h) { !l.hole[it] }
        var left = l.hole.count { it }
        while (left > 0) {
            val now = ArrayList<Int>()
            for (i in known.indices) {
                if (known[i]) continue
                val x = i % l.w; val y = i / l.w
                var r = 0; var g = 0; var b = 0; var n = 0
                for (dy in -1..1) for (dx in -1..1) {
                    if (x + dx !in 0 until l.w || y + dy !in 0 until l.h) continue
                    val j = (y + dy) * l.w + x + dx
                    if (!known[j]) continue
                    val c = l.px[j]
                    r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++
                }
                if (n > 0) { l.px[i] = (255 shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n); now += i }
            }
            if (now.isEmpty()) return
            for (i in now) known[i] = true
            left -= now.size
        }
    }

    private fun cost(l: Level, a: Int, b: Int, limit: Int): Int {
        val ax = a % l.w; val ay = a / l.w
        var s = 0; var n = 0
        for (dy in -R..R) {
            val y = ay + dy
            if (y < 0 || y >= l.h) continue
            for (dx in -R..R) {
                val x = ax + dx
                if (x < 0 || x >= l.w) continue
                val p = l.px[y * l.w + x]; val q = l.px[b + dy * l.w + dx]
                val r = ((p shr 16) and 255) - ((q shr 16) and 255)
                val g = ((p shr 8) and 255) - ((q shr 8) and 255)
                val c = (p and 255) - (q and 255)
                // Real pixels are worth more than ones still being guessed.
                val k = if (l.hole[y * l.w + x]) 1 else 3
                s += (r * r + g * g + c * c) * k; n += k
            }
            if (s > limit.toLong() * 147) return Int.MAX_VALUE
        }
        return s / n
    }

    private fun match(l: Level, list: IntArray, nn: IntArray, good: BooleanArray, spots: IntArray, rnd: Random, round: Int) {
        val forward = round % 2 == 0
        val step = if (forward) 1 else -1
        for (k in list.indices) {
            val i = if (forward) list[k] else list[list.size - 1 - k]
            val x = i % l.w; val y = i / l.w
            var best = nn[i]
            var c = cost(l, i, best, Int.MAX_VALUE / 200)
            fun test(s: Int) {
                if (s == best || s < 0 || s >= good.size || !good[s]) return
                val v = cost(l, i, s, c)
                if (v < c) { c = v; best = s }
            }
            // A neighbour's match, moved along by one, is often right here too.
            val xn = x - step
            if (xn in 0 until l.w && nn[i - step] >= 0) test(nn[i - step] + step)
            val yn = y - step
            if (yn in 0 until l.h && nn[i - step * l.w] >= 0) test(nn[i - step * l.w] + step * l.w)
            var r = max(l.w, l.h)
            while (r >= 1) {
                val sx = best % l.w + rnd.nextInt(2 * r + 1) - r
                val sy = best / l.w + rnd.nextInt(2 * r + 1) - r
                if (sx in 0 until l.w && sy in 0 until l.h) test(sy * l.w + sx)
                r /= 2
            }
            if (round == 0) test(spots[rnd.nextInt(spots.size)])
            nn[i] = best
        }
    }

    private fun vote(l: Level, holeIdx: IntArray, nn: IntArray) {
        val next = IntArray(holeIdx.size)
        for ((k, i) in holeIdx.withIndex()) {
            val x = i % l.w; val y = i / l.w
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            for (dy in -R..R) for (dx in -R..R) {
                val xx = x + dx; val yy = y + dy
                if (xx !in 0 until l.w || yy !in 0 until l.h) continue
                val s = nn[yy * l.w + xx]
                if (s < 0) continue
                val c = l.px[s - dy * l.w - dx]
                val wgt = (8 - kotlin.math.abs(dx) - kotlin.math.abs(dy)).toLong().let { it * it }
                r += wgt * ((c shr 16) and 255); g += wgt * ((c shr 8) and 255); b += wgt * (c and 255); n += wgt
            }
            next[k] = if (n == 0L) l.px[i] else (255 shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
        for ((k, i) in holeIdx.withIndex()) l.px[i] = next[k]
    }

    private const val WORK = 300

    /**
     * Erases [heal] from ARGB [px] ([w] x [h]) in place. The fill is worked
     * out on a small copy, then given back the fine detail of the places
     * it was copied from, so it stays crisp on a big photo.
     */
    fun heal(px: IntArray, w: Int, h: Int, heal: Heal) {
        val region = region(heal, w, h) ?: return
        val (x0, y0, x1, y1) = region
        val rw = x1 - x0; val rh = y1 - y0
        val part = IntArray(rw * rh)
        for (y in 0 until rh) System.arraycopy(px, (y0 + y) * w + x0, part, y * rw, rw)
        healRegion(part, rw, rh, x0, y0, w, h, heal)
        for (y in 0 until rh) System.arraycopy(part, y * rw, px, (y0 + y) * w + x0, rw)
    }

    /** The part of a [w] x [h] photo needed to erase [heal]: left, top, right, bottom. */
    fun region(heal: Heal, w: Int, h: Int): IntArray? {
        if (heal.points.size < 2) return null
        val rad = heal.width * max(w, h) / 2
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until heal.points.size / 2) {
            val x = heal.points[2 * i] * w; val y = heal.points[2 * i + 1] * h
            l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y)
        }
        // Look around the hole for something to copy, about its own size on each side.
        val m = max(max(r - l, b - t) * 0.7f + rad * 2.5f, max(w, h) * 0.06f)
        val x0 = max(0, (l - m).toInt()); val y0 = max(0, (t - m).toInt())
        val x1 = min(w, (r + m).toInt() + 1); val y1 = min(h, (b + m).toInt() + 1)
        return if (x1 - x0 < 10 || y1 - y0 < 10) null else intArrayOf(x0, y0, x1, y1)
    }

    /** Erases inside [part], the piece of the photo that starts at [x0], [y0]. */
    fun healRegion(part: IntArray, rw: Int, rh: Int, x0: Int, y0: Int, w: Int, h: Int, heal: Heal) {
        val rad = heal.width * max(w, h) / 2
        val pts = heal.points
        val k = max(1f, max(rw, rh) / WORK.toFloat())
        val sw = max(2 * R + 2, (rw / k).toInt()); val sh = max(2 * R + 2, (rh / k).toInt())
        val kx = rw.toFloat() / sw; val ky = rh.toFloat() / sh
        // Distance from a photo pixel to the stroke.
        fun dist(x: Float, y: Float): Float {
            if (pts.size == 2) return kotlin.math.hypot(x - pts[0] * w, y - pts[1] * h)
            var d = Float.MAX_VALUE
            for (i in 0 until pts.size / 2 - 1) {
                d = min(d, distToSegment(x, y, pts[2 * i] * w, pts[2 * i + 1] * h, pts[2 * i + 2] * w, pts[2 * i + 3] * h))
            }
            return d
        }
        val small = IntArray(sw * sh); val hole = BooleanArray(sw * sh)
        for (y in 0 until sh) for (x in 0 until sw) {
            val ax = (x * kx).toInt(); val bx = max(ax + 1, ((x + 1) * kx).toInt()).coerceAtMost(rw)
            val ay = (y * ky).toInt(); val by = max(ay + 1, ((y + 1) * ky).toInt()).coerceAtMost(rh)
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            for (yy in ay until by) for (xx in ax until bx) {
                val c = part[yy * rw + xx]
                r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255; n++
            }
            small[y * sw + x] = if (n == 0) 0 else (255 shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
            hole[y * sw + x] = dist(x0 + (x + 0.5f) * kx, y0 + (y + 0.5f) * ky) <= rad + k
        }
        if (hole.none { it } || hole.all { it }) return
        val res = fill(small, sw, sh, hole)
        val feather = max(1.5f, rad * 0.18f)
        val src = part.copyOf()
        for (y in 0 until rh) for (x in 0 until rw) {
            val fx = (x + 0.5f) / kx - 0.5f; val fy = (y + 0.5f) / ky - 0.5f
            val cx = ((x + 0.5f) / kx).toInt().coerceIn(0, sw - 1); val cy = ((y + 0.5f) / ky).toInt().coerceIn(0, sh - 1)
            if (!hole[cy * sw + cx]) continue
            val d = dist(x0 + x + 0.5f, y0 + y + 0.5f)
            if (d > rad + k) continue
            val f = res.from[cy * sw + cx]
            // Where this pixel's detail comes from in the full-size photo.
            val qx = (x + ((f % sw) - cx) * kx).toInt().coerceIn(0, rw - 1)
            val qy = (y + ((f / sw) - cy) * ky).toInt().coerceIn(0, rh - 1)
            val s = src[qy * rw + qx]
            val lx = fx + (f % sw) - cx; val ly = fy + (f / sw) - cy
            val a = if (d <= rad) 1f else 1f - ((d - rad) / feather).coerceIn(0f, 1f)
            if (a <= 0f) continue
            val o = src[y * rw + x]
            var c = 255 shl 24
            for (shift in intArrayOf(16, 8, 0)) {
                val low = bilinear(res.px, sw, sh, fx, fy, shift)
                val detail = if (k <= 1.05f) 0f else ((s shr shift) and 255) - bilinear(small, sw, sh, lx, ly, shift)
                val v = (low + detail).coerceIn(0f, 255f)
                val old = (o shr shift) and 255
                c = c or ((old + (v - old) * a + 0.5f).toInt().coerceIn(0, 255) shl shift)
            }
            part[y * rw + x] = c
        }
    }

    private fun bilinear(px: IntArray, w: Int, h: Int, x: Float, y: Float, shift: Int): Float {
        val fx = x.coerceIn(0f, w - 1f); val fy = y.coerceIn(0f, h - 1f)
        val x0 = fx.toInt(); val y0 = fy.toInt()
        val x1 = min(w - 1, x0 + 1); val y1 = min(h - 1, y0 + 1)
        val u = fx - x0; val v = fy - y0
        fun p(xx: Int, yy: Int) = ((px[yy * w + xx] shr shift) and 255).toFloat()
        return (p(x0, y0) * (1 - u) + p(x1, y0) * u) * (1 - v) + (p(x0, y1) * (1 - u) + p(x1, y1) * u) * v
    }
}
