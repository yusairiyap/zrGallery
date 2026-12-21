package com.zr.zr_gallery.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The Focus tool: keeps one part of the photo as it is and changes the
 * rest. Places are parts of the photo as shot (0..1), sizes parts of its
 * longer side.
 */
data class Focus(
    /** none, subject (found by the phone), circle or line. */
    val shape: String = "none",
    /** blur, mono, dark or white. */
    val effect: String = "blur",
    val amount: Float = 0.6f,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.22f,
    val angle: Float = 0f,
    /** How softly it changes over, 0..1. */
    val soft: Float = 0.5f,
) {
    val isOn: Boolean get() = shape != "none" && amount > 0f
}

/** How much each spot belongs to the subject, 0..1, at a small size. */
class Mask(val w: Int, val h: Int, val v: FloatArray) {
    fun at(u: Float, t: Float): Float {
        val fx = (u * w - 0.5f).coerceIn(0f, w - 1f); val fy = (t * h - 0.5f).coerceIn(0f, h - 1f)
        val x0 = fx.toInt(); val y0 = fy.toInt()
        val x1 = min(w - 1, x0 + 1); val y1 = min(h - 1, y0 + 1)
        val a = fx - x0; val b = fy - y0
        return (v[y0 * w + x0] * (1 - a) + v[y0 * w + x1] * a) * (1 - b) + (v[y1 * w + x0] * (1 - a) + v[y1 * w + x1] * a) * b
    }
}

object FocusMath {
    private fun smooth(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

    /** How much spot ([u], [v]) of a [w] x [h] photo is changed: 0 stays as it is, 1 changes fully. */
    fun away(f: Focus, u: Float, v: Float, w: Int, h: Int, subject: Mask?): Float {
        val long = max(w, h).toFloat()
        val dx = (u - f.x) * w / long; val dy = (v - f.y) * h / long
        val d = when (f.shape) {
            "subject" -> return if (subject == null) 0f else 1f - smooth((subject.at(u, v) - 0.25f) / 0.5f)
            "circle" -> hypot(dx, dy)
            "line" -> { val a = Math.toRadians(f.angle.toDouble()); abs(-dx * sin(a) + dy * cos(a)).toFloat() * 1.6f }
            else -> return 0f
        }
        val band = f.size * (0.15f + 1.2f * f.soft)
        return smooth((d - f.size) / max(0.001f, band))
    }

    /** A small, blurred copy of the photo with the kept part left out, so it doesn't bleed into the blur. */
    class Blurred(val w: Int, val h: Int, val r: FloatArray, val g: FloatArray, val b: FloatArray)

    /** [px] is a small copy (about 500 pixels long) of the photo. */
    fun blur(px: IntArray, w: Int, h: Int, f: Focus, subject: Mask?): Blurred {
        val n = w * h
        val wt = FloatArray(n); val r = FloatArray(n); val g = FloatArray(n); val b = FloatArray(n)
        for (i in 0 until n) {
            val a = max(0.004f, away(f, (i % w + 0.5f) / w, (i / w + 0.5f) / h, w, h, subject))
            val c = px[i]
            wt[i] = a
            r[i] = ((c shr 16) and 255) * a; g[i] = ((c shr 8) and 255) * a; b[i] = (c and 255) * a
        }
        val radius = max(1, (max(w, h) * 0.034f * f.amount).toInt())
        repeat(3) { for (ch in arrayOf(wt, r, g, b)) box(ch, w, h, radius) }
        for (i in 0 until n) { val k = 1f / max(1e-5f, wt[i]); r[i] *= k; g[i] *= k; b[i] *= k }
        return Blurred(w, h, r, g, b)
    }

    /** Box blur, across then down, edges repeated. */
    fun box(a: FloatArray, w: Int, h: Int, r: Int) {
        val tmp = FloatArray(max(w, h))
        val k = 1f / (2 * r + 1)
        fun pass(start: Int, step: Int, n: Int) {
            var s = 0f
            for (i in -r..r) s += a[start + i.coerceIn(0, n - 1) * step]
            for (i in 0 until n) {
                tmp[i] = s * k
                s += a[start + min(n - 1, i + r + 1) * step] - a[start + max(0, i - r) * step]
            }
            for (i in 0 until n) a[start + i * step] = tmp[i]
        }
        for (y in 0 until h) pass(y * w, 1, w)
        for (x in 0 until w) pass(x, w, h)
    }

    /**
     * Applies [f] to rows [y0] until [y0] + [rows] of a [w] x [h] photo;
     * [px] holds just those rows. [blurred] is needed for the blur effect.
     */
    fun apply(px: IntArray, w: Int, rows: Int, y0: Int, h: Int, f: Focus, subject: Mask?, blurred: Blurred?) {
        if (!f.isOn || f.shape == "subject" && subject == null) return
        for (y in 0 until rows) {
            val v = (y0 + y + 0.5f) / h
            for (x in 0 until w) {
                val u = (x + 0.5f) / w
                val a = away(f, u, v, w, h, subject)
                if (a <= 0.002f) continue
                val i = y * w + x
                val c = px[i]
                val r = ((c shr 16) and 255).toFloat(); val g = ((c shr 8) and 255).toFloat(); val b = (c and 255).toFloat()
                var nr: Float; var ng: Float; var nb: Float
                var k = a
                when (f.effect) {
                    "mono" -> { val l = 0.2126f * r + 0.7152f * g + 0.0722f * b; nr = l; ng = l; nb = l; k *= f.amount }
                    "dark" -> { nr = 0f; ng = 0f; nb = 0f; k *= f.amount * 0.9f }
                    "white" -> { nr = 255f; ng = 255f; nb = 255f; k *= f.amount }
                    else -> {
                        val s = blurred ?: return
                        val fx = (u * s.w - 0.5f).coerceIn(0f, s.w - 1f); val fy = (v * s.h - 0.5f).coerceIn(0f, s.h - 1f)
                        val ax = fx.toInt(); val ay = fy.toInt()
                        val bx = min(s.w - 1, ax + 1); val by = min(s.h - 1, ay + 1)
                        val p = fx - ax; val q = fy - ay
                        fun m(z: FloatArray) = (z[ay * s.w + ax] * (1 - p) + z[ay * s.w + bx] * p) * (1 - q) + (z[by * s.w + ax] * (1 - p) + z[by * s.w + bx] * p) * q
                        nr = m(s.r); ng = m(s.g); nb = m(s.b)
                    }
                }
                val or = (r + (nr - r) * k + 0.5f).toInt().coerceIn(0, 255)
                val og = (g + (ng - g) * k + 0.5f).toInt().coerceIn(0, 255)
                val ob = (b + (nb - b) * k + 0.5f).toInt().coerceIn(0, 255)
                px[i] = (c and -0x1000000) or (or shl 16) or (og shl 8) or ob
            }
        }
    }
}
