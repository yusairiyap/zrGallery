package com.zr.zr_gallery.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The photo editor's document and maths, with no Android types so the unit
 * tests can run it. Rendering lives in ui/editor/EditRender.kt.
 *
 * Coordinates: the "source" is the decoded photo as it is shown (EXIF turn
 * already applied). The "canvas" is the source after the quarter turns and
 * flips, so its size is the source size, swapped for 90 and 270 degrees.
 * Perspective maps the canvas onto itself; the crop is a part of the canvas.
 */

/** What fills the corners that perspective leaves empty. */
enum class Fill(val label: String) {
    Crop("Auto crop"),
    Mirror("Mirror"),
    Stretch("Stretch edges"),
    Blur("Blur"),
    Black("Black"),
    White("White"),
}

/** A part of the canvas, each side 0..1. */
data class Crop(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val w: Float get() = r - l
    val h: Float get() = b - t
    val cx: Float get() = (l + r) / 2f
    val cy: Float get() = (t + b) / 2f
    val isFull: Boolean get() = l <= 0.0005f && t <= 0.0005f && r >= 0.9995f && b >= 0.9995f
    fun clamped(): Crop {
        val nl = l.coerceIn(0f, 1f); val nt = t.coerceIn(0f, 1f)
        return Crop(nl, nt, r.coerceIn(nl, 1f), b.coerceIn(nt, 1f))
    }
}

/**
 * Turns, flips, perspective and crop.
 *
 * [tiltX] turns the photo left or right in depth, [tiltY] leans its top
 * away or towards you, [rotate] turns it flat, [stretchX] and [stretchY]
 * stretch it, and [corners] moves each corner freely (top left, top right,
 * bottom right, bottom left; x then y, as a part of the canvas size).
 */
data class Geometry(
    val rot90: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val rotate: Float = 0f,
    val stretchX: Float = 0f,
    val stretchY: Float = 0f,
    val corners: List<Float> = NO_CORNERS,
    val crop: Crop = Crop(),
    /** Width / height the crop keeps, in canvas pixels. 0 is free. */
    val aspect: Float = 0f,
    val fill: Fill = Fill.Mirror,
) {
    val hasPerspective: Boolean
        get() = tiltX != 0f || tiltY != 0f || rotate != 0f || stretchX != 0f || stretchY != 0f || corners.any { it != 0f }

    fun canvasSize(sw: Int, sh: Int): Pair<Int, Int> = if (rot90 % 2 == 1) sh to sw else sw to sh

    /** Same perspective with none of the perspective changes. */
    fun withoutPerspective() = copy(tiltX = 0f, tiltY = 0f, rotate = 0f, stretchX = 0f, stretchY = 0f, corners = NO_CORNERS)

    companion object {
        val NO_CORNERS: List<Float> = List(8) { 0f }
        const val MAX_TILT = 40f
        const val MAX_ROTATE = 45f
        const val MAX_STRETCH = 0.5f
    }
}

/** Light and colour. Each value is -1..1 (sharpen, grain and fade 0..1); 0 is unchanged. */
data class Tone(
    val exposure: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val sharpen: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val filter: String = "none",
    val filterAmount: Float = 1f,
    /** Local contrast: brings out texture (or softens it) without harsh edges. */
    val clarity: Float = 0f,
    /** Cuts through haze and glare, or adds mist. */
    val dehaze: Float = 0f,
    /** Curve heights at 0, 25, 50, 75 and 100% brightness. */
    val curve: List<Float> = FLAT_CURVE,
    /** Hue, saturation and lightness for each colour of [mixerColours], -1..1. */
    val mixer: List<Float> = NO_MIX,
) {
    val hasCurve: Boolean get() = curve != FLAT_CURVE
    val hasMix: Boolean get() = mixer.any { it != 0f }
    val isIdentity: Boolean get() = this == Tone(filterAmount = filterAmount) || this == Tone()

    /** True when only plain colour maths is needed (no per-pixel curves). */
    val matrixOnly: Boolean
        get() = highlights == 0f && shadows == 0f && vibrance == 0f && fade == 0f && sharpen == 0f &&
            clarity == 0f && dehaze == 0f && !hasCurve && !hasMix

    fun get(key: String): Float = when (key) {
        "exposure" -> exposure; "brightness" -> brightness; "contrast" -> contrast
        "highlights" -> highlights; "shadows" -> shadows; "saturation" -> saturation
        "vibrance" -> vibrance; "warmth" -> warmth; "tint" -> tint; "fade" -> fade
        "sharpen" -> sharpen; "vignette" -> vignette; "grain" -> grain; "clarity" -> clarity; "dehaze" -> dehaze
        else -> 0f
    }

    fun with(key: String, v: Float): Tone = when (key) {
        "exposure" -> copy(exposure = v); "brightness" -> copy(brightness = v); "contrast" -> copy(contrast = v)
        "highlights" -> copy(highlights = v); "shadows" -> copy(shadows = v); "saturation" -> copy(saturation = v)
        "vibrance" -> copy(vibrance = v); "warmth" -> copy(warmth = v); "tint" -> copy(tint = v); "fade" -> copy(fade = v)
        "sharpen" -> copy(sharpen = v); "vignette" -> copy(vignette = v); "grain" -> copy(grain = v)
        "clarity" -> copy(clarity = v); "dehaze" -> copy(dehaze = v)
        else -> this
    }

    companion object {
        val FLAT_CURVE: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val NO_MIX: List<Float> = List(24) { 0f }
    }
}

/** A colour the mixer can change on its own: its name and place on the colour wheel. */
class MixerColour(val name: String, val hue: Float, val argb: Int)

val mixerColours = listOf(
    MixerColour("Red", 0f, 0xFFF2413B.toInt()), MixerColour("Orange", 30f, 0xFFF7923A.toInt()),
    MixerColour("Yellow", 58f, 0xFFF5DE3D.toInt()), MixerColour("Green", 115f, 0xFF45C955.toInt()),
    MixerColour("Aqua", 180f, 0xFF34CFCF.toInt()), MixerColour("Blue", 222f, 0xFF3B73F2.toInt()),
    MixerColour("Purple", 272f, 0xFF9150F0.toInt()), MixerColour("Pink", 322f, 0xFFF04FB0.toInt()),
)

/** How bright the wider area around each spot is, for Clarity: a small blurred copy of the photo's light. */
class LightMap(val mask: Mask) {
    companion object {
        /** From a small copy (about 300 pixels long) of the photo. */
        fun of(px: IntArray, w: Int, h: Int): LightMap {
            val v = FloatArray(w * h) { val c = px[it]; (((c shr 16) and 255) * 0.2126f + ((c shr 8) and 255) * 0.7152f + (c and 255) * 0.0722f) / 255f }
            repeat(2) { FocusMath.box(v, w, h, max(1, max(w, h) / 45)) }
            return LightMap(Mask(w, h, v))
        }
    }
}

/** One adjustment slider: key, name, and whether it goes both ways. */
data class Adjustment(val key: String, val label: String, val twoWay: Boolean = true, val videoToo: Boolean = false)

val adjustments = listOf(
    Adjustment("exposure", "Exposure", videoToo = true),
    Adjustment("brightness", "Brightness", videoToo = true),
    Adjustment("contrast", "Contrast", videoToo = true),
    Adjustment("highlights", "Highlights"),
    Adjustment("shadows", "Shadows"),
    Adjustment("saturation", "Saturation", videoToo = true),
    Adjustment("vibrance", "Vibrance"),
    Adjustment("warmth", "Warmth", videoToo = true),
    Adjustment("tint", "Tint", videoToo = true),
    Adjustment("fade", "Fade", twoWay = false),
    Adjustment("clarity", "Clarity"),
    Adjustment("dehaze", "Dehaze"),
    Adjustment("sharpen", "Sharpen", twoWay = false),
    Adjustment("vignette", "Vignette"),
    Adjustment("grain", "Grain", twoWay = false),
)

/** A pen line on the photo, in canvas parts (0..1). */
data class Stroke(
    val points: List<Float>,
    val color: Int,
    /** Width as a part of the canvas's longer side. */
    val width: Float,
    val alpha: Float = 1f,
    val highlighter: Boolean = false,
)

/** Text placed on the photo; [x], [y] its centre in canvas parts. */
data class TextItem(
    val id: Long,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    /** Text height as a part of the canvas's longer side. */
    val size: Float = 0.06f,
    val rotation: Float = 0f,
    val color: Int = 0xFFFFFFFF.toInt(),
    /** 0 plain, 1 shadow, 2 filled box, 3 outline. */
    val style: Int = 1,
    val bold: Boolean = true,
)

/** Everything one photo edit holds. Immutable, so undo keeps whole copies. */
data class EditDoc(
    val geometry: Geometry = Geometry(),
    val tone: Tone = Tone(),
    val strokes: List<Stroke> = emptyList(),
    val texts: List<TextItem> = emptyList(),
    /** Things erased, oldest first. */
    val heals: List<Heal> = emptyList(),
    val focus: Focus = Focus(),
) {
    val isUnchanged: Boolean get() = copy(focus = if (focus.isOn) focus else Focus()) == EditDoc()
}

/** A filter: a colour matrix plus optional tone changes, blended in by strength. */
data class FilterPreset(val id: String, val name: String, val matrix: FloatArray, val fade: Float = 0f, val vignette: Float = 0f)

// ---------------------------------------------------------------------------
// 3 x 3 projective maps (row-major, like android.graphics.Matrix values).

object Homography {
    val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    /** The map that sends the 4 points [src] (x,y pairs) to [dst]. Null when they are degenerate. */
    fun solve(src: FloatArray, dst: FloatArray): FloatArray? {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val x = src[2 * i].toDouble(); val y = src[2 * i + 1].toDouble()
            val u = dst[2 * i].toDouble(); val v = dst[2 * i + 1].toDouble()
            a[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
        }
        // Gaussian elimination with partial pivoting.
        for (col in 0 until 8) {
            var pivot = col
            for (r in col + 1 until 8) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-12) return null
            val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
            for (r in 0 until 8) {
                if (r == col) continue
                val f = a[r][col] / a[col][col]
                if (f == 0.0) continue
                for (c in col until 9) a[r][c] -= f * a[col][c]
            }
        }
        val h = FloatArray(9)
        for (i in 0 until 8) h[i] = (a[i][8] / a[i][i]).toFloat()
        h[8] = 1f
        return h
    }

    /** [a] after [b]: a point goes through [b] first. */
    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(9)
        for (i in 0 until 3) for (j in 0 until 3) {
            var s = 0f
            for (k in 0 until 3) s += a[i * 3 + k] * b[k * 3 + j]
            r[i * 3 + j] = s
        }
        return r
    }

    fun invert(m: FloatArray): FloatArray? {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        if (abs(det) < 1e-12f) return null
        val k = 1f / det
        return floatArrayOf(
            (e * i - f * h) * k, (c * h - b * i) * k, (b * f - c * e) * k,
            (f * g - d * i) * k, (a * i - c * g) * k, (c * d - a * f) * k,
            (d * h - e * g) * k, (b * g - a * h) * k, (a * e - b * d) * k,
        )
    }

    /** Maps one point; returns (x, y) or null when it goes behind the horizon. */
    fun map(m: FloatArray, x: Float, y: Float): Pair<Float, Float>? {
        val w = m[6] * x + m[7] * y + m[8]
        if (w <= 1e-6f) return null
        return (m[0] * x + m[1] * y + m[2]) / w to (m[3] * x + m[4] * y + m[5]) / w
    }
}

object EditMath {
    /** The canvas corners (TL, TR, BR, BL) where the photo's corners land after perspective. */
    fun quad(g: Geometry, w: Float, h: Float): FloatArray {
        val focal = max(w, h) * 1.1f
        val a = Math.toRadians(g.tiltY.toDouble())
        val b = Math.toRadians(g.tiltX.toDouble())
        val r = Math.toRadians(g.rotate.toDouble())
        val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b); val cr = cos(r); val sr = sin(r)
        val base = floatArrayOf(-w / 2, -h / 2, w / 2, -h / 2, w / 2, h / 2, -w / 2, h / 2)
        val out = FloatArray(8)
        for (i in 0 until 4) {
            val x = base[2 * i] * (1f + g.stretchX).toDouble()
            val y = base[2 * i + 1] * (1f + g.stretchY).toDouble()
            // Lean the top away (tiltY > 0) about the middle line.
            val y1 = y * ca
            val z1 = -y * sa
            // Turn the right side away (tiltX > 0).
            val x2 = x * cb - z1 * sb
            val z2 = x * sb + z1 * cb
            val k = focal / (focal + z2)
            val px = x2 * k
            val py = y1 * k
            val qx = px * cr - py * sr
            val qy = px * sr + py * cr
            out[2 * i] = (qx + w / 2 + g.corners[2 * i] * w).toFloat()
            out[2 * i + 1] = (qy + h / 2 + g.corners[2 * i + 1] * h).toFloat()
        }
        return out
    }

    /** Source (sw x sh) to canvas: the quarter turns and flips. */
    fun orientation(g: Geometry, sw: Float, sh: Float): FloatArray {
        val (cw, ch) = if (g.rot90 % 2 == 1) sh to sw else sw to sh
        val canvas = floatArrayOf(0f, 0f, cw, 0f, cw, ch, 0f, ch)
        val src = floatArrayOf(0f, 0f, sw, 0f, sw, sh, 0f, sh)
        val dst = FloatArray(8)
        val turns = ((g.rot90 % 4) + 4) % 4
        for (i in 0 until 4) {
            val j = (i + turns) % 4
            var x = canvas[2 * j]; var y = canvas[2 * j + 1]
            if (g.flipH) x = cw - x
            if (g.flipV) y = ch - y
            dst[2 * i] = x; dst[2 * i + 1] = y
        }
        return Homography.solve(src, dst) ?: Homography.IDENTITY
    }

    /** Canvas to canvas: the perspective alone. */
    fun perspective(g: Geometry, w: Float, h: Float): FloatArray {
        if (!g.hasPerspective) return Homography.IDENTITY.copyOf()
        val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        return Homography.solve(src, quad(g, w, h)) ?: Homography.IDENTITY.copyOf()
    }

    /** Source pixels to canvas pixels: turns and flips, then perspective. */
    fun full(g: Geometry, sw: Float, sh: Float): FloatArray {
        val (cw, ch) = if (g.rot90 % 2 == 1) sh to sw else sw to sh
        return Homography.concat(perspective(g, cw, ch), orientation(g, sw, sh))
    }

    private fun inside(q: FloatArray, x: Float, y: Float): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val ax = q[2 * i]; val ay = q[2 * i + 1]
            val bx = q[(2 * i + 2) % 8]; val by = q[(2 * i + 3) % 8]
            val cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            val s = if (cross > 1e-4f) 1 else if (cross < -1e-4f) -1 else 0
            if (s == 0) continue
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    /**
     * The crop actually used. With [Fill.Crop] the crop shrinks about its
     * middle until no empty corner shows.
     */
    fun effectiveCrop(g: Geometry, w: Float, h: Float): Crop {
        val c = g.crop
        if (g.fill != Fill.Crop || !g.hasPerspective) return c
        val q = quad(g, w, h)
        fun fits(s: Float): Boolean {
            val hw = c.w * w * s / 2; val hh = c.h * h * s / 2
            val cx = c.cx * w; val cy = c.cy * h
            return inside(q, cx - hw, cy - hh) && inside(q, cx + hw, cy - hh) &&
                inside(q, cx + hw, cy + hh) && inside(q, cx - hw, cy + hh)
        }
        if (fits(1f)) return c
        var lo = 0f; var hi = 1f
        repeat(22) {
            val mid = (lo + hi) / 2
            if (fits(mid)) lo = mid else hi = mid
        }
        if (lo < 0.05f) return c
        val hw = c.w * lo / 2; val hh = c.h * lo / 2
        return Crop(c.cx - hw, c.cy - hh, c.cx + hw, c.cy + hh)
    }

    /** A crop of [aspect] (canvas pixels w/h) as big as fits, centred on [around]. */
    fun cropForAspect(aspect: Float, w: Float, h: Float, around: Crop = Crop()): Crop {
        if (aspect <= 0f) return around
        val canvasAspect = w / h
        // Parts of the canvas.
        var cw: Float; var chh: Float
        if (aspect > canvasAspect) { cw = 1f; chh = canvasAspect / aspect } else { chh = 1f; cw = aspect / canvasAspect }
        // Keep roughly the old size if it was smaller.
        val k = min(1f, max(around.w / cw, around.h / chh)).coerceAtLeast(0.2f)
        cw *= k; chh *= k
        val cx = around.cx.coerceIn(cw / 2, 1f - cw / 2)
        val cy = around.cy.coerceIn(chh / 2, 1f - chh / 2)
        return Crop(cx - cw / 2, cy - chh / 2, cx + cw / 2, cy + chh / 2)
    }

    /** Turns the canvas a quarter clockwise, carrying the crop, corners and stretch along. */
    fun turnClockwise(g: Geometry): Geometry {
        val c = g.crop
        val turned = Crop(1f - c.b, c.l, 1f - c.t, c.r)
        return g.copy(
            rot90 = (g.rot90 + 1) % 4,
            crop = turned,
            aspect = if (g.aspect > 0f) 1f / g.aspect else g.aspect,
            // Perspective is set up for the old way round; start it fresh.
            tiltX = 0f, tiltY = 0f, stretchX = 0f, stretchY = 0f, corners = Geometry.NO_CORNERS,
        )
    }

    /** The canvas size the saved photo will have, before scaling. */
    fun outputSize(g: Geometry, sw: Int, sh: Int): Pair<Int, Int> {
        val (cw, ch) = g.canvasSize(sw, sh)
        val c = effectiveCrop(g, cw.toFloat(), ch.toFloat())
        return max(1, (c.w * cw).roundToInt()) to max(1, (c.h * ch).roundToInt())
    }
}

// ---------------------------------------------------------------------------
// Colour.

/**
 * Colour matrices in Android's ColorMatrix layout: 4 rows of 5 (r, g, b, a,
 * offset), offsets in 0..255.
 */
object ColorMath {
    fun identity() = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** [a] after [b]. */
    fun concat(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(20)
        for (i in 0 until 4) {
            for (j in 0 until 5) {
                var s = 0f
                for (k in 0 until 4) s += a[i * 5 + k] * b[k * 5 + j]
                if (j == 4) s += a[i * 5 + 4]
                r[i * 5 + j] = s
            }
        }
        return r
    }

    fun scale(r: Float, g: Float, b: Float) = floatArrayOf(
        r, 0f, 0f, 0f, 0f,
        0f, g, 0f, 0f, 0f,
        0f, 0f, b, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    fun saturation(s: Float): FloatArray {
        val lr = 0.2126f; val lg = 0.7152f; val lb = 0.0722f
        val i = 1f - s
        return floatArrayOf(
            lr * i + s, lg * i, lb * i, 0f, 0f,
            lr * i, lg * i + s, lb * i, 0f, 0f,
            lr * i, lg * i, lb * i + s, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun contrast(k: Float, offset: Float = 0f): FloatArray {
        val o = 128f * (1f - k) + offset
        return floatArrayOf(
            k, 0f, 0f, 0f, o,
            0f, k, 0f, 0f, o,
            0f, 0f, k, 0f, o,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    fun blend(m: FloatArray, amount: Float): FloatArray {
        val id = identity()
        return FloatArray(20) { id[it] + (m[it] - id[it]) * amount }
    }

    /** Everything in [t] that a colour matrix can do, plus the filter. */
    fun matrix(t: Tone): FloatArray {
        var m = identity()
        if (t.exposure != 0f) {
            val e = 2f.pow(t.exposure * 1.5f)
            m = concat(scale(e, e, e), m)
        }
        if (t.contrast != 0f || t.brightness != 0f) {
            val k = if (t.contrast >= 0f) 1f + t.contrast * 0.9f else 1f + t.contrast * 0.7f
            m = concat(contrast(k, t.brightness * 70f), m)
        }
        if (t.saturation != 0f) m = concat(saturation(1f + t.saturation), m)
        if (t.warmth != 0f || t.tint != 0f) {
            val w = t.warmth * 0.14f
            val ti = t.tint * 0.1f
            m = concat(scale(1f + w + ti * 0.5f, 1f - ti, 1f - w + ti * 0.5f), m)
        }
        val f = filterById(t.filter)
        if (f != null && t.filterAmount > 0f) m = concat(blend(f.matrix, t.filterAmount), m)
        return m
    }

    /**
     * The same matrix as a 4 x 4 column-major GL matrix for colours in 0..1,
     * with the offsets carried by the alpha column (alpha is 1 for video).
     */
    fun toGl(m: FloatArray): FloatArray {
        val gl = FloatArray(16)
        for (row in 0 until 3) {
            for (col in 0 until 3) gl[col * 4 + row] = m[row * 5 + col]
            gl[3 * 4 + row] = m[row * 5 + 4] / 255f
        }
        gl[15] = 1f
        return gl
    }

    private fun clamp8(v: Float): Int = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + 0.5f).toInt()

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** The curve as 256 steps: smooth through its five points and never bending back on itself. */
    fun curveTable(p: List<Float>): FloatArray {
        val d = FloatArray(4) { (p[it + 1] - p[it]) * 4f }
        val m = FloatArray(5)
        m[0] = d[0]; m[4] = d[3]
        for (i in 1..3) m[i] = if (d[i - 1] * d[i] <= 0f) 0f else 2f * d[i - 1] * d[i] / (d[i - 1] + d[i])
        return FloatArray(256) { k ->
            val x = k / 255f * 4f
            val i = min(3, x.toInt()); val t = x - i
            val t2 = t * t; val t3 = t2 * t
            ((2 * t3 - 3 * t2 + 1) * p[i] + (t3 - 2 * t2 + t) * m[i] / 4f + (3 * t2 - 2 * t3) * p[i + 1] + (t3 - t2) * m[i + 1] / 4f).coerceIn(0f, 1f)
        }
    }

    /** Changes one colour (r, g, b in 0..1, in place) by the mixer's settings for its hue. */
    fun mix(c: FloatArray, mixer: List<Float>) {
        val mx = max(c[0], max(c[1], c[2])); val mn = min(c[0], min(c[1], c[2]))
        val d = mx - mn
        if (d < 0.004f) return
        var hue = when (mx) {
            c[0] -> 60f * (((c[1] - c[2]) / d + 6f) % 6f)
            c[1] -> 60f * ((c[2] - c[0]) / d + 2f)
            else -> 60f * ((c[0] - c[1]) / d + 4f)
        }
        // Between two neighbouring colours, take some of each.
        var i = mixerColours.lastIndex
        for (k in mixerColours.indices) if (hue >= mixerColours[k].hue) i = k
        val j = (i + 1) % mixerColours.size
        val from = mixerColours[i].hue
        val to = if (j == 0) 360f else mixerColours[j].hue
        val f = smooth(0f, 1f, (hue - from) / (to - from))
        fun v(o: Int) = mixer[i * 3 + o] * (1 - f) + mixer[j * 3 + o] * f
        val dh = v(0); val ds = v(1); val dl = v(2)
        if (dh == 0f && ds == 0f && dl == 0f) return
        val sat = d / max(mx, 0.001f)
        hue = (hue + dh * 32f + 360f) % 360f
        // Near-grey pixels hardly change, so skin and shadows don't turn blotchy.
        val sure = min(1f, sat * 3f)
        val s2 = (sat * (1f + ds * (if (ds > 0) 0.9f else 1f))).coerceIn(0f, 1f)
        val v2 = (mx * (1f + dl * 0.55f * sure)).coerceIn(0f, 1f)
        val h6 = hue / 60f
        val k = h6.toInt() % 6; val q = h6 - h6.toInt()
        val a = v2 * (1 - s2); val b = v2 * (1 - s2 * q); val e = v2 * (1 - s2 * (1 - q))
        when (k) {
            0 -> { c[0] = v2; c[1] = e; c[2] = a }
            1 -> { c[0] = b; c[1] = v2; c[2] = a }
            2 -> { c[0] = a; c[1] = v2; c[2] = e }
            3 -> { c[0] = a; c[1] = b; c[2] = v2 }
            4 -> { c[0] = e; c[1] = a; c[2] = v2 }
            else -> { c[0] = v2; c[1] = a; c[2] = b }
        }
    }

    /**
     * Applies [t]'s colour work to ARGB [px] in place (vignette and grain are drawn later).
     * [px] may be some rows of a taller photo: it starts at row [y0] of [fullH].
     * [light] is needed for Clarity.
     */
    fun apply(px: IntArray, w: Int, h: Int, t: Tone, light: LightMap? = null, y0: Int = 0, fullH: Int = h) {
        if (t.sharpen > 0f) sharpen(px, w, h, t.sharpen)
        val preset = filterById(t.filter)
        val fade = t.fade + (preset?.fade ?: 0f) * t.filterAmount
        val m = matrix(t)
        val identity = m.contentEquals(identity())
        val curves = t.highlights != 0f || t.shadows != 0f || t.vibrance != 0f || fade != 0f ||
            t.dehaze != 0f || t.hasCurve || t.hasMix || (t.clarity != 0f && light != null)
        val clarity = if (light != null) t.clarity else 0f
        val table = if (t.hasCurve) curveTable(t.curve) else null
        val mixer = if (t.hasMix) t.mixer else null
        val rgb = FloatArray(3)
        if (identity && !curves) return
        val m0 = m[0]; val m1 = m[1]; val m2 = m[2]; val m4 = m[4]
        val m5 = m[5]; val m6 = m[6]; val m7 = m[7]; val m9 = m[9]
        val m10 = m[10]; val m11 = m[11]; val m12 = m[12]; val m14 = m[14]
        val hi = t.highlights; val sh = t.shadows; val vib = t.vibrance
        for (i in px.indices) {
            val c = px[i]
            val a = c ushr 24
            var r = ((c shr 16) and 255).toFloat()
            var g = ((c shr 8) and 255).toFloat()
            var b = (c and 255).toFloat()
            // How far this spot stands out from the area around it.
            val stand = if (clarity == 0f) 0f
            else (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f - light!!.mask.at((i % w + 0.5f) / w, (y0 + i / w + 0.5f) / fullH)
            if (!identity) {
                val nr = m0 * r + m1 * g + m2 * b + m4
                val ng = m5 * r + m6 * g + m7 * b + m9
                val nb = m10 * r + m11 * g + m12 * b + m14
                r = nr; g = ng; b = nb
            }
            if (curves) {
                r = r.coerceIn(0f, 255f) / 255f; g = g.coerceIn(0f, 255f) / 255f; b = b.coerceIn(0f, 255f) / 255f
                if (t.dehaze != 0f) {
                    // Haze lifts the darks and washes colour out; take that away (or add it).
                    val veil = 0.2f * t.dehaze
                    val k = 1f / (1f - veil)
                    r = (r - veil * 0.9f) * k; g = (g - veil * 0.9f) * k; b = (b - veil * 0.9f) * k
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val s = 1f + 0.25f * t.dehaze
                    r = (l + (r - l) * s).coerceIn(0f, 1f); g = (l + (g - l) * s).coerceIn(0f, 1f); b = (l + (b - l) * s).coerceIn(0f, 1f)
                }
                if (clarity != 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    // Strongest in the middle tones, so nothing clips.
                    val add = clarity * stand * (if (clarity > 0) 1.1f else 0.75f) * (1f - (2f * l - 1f) * (2f * l - 1f)).coerceAtLeast(0f)
                    r = (r + add).coerceIn(0f, 1f); g = (g + add).coerceIn(0f, 1f); b = (b + add).coerceIn(0f, 1f)
                }
                if (hi != 0f || sh != 0f) {
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    var nl = l
                    if (sh != 0f) {
                        val wgt = 1f - smooth(0f, 0.6f, l)
                        nl += sh * 0.45f * wgt * (if (sh > 0f) (1f - l) * 0.9f + 0.1f else l)
                    }
                    if (hi != 0f) {
                        val wgt = smooth(0.4f, 1f, l)
                        nl += hi * 0.45f * wgt * (if (hi > 0f) (1f - l) else l * 0.9f + 0.1f)
                    }
                    if (l > 0.002f) {
                        val k = nl / l
                        r *= k; g *= k; b *= k
                    } else {
                        r = nl; g = nl; b = nl
                    }
                }
                if (vib != 0f) {
                    val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                    val sat = mx - mn
                    val l = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val k = 1f + vib * (1f - sat).coerceIn(0f, 1f) * (if (vib > 0) 1.1f else 1f)
                    r = l + (r - l) * k; g = l + (g - l) * k; b = l + (b - l) * k
                }
                if (mixer != null) {
                    rgb[0] = r.coerceIn(0f, 1f); rgb[1] = g.coerceIn(0f, 1f); rgb[2] = b.coerceIn(0f, 1f)
                    mix(rgb, mixer)
                    r = rgb[0]; g = rgb[1]; b = rgb[2]
                }
                if (table != null) {
                    r = table[(r * 255f + 0.5f).toInt().coerceIn(0, 255)]
                    g = table[(g * 255f + 0.5f).toInt().coerceIn(0, 255)]
                    b = table[(b * 255f + 0.5f).toInt().coerceIn(0, 255)]
                }
                if (fade != 0f) {
                    val lift = 0.11f * fade
                    val k = 1f - 0.2f * fade
                    r = lift + r * k; g = lift + g * k; b = lift + b * k
                }
                r *= 255f; g *= 255f; b *= 255f
            }
            px[i] = (a shl 24) or (clamp8(r) shl 16) or (clamp8(g) shl 8) or clamp8(b)
        }
    }

    /** Unsharp mask with a 3 x 3 box blur. */
    fun sharpen(px: IntArray, w: Int, h: Int, amount: Float) {
        if (w < 3 || h < 3) return
        val src = px.copyOf()
        val k = amount * 1.6f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                var sr = 0; var sg = 0; var sb = 0
                for (dy in -1..1) {
                    val o = row + dy * w + x
                    for (dx in -1..1) {
                        val c = src[o + dx]
                        sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
                    }
                }
                val c = src[row + x]
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                val nr = r + k * (r - sr / 9f); val ng = g + k * (g - sg / 9f); val nb = b + k * (b - sb / 9f)
                px[row + x] = (c and -0x1000000) or (clamp8(nr) shl 16) or (clamp8(ng) shl 8) or clamp8(nb)
            }
        }
    }

    /**
     * A one-tap fix: brings the middle tones to a pleasant level and
     * stretches the contrast, from the photo's own brightness spread.
     */
    fun autoTone(px: IntArray): Tone {
        val hist = IntArray(256)
        var satSum = 0.0
        val step = max(1, px.size / 200_000)
        var n = 0
        var i = 0
        while (i < px.size) {
            val c = px[i]
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            val l = (0.2126f * r + 0.7152f * g + 0.0722f * b).toInt().coerceIn(0, 255)
            hist[l]++
            satSum += (max(r, max(g, b)) - min(r, min(g, b))) / 255.0
            n++
            i += step
        }
        if (n == 0) return Tone()
        fun pct(p: Float): Int {
            val target = (n * p).toInt()
            var acc = 0
            for (v in 0 until 256) { acc += hist[v]; if (acc >= target) return v }
            return 255
        }
        val lo = pct(0.01f); val hi = pct(0.99f); val mid = pct(0.5f)
        val spread = (hi - lo).coerceAtLeast(16)
        val contrast = ((235f / spread - 1f) / 0.9f).coerceIn(-0.2f, 0.45f)
        val exposure = (ln2(118f / mid.coerceAtLeast(8)) / 1.5f).coerceIn(-0.5f, 0.6f)
        val shadows = if (lo < 12) 0.2f else 0f
        val highlights = if (hi > 248) -0.25f else 0f
        val sat = (satSum / n).toFloat()
        val vibrance = if (sat < 0.25f) 0.25f else 0.1f
        return Tone(
            exposure = round2(exposure), contrast = round2(contrast), shadows = shadows,
            highlights = highlights, vibrance = vibrance,
        )
    }

    private fun ln2(v: Float) = (kotlin.math.ln(v.toDouble()) / kotlin.math.ln(2.0)).toFloat()
    private fun round2(v: Float) = (v * 100).roundToInt() / 100f
}

private fun lum(r: Float, g: Float, b: Float) = floatArrayOf(
    r * 0.2126f, r * 0.7152f, r * 0.0722f, 0f, 0f,
    g * 0.2126f, g * 0.7152f, g * 0.0722f, 0f, 0f,
    b * 0.2126f, b * 0.7152f, b * 0.0722f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

private fun m(vararg v: Float) = v

val filterPresets: List<FilterPreset> = listOf(
    FilterPreset("vivid", "Vivid", ColorMath.concat(ColorMath.contrast(1.12f), ColorMath.saturation(1.4f))),
    FilterPreset("pop", "Pop", ColorMath.concat(ColorMath.contrast(1.2f, 4f), ColorMath.saturation(1.6f))),
    FilterPreset("warm", "Warm", ColorMath.concat(ColorMath.scale(1.1f, 1.02f, 0.86f), ColorMath.saturation(1.1f))),
    FilterPreset("cool", "Cool", ColorMath.concat(ColorMath.scale(0.9f, 1.0f, 1.12f), ColorMath.contrast(1.05f))),
    FilterPreset("golden", "Golden", ColorMath.concat(ColorMath.contrast(1.08f, 6f), ColorMath.scale(1.14f, 1.04f, 0.8f))),
    FilterPreset(
        "teal", "Teal & orange",
        m(
            1.12f, 0.06f, -0.12f, 0f, 2f,
            -0.04f, 1.02f, 0.04f, 0f, 0f,
            -0.08f, 0.1f, 1.08f, 0f, 6f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
    FilterPreset("lush", "Lush", ColorMath.concat(ColorMath.scale(0.96f, 1.1f, 0.95f), ColorMath.saturation(1.25f))),
    FilterPreset("rose", "Rose", ColorMath.concat(ColorMath.scale(1.1f, 0.96f, 1.04f), ColorMath.contrast(0.96f, 8f)), fade = 0.15f),
    FilterPreset("matte", "Matte", ColorMath.concat(ColorMath.contrast(0.88f), ColorMath.saturation(0.85f)), fade = 0.5f),
    FilterPreset("vintage", "Vintage",
        ColorMath.concat(ColorMath.scale(1.08f, 1.0f, 0.82f), ColorMath.blend(lum(1.07f, 0.95f, 0.78f), 0.45f)), fade = 0.35f, vignette = 0.3f),
    FilterPreset("drama", "Drama", ColorMath.concat(ColorMath.contrast(1.38f), ColorMath.saturation(0.82f)), vignette = 0.35f),
    FilterPreset("portra", "Portra", ColorMath.concat(ColorMath.scale(1.06f, 1.01f, 0.93f), ColorMath.concat(ColorMath.contrast(0.95f, 7f), ColorMath.saturation(1.08f))), fade = 0.18f),
    FilterPreset("chrome", "Chrome", ColorMath.concat(ColorMath.contrast(1.18f), ColorMath.concat(ColorMath.scale(0.99f, 1.01f, 1.03f), ColorMath.saturation(0.78f)))),
    FilterPreset("cyber", "Cyber", ColorMath.concat(ColorMath.contrast(1.15f), m(
        1.1f, -0.05f, 0.18f, 0f, 4f, -0.06f, 0.92f, 0.16f, 0f, 0f, 0.1f, 0.05f, 1.2f, 0f, 10f, 0f, 0f, 0f, 1f, 0f,
    )), vignette = 0.2f),
    FilterPreset("dusk", "Dusk", ColorMath.concat(ColorMath.scale(1.08f, 0.94f, 1.08f), ColorMath.contrast(1.04f, -8f)), fade = 0.1f, vignette = 0.2f),
    FilterPreset("mint", "Mint", ColorMath.concat(ColorMath.scale(0.95f, 1.06f, 1.02f), ColorMath.concat(ColorMath.contrast(0.94f, 9f), ColorMath.saturation(0.9f))), fade = 0.2f),
    FilterPreset("mono", "Mono", lum(1f, 1f, 1f)),
    FilterPreset("noir", "Noir", ColorMath.concat(ColorMath.contrast(1.45f, -6f), lum(1f, 1f, 1f)), vignette = 0.4f),
    FilterPreset("silver", "Silver", ColorMath.concat(ColorMath.contrast(0.92f, 10f), lum(1f, 1f, 1.02f)), fade = 0.25f),
    FilterPreset("sepia", "Sepia", lum(1.07f, 0.95f, 0.78f)),
)

fun filterById(id: String): FilterPreset? = filterPresets.firstOrNull { it.id == id }

/** The vignette a filter adds on top of the slider. */
fun effectiveVignette(t: Tone): Float = (t.vignette + (filterById(t.filter)?.vignette ?: 0f) * t.filterAmount).coerceIn(-1f, 1.2f)

/** Distance from [p] to the segment [a]-[b]. */
fun distToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax; val dy = by - ay
    val len2 = dx * dx + dy * dy
    val t = if (len2 < 1e-9f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
    val qx = ax + t * dx - px; val qy = ay + t * dy - py
    return sqrt(qx * qx + qy * qy)
}

internal val DEG = (180.0 / PI).toFloat()
