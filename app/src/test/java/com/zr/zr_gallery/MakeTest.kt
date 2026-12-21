package com.zr.zr_gallery

import com.zr.zr_gallery.model.AnimatedWebp
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.EditDoc
import com.zr.zr_gallery.model.Focus
import com.zr.zr_gallery.model.FocusMath
import com.zr.zr_gallery.model.GifEncoder
import com.zr.zr_gallery.model.Heal
import com.zr.zr_gallery.model.Inpaint
import com.zr.zr_gallery.model.LightMap
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.boomerang
import com.zr.zr_gallery.model.fadeAt
import com.zr.zr_gallery.model.speedRamps
import com.zr.zr_gallery.model.videoEffects
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max

/** Stickers, GIFs, and the editors' newer tools. */
class MakeTest {
    private fun rgb(r: Int, g: Int, b: Int) = (255 shl 24) or (r shl 16) or (g shl 8) or b

    private class Picture(val width: Int, val at: (Int, Int) -> Int)

    /**
     * Reads a GIF with the computer's own decoder. Called by name, as Java's
     * desktop classes are there when tests run but not when Android code compiles.
     */
    private fun readGif(bytes: ByteArray): List<Picture> {
        val io = Class.forName("javax.imageio.ImageIO")
        val reader = Class.forName("javax.imageio.ImageReader")
        val image = Class.forName("java.awt.image.BufferedImage")
        val int = Int::class.javaPrimitiveType!!
        val r = (io.getMethod("getImageReadersByFormatName", String::class.java).invoke(null, "gif") as Iterator<*>).next()
        reader.getMethod("setInput", Any::class.java).invoke(r, io.getMethod("createImageInputStream", Any::class.java).invoke(null, ByteArrayInputStream(bytes)))
        val n = reader.getMethod("getNumImages", Boolean::class.javaPrimitiveType!!).invoke(r, true) as Int
        val getRgb = image.getMethod("getRGB", int, int)
        return List(n) { i ->
            val img = reader.getMethod("read", int).invoke(r, i)
            Picture(image.getMethod("getWidth").invoke(img) as Int) { x, y -> getRgb.invoke(img, x, y) as Int }
        }
    }

    @Test fun gifReadsBackWithTheSameColours() {
        val w = 61; val h = 47
        val frames = List(3) { f -> IntArray(w * h) { i -> if (i % w < 10) 0 else rgb((i % w) * 4, (i / w) * 5, f * 100) } }
        val out = ByteArrayOutputStream()
        GifEncoder(out, w, h).apply { frames.forEach { frame(it, 80) }; finish() }
        val images = readGif(out.toByteArray())
        assertEquals(3, images.size)
        for (f in 0..2) {
            val img = images[f]
            assertEquals(w, img.width)
            var worst = 0
            for (i in 0 until w * h) {
                val c = img.at(i % w, i / w)
                if (i % w < 10) assertEquals(0, c ushr 24)
                else for (s in intArrayOf(16, 8, 0)) worst = max(worst, abs(((c shr s) and 255) - ((frames[f][i] shr s) and 255)))
            }
            assertTrue("off by $worst", worst < 32)
        }
    }

    @Test fun gifSurvivesNoise() {
        // Noise fills the code table again and again.
        val r = java.util.Random(1)
        val px = IntArray(300 * 200) { rgb(r.nextInt(256), r.nextInt(256), r.nextInt(256)) }
        val out = ByteArrayOutputStream()
        GifEncoder(out, 300, 200).apply { frame(px, 100); finish() }
        assertEquals(300, readGif(out.toByteArray()).single().width)
    }

    @Test fun webpFramesAreWrappedWhole() {
        fun still(n: Int): ByteArray {
            val body = "WEBPVP8L".toByteArray() + byteArrayOf(n.toByte(), 0, 0, 0) + ByteArray(n) { 7 } + ByteArray(n % 2)
            return "RIFF".toByteArray() + byteArrayOf(body.size.toByte(), 0, 0, 0) + body
        }
        val out = AnimatedWebp.join(512, 512, listOf(AnimatedWebp.Frame(still(9), 100), AnimatedWebp.Frame(still(12), 2)))
        val size = (out[4].toInt() and 255) or ((out[5].toInt() and 255) shl 8)
        assertEquals(out.size - 8, size)
        assertEquals(0, out.size % 2)
        val text = String(out, Charsets.ISO_8859_1)
        assertEquals(3, text.split("ANMF").size)
        // The shortest frame WhatsApp takes is 8 ms.
        val second = text.lastIndexOf("ANMF") + 8
        assertEquals(8, out[second + 12].toInt())
    }

    @Test fun boomerangHasNoRepeatedEnds() {
        assertEquals(listOf(0, 1, 2, 3, 2, 1), boomerang(4))
        assertEquals(listOf(0, 1), boomerang(2))
    }

    // Photo tools ---------------------------------------------------------------------------------

    @Test fun flatCurveChangesNothing() {
        ColorMath.curveTable(Tone.FLAT_CURVE).forEachIndexed { i, v -> assertEquals(i / 255f, v, 0.002f) }
        val t = ColorMath.curveTable(listOf(0f, 0.6f, 0.62f, 0.9f, 1f))
        for (i in 1..255) assertTrue(t[i] >= t[i - 1] - 1e-4f)
    }

    @Test fun mixerChangesOnlyItsColour() {
        val mix = Tone.NO_MIX.toMutableList().also { it[5 * 3 + 1] = -1f } // blue saturation to nothing
        val px = intArrayOf(rgb(40, 80, 230), rgb(230, 60, 50), rgb(128, 128, 128))
        val out = px.copyOf()
        ColorMath.apply(out, 3, 1, Tone(mixer = mix))
        val b = out[0]
        assertTrue(abs((b and 255) - ((b shr 16) and 255)) < 40)
        assertEquals(px[1], out[1]); assertEquals(px[2], out[2])
    }

    @Test fun clarityIsTheSameWholeOrInBands() {
        val w = 60; val h = 40
        val px = IntArray(w * h) { rgb((it % w) * 4, (it / w) * 6, if ((it / 7) % 2 == 0) 200 else 60) }
        val light = LightMap.of(px, w, h)
        val t = Tone(clarity = 0.8f, dehaze = 0.3f)
        val whole = px.copyOf().also { ColorMath.apply(it, w, h, t, light) }
        val bottom = px.copyOfRange(20 * w, h * w).also { ColorMath.apply(it, w, 20, t, light, 20, h) }
        assertArrayEquals(whole.copyOfRange(20 * w, h * w), bottom)
        assertTrue(whole.indices.any { whole[it] != px[it] })
    }

    @Test fun focusKeepsTheMiddle() {
        val w = 80; val h = 80
        val px = IntArray(w * h) { if ((it % w + it / w) % 2 == 0) rgb(255, 0, 0) else rgb(0, 0, 255) }
        for (effect in listOf("blur", "mono", "dark", "white")) {
            val f = Focus("circle", effect, 1f, size = 0.2f, soft = 0f)
            val out = px.copyOf()
            FocusMath.apply(out, w, h, 0, h, f, null, FocusMath.blur(px, w, h, f, null))
            assertEquals(px[40 * w + 40], out[40 * w + 40])
            assertTrue(effect, px[0] != out[0])
        }
        assertTrue(EditDoc(focus = Focus(effect = "mono")).isUnchanged)
    }

    @Test fun eraseFillsWithTheSurroundings() {
        val w = 160; val h = 120
        // Stripes with a red blot in the middle.
        fun clean(i: Int) = if ((i % w) / 8 % 2 == 0) rgb(200, 200, 60) else rgb(60, 120, 60)
        val px = IntArray(w * h) { i -> val x = i % w - 80; val y = i / w - 60; if (x * x + y * y < 144) rgb(255, 0, 0) else clean(i) }
        Inpaint.heal(px, w, h, Heal(listOf(0.5f, 0.5f), 30f / 160))
        var err = 0.0; var n = 0
        for (i in px.indices) {
            val x = i % w - 80; val y = i / w - 60
            if (x * x + y * y >= 144) continue
            for (s in intArrayOf(16, 8, 0)) { err += abs(((px[i] shr s) and 255) - ((clean(i) shr s) and 255)); n++ }
        }
        assertTrue("average error ${err / n}", err / n < 25)
    }

    @Test fun eraseAtTheEdgeOrEverywhereIsSafe() {
        val px = IntArray(50 * 40) { rgb(it % 255, 10, 10) }
        for (p in listOf(listOf(0f, 0f), listOf(1f, 1f), listOf(0f, 0.5f, 1f, 0.5f), listOf(-0.2f, 1.3f))) for (width in listOf(0.01f, 0.3f, 3f)) Inpaint.heal(px, 50, 40, Heal(p, width))
    }

    // Video tools ---------------------------------------------------------------------------------

    @Test fun movingEffectsNeverShowAnEdge() {
        for (fx in videoEffects) {
            val move = fx.move ?: continue
            for (k in 0..600) {
                val m = move(k / 60f, k / 600f)
                // The frame's corners, seen from the moved picture, must stay on it (16:9, the tightest usual shape).
                val a = Math.toRadians(-m.turn.toDouble()); val asp = 16.0 / 9
                for (sx in listOf(-0.5, 0.5)) for (sy in listOf(-0.5, 0.5)) {
                    val x = (sx - m.dx) * asp; val y = sy - m.dy
                    val u = (x * Math.cos(a) - y * Math.sin(a)) / m.scale / asp
                    val v = (x * Math.sin(a) + y * Math.cos(a)) / m.scale
                    if (fx.id != "pulse" || m.scale >= 1f) assertTrue("${fx.id} at $k: $u $v", abs(u) <= 0.5005 && abs(v) <= 0.5005)
                }
            }
        }
    }

    @Test fun fadesStartAndEndBlack() {
        assertEquals(0f, fadeAt(0, 5000, 500, 500), 0f)
        assertEquals(1f, fadeAt(2500, 5000, 500, 500), 0f)
        assertEquals(0f, fadeAt(5000, 5000, 500, 500), 0f)
        assertEquals(1f, fadeAt(0, 5000, 0, 0), 0f)
    }

    @Test fun rampTimesAddUp() {
        for (r in speedRamps) {
            assertEquals(r.playTime(10_000).toDouble(), r.played(10_000, 10_000).toDouble(), 2.0)
            assertEquals(0L, r.played(0, 10_000))
            for (k in 1..50) assertTrue(r.played(k * 200L, 10_000) > r.played((k - 1) * 200L, 10_000))
        }
    }

    @Test fun rampStepsAlwaysMoveOn() {
        // The saved video asks for the next step's time again and again; a repeated answer would hang it.
        for (r in speedRamps) for (length in listOf(1L, 7L, 999_999L, 10_000_001L, 3_600_000_123L)) {
            val s = r.starts(length)
            assertEquals(0L, s[0])
            for (i in 1 until s.size) assertTrue(s[i] >= s[i - 1] && s[i] <= length)
            for (i in s.indices) assertTrue(s.indexOfLast { it <= s[i] } >= i)
        }
    }
}
