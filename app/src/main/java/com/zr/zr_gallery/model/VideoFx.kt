package com.zr.zr_gallery.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** How the picture sits at one moment: zoom, slide (parts of the frame) and turn. */
data class FxMove(val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f, val turn: Float = 0f)

/** One moving effect for videos. The editor's preview and the saved video use the same numbers. */
class VideoFx(
    val id: String,
    val name: String,
    /** [t] seconds since the start, [p] 0..1 through the video. */
    val move: ((t: Float, p: Float) -> FxMove)? = null,
    val colour: ((t: Float) -> FloatArray)? = null,
)

private fun wave(t: Float, perSecond: Float) = sin(t * perSecond * 2 * PI).toFloat()
private fun ease(p: Float): Float { val x = p.coerceIn(0f, 1f); return x * x * (3 - 2 * x) }

/** Turns every colour around the colour wheel by [degrees]. */
fun hueMatrix(degrees: Float): FloatArray {
    val a = degrees / 180 * PI
    val c = cos(a).toFloat(); val s = sin(a).toFloat()
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    return floatArrayOf(
        lr + c * (1 - lr) - s * lr, lg - c * lg - s * lg, lb - c * lb + s * (1 - lb), 0f, 0f,
        lr - c * lr + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb - c * lb - s * 0.283f, 0f, 0f,
        lr - c * lr - s * (1 - lr), lg - c * lg + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

val videoEffects: List<VideoFx> = listOf(
    VideoFx("zoomin", "Zoom in", move = { _, p -> FxMove(1f + 0.35f * ease(p)) }),
    VideoFx("zoomout", "Zoom out", move = { _, p -> FxMove(1.35f - 0.35f * ease(p)) }),
    VideoFx("pulse", "Pulse", move = { t, _ ->
        // Two beats a second: a quick push in that falls back.
        val b = 1f - (t * 2f) % 1f
        FxMove(1f + 0.09f * b * b)
    }),
    // The picture is a little bigger than the frame, so moving it never shows an edge.
    VideoFx("shake", "Shake", move = { t, _ ->
        FxMove(1.1f, 0.022f * wave(t, 7.3f) + 0.014f * wave(t, 11.9f), 0.02f * wave(t, 8.7f) + 0.013f * wave(t, 13.1f), 0.7f * wave(t, 5.1f))
    }),
    VideoFx("sway", "Sway", move = { t, _ -> FxMove(1.16f, 0.02f * wave(t, 0.35f), 0f, 2.4f * wave(t, 0.35f)) }),
    VideoFx("handheld", "Handheld", move = { t, _ ->
        FxMove(1.07f, 0.013f * wave(t, 0.31f) + 0.007f * wave(t, 0.83f), 0.012f * wave(t, 0.43f) + 0.006f * wave(t, 0.97f), 0.5f * wave(t, 0.27f))
    }),
    VideoFx("disco", "Disco", colour = { t -> hueMatrix(t * 120f % 360f) }),
    VideoFx("film", "Old film", move = { t, _ -> FxMove(1.03f, 0f, 0.004f * wave(t, 9f)) }, colour = { t ->
        val f = 1f + 0.07f * wave(t, 11f) + 0.05f * wave(t, 17.3f)
        ColorMath.concat(ColorMath.scale(f, f, f * 0.94f), ColorMath.concat(ColorMath.contrast(1.1f), ColorMath.saturation(0.35f)))
    }),
    VideoFx("flash", "Flash", colour = { t ->
        val b = 1f - t % 1f
        val k = 1f + 0.9f * b * b * b * b
        ColorMath.scale(k, k, k)
    }),
)

fun videoFxById(id: String) = videoEffects.firstOrNull { it.id == id }

/** How visible the picture is at [ms] of [total] with fades of [inMs] and [outMs]: 0 black, 1 full. */
fun fadeAt(ms: Long, total: Long, inMs: Int, outMs: Int): Float {
    var v = 1f
    if (inMs > 0) v = minOf(v, ms.toFloat() / inMs)
    if (outMs > 0) v = minOf(v, (total - ms).toFloat() / outMs)
    return v.coerceIn(0f, 1f)
}

/** Speed that changes through the video: equal steps, each with its own speed. */
class SpeedRamp(val id: String, val name: String, val steps: List<Float>) {
    fun at(p: Float) = steps[(p * steps.size).toInt().coerceIn(0, steps.lastIndex)]

    /** When each step begins in a video of [length], in the same units. */
    fun starts(length: Long): LongArray = LongArray(steps.size) { length * it / steps.size }

    /** How long [ms] of video takes to play with this ramp. */
    fun playTime(ms: Long): Long = steps.sumOf { ms.toDouble() / steps.size / it }.toLong()

    /** Where in the played video the moment [ms] of [total] lands. */
    fun played(ms: Long, total: Long): Long {
        if (total <= 0) return 0
        val step = total.toDouble() / steps.size
        var left = ms.toDouble().coerceIn(0.0, total.toDouble())
        var out = 0.0
        for (s in steps) { val take = minOf(left, step); out += take / s; left -= take; if (left <= 0) break }
        return out.toLong()
    }
}

val speedRamps: List<SpeedRamp> = listOf(
    SpeedRamp("hero", "Hero", listOf(2f, 2f, 1.5f, 0.6f, 0.4f, 0.4f, 0.6f, 1.5f, 2f, 2f)),
    SpeedRamp("bullet", "Bullet", listOf(3f, 3f, 3f, 0.4f, 0.4f, 0.4f, 0.4f, 3f, 3f, 3f)),
    SpeedRamp("rushin", "Rush in", listOf(4f, 4f, 3f, 2f, 1.5f, 1f, 1f, 1f, 1f, 1f)),
    SpeedRamp("rushout", "Rush out", listOf(1f, 1f, 1f, 1f, 1f, 1.5f, 2f, 3f, 4f, 4f)),
    SpeedRamp("montage", "Montage", listOf(2f, 0.5f, 2f, 0.5f, 2f, 0.5f, 2f, 0.5f, 2f, 0.5f)),
)

fun speedRampById(id: String) = speedRamps.firstOrNull { it.id == id }
