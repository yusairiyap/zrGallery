package com.zr.zr_gallery

import com.zr.zr_gallery.model.AutoMode
import com.zr.zr_gallery.model.AutoStraighten
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.EditMath
import com.zr.zr_gallery.model.Fill
import com.zr.zr_gallery.model.Geometry
import com.zr.zr_gallery.model.Homography
import com.zr.zr_gallery.model.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EditTest {
    private fun near(a: Float, b: Float, tol: Float = 0.01f) = assertTrue("$a vs $b", abs(a - b) <= tol)

    @Test
    fun homographyMapsCornersExactly() {
        val src = floatArrayOf(0f, 0f, 100f, 0f, 100f, 50f, 0f, 50f)
        val dst = floatArrayOf(10f, 5f, 90f, 0f, 100f, 60f, -5f, 45f)
        val h = Homography.solve(src, dst)!!
        for (i in 0 until 4) {
            val p = Homography.map(h, src[2 * i], src[2 * i + 1])!!
            near(p.first, dst[2 * i], 0.01f); near(p.second, dst[2 * i + 1], 0.01f)
        }
        val inv = Homography.invert(h)!!
        val back = Homography.map(inv, dst[2], dst[3])!!
        near(back.first, 100f, 0.02f); near(back.second, 0f, 0.02f)
    }

    @Test
    fun noPerspectiveIsIdentity() {
        val g = Geometry()
        val q = EditMath.quad(g, 400f, 300f)
        assertEquals(listOf(0f, 0f, 400f, 0f, 400f, 300f, 0f, 300f), q.map { Math.round(it * 1000) / 1000f })
    }

    @Test
    fun tiltingTheTopAwayNarrowsIt() {
        val q = EditMath.quad(Geometry(tiltY = 20f), 400f, 300f)
        val topWidth = q[2] - q[0]
        val bottomWidth = q[4] - q[6]
        assertTrue(topWidth < bottomWidth)
    }

    @Test
    fun stretchWidensTheQuad() {
        val q = EditMath.quad(Geometry(stretchX = 0.2f), 400f, 300f)
        near(q[2] - q[0], 480f, 0.1f)
    }

    @Test
    fun quarterTurnSwapsSize() {
        val g = Geometry(rot90 = 1)
        assertEquals(300 to 400, g.canvasSize(400, 300))
        val o = EditMath.orientation(g, 400f, 300f)
        // The source's top left goes to the canvas's top right.
        val p = Homography.map(o, 0f, 0f)!!
        near(p.first, 300f, 0.01f); near(p.second, 0f, 0.01f)
    }

    @Test
    fun autoCropRemovesEmptyCorners() {
        val g = Geometry(rotate = 8f, fill = Fill.Crop)
        val c = EditMath.effectiveCrop(g, 400f, 300f)
        assertTrue(c.w < 1f && c.h < 1f)
        // Same shape as the canvas.
        near(c.w, c.h, 0.01f)
        val keep = EditMath.effectiveCrop(g.copy(fill = Fill.Mirror), 400f, 300f)
        assertEquals(Crop(), keep)
    }

    @Test
    fun aspectCropKeepsShape() {
        val c = EditMath.cropForAspect(1f, 400f, 300f)
        near(c.w * 400f, c.h * 300f, 0.5f)
        assertTrue(c.l >= 0f && c.r <= 1f)
    }

    @Test
    fun identityToneLeavesPixels() {
        val px = intArrayOf(0xFF102030.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0x80FF8040.toInt())
        val copy = px.copyOf()
        ColorMath.apply(px, 2, 2, Tone())
        assertTrue(px.contentEquals(copy))
    }

    @Test
    fun exposureBrightens() {
        val px = intArrayOf(0xFF606060.toInt())
        ColorMath.apply(px, 1, 1, Tone(exposure = 0.5f))
        assertTrue(((px[0] shr 16) and 255) > 0x60)
    }

    @Test
    fun glMatrixCarriesOffsets() {
        val gl = ColorMath.toGl(ColorMath.contrast(1f, 51f))
        near(gl[12], 0.2f, 0.001f)
        near(gl[0], 1f); near(gl[15], 1f)
    }

    /** Draws a grid of lines, then bends it with [warp], like a building shot at an angle. */
    private fun warpedGrid(w: Int, h: Int, warp: Geometry): IntArray {
        val m = EditMath.perspective(warp, w.toFloat(), h.toFloat())
        val inv = Homography.invert(m)!!
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val q = Homography.map(inv, x.toFloat(), y.toFloat())
            // Soft-edged lines, like a real photo.
            var ink = 0f
            if (q != null) {
                val gx = q.first; val gy = q.second
                for (lx in listOf(60f, 140f, 220f, 300f, 380f)) if (gy > 30f && gy < h - 30f) ink = maxOf(ink, (3f - abs(gx - lx)).coerceIn(0f, 1f))
                for (ly in listOf(70f, 160f, 250f)) if (gx > 40f && gx < w - 40f) ink = maxOf(ink, (3f - abs(gy - ly)).coerceIn(0f, 1f))
            }
            val v = (232 - ink * 216).toInt()
            px[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return px
    }

    @Test
    fun automaticLevelsATurnedPhoto() {
        val w = 440; val h = 320
        val px = warpedGrid(w, h, Geometry(rotate = 5f))
        val segs = AutoStraighten.findSegments(px, w, h)
        assertTrue("found ${segs.size}", segs.size >= 4)
        val g = AutoStraighten.solve(segs, w.toFloat(), h.toFloat(), Geometry(), AutoMode.Level)
        assertNotNull(g)
        near(g!!.rotate, -5f, 0.8f)
    }

    @Test
    fun automaticStraightensLeaningWalls() {
        val w = 440; val h = 320
        val px = warpedGrid(w, h, Geometry(tiltY = 18f, rotate = 2f))
        val segs = AutoStraighten.findSegments(px, w, h)
        val g = AutoStraighten.solve(segs, w.toFloat(), h.toFloat(), Geometry(), AutoMode.Upright)!!
        // Undoing the lean means leaning the top back about as far, and turning back a little.
        assertTrue("tilt ${g.tiltY}", g.tiltY in -23f..-14f)
        assertTrue("rotate ${g.rotate}", g.rotate in -3.5f..-0.5f)
        val before = AutoStraighten.residual(segs, Geometry(), w.toFloat(), h.toFloat())
        val after = AutoStraighten.residual(segs, g, w.toFloat(), h.toFloat())
        assertTrue("before $before after $after", after < before)
    }
}
