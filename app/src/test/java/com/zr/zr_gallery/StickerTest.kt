package com.zr.zr_gallery

import com.zr.zr_gallery.model.Axis
import com.zr.zr_gallery.model.CollageNode
import com.zr.zr_gallery.model.CollagePreset
import com.zr.zr_gallery.model.CollageStyle
import com.zr.zr_gallery.model.Cutout
import com.zr.zr_gallery.model.CutoutParams
import com.zr.zr_gallery.model.TileCrop
import com.zr.zr_gallery.model.swapSides
import com.zr.zr_gallery.model.turnSplit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTest {
    private fun square(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int, a: FloatArray = FloatArray(w * h)): FloatArray {
        for (y in y0..y1) for (x in x0..x1) a[y * w + x] = 1f
        return a
    }

    @Test
    fun keepLargestDropsTheSmallBit() {
        val w = 40; val h = 20
        val a = square(w, h, 2, 2, 15, 15)
        square(w, h, 30, 5, 32, 7, a)
        Cutout.keepLargest(a, w, h)
        assertEquals(1f, a[5 * w + 5], 0f)
        assertEquals(0f, a[6 * w + 31], 0f)
    }

    @Test
    fun keepLargestInKeepsOneSubjectPerPhoto() {
        val w = 40; val h = 20
        // Two photos side by side, each with a big subject and a small bit.
        val a = square(w, h, 2, 2, 10, 15)
        square(w, h, 15, 2, 16, 3, a)
        square(w, h, 22, 4, 35, 16, a)
        square(w, h, 37, 1, 38, 2, a)
        Cutout.keepLargestIn(a, w, h, listOf(intArrayOf(0, 19), intArrayOf(20, 39)))
        assertEquals(1f, a[5 * w + 5], 0f)
        assertEquals(1f, a[10 * w + 30], 0f)
        assertEquals(0f, a[2 * w + 15], 0f)
        assertEquals(0f, a[1 * w + 37], 0f)
    }

    @Test
    fun keepAtKeepsOnlyTheTappedShape() {
        val w = 40; val h = 20
        val a = square(w, h, 2, 2, 10, 15)
        square(w, h, 25, 2, 35, 15, a)
        Cutout.keepAt(a, w, h, listOf(intArrayOf(30, 8)), 3)
        assertEquals(0f, a[5 * w + 5], 0f)
        assertEquals(1f, a[8 * w + 30], 0f)
        // A tap just beside a shape snaps onto it.
        val b = square(w, h, 2, 2, 10, 15)
        Cutout.keepAt(b, w, h, listOf(intArrayOf(12, 8)), 3)
        assertEquals(1f, b[5 * w + 5], 0f)
    }

    @Test
    fun pickFindsAShapeTheModelMissedByColour() {
        val w = 40; val h = 30
        val conf = FloatArray(w * h)
        // The model saw only the left square.
        for (y in 5..15) for (x in 3..12) conf[y * w + x] = 0.9f
        // A grey animal on teal water, on the right.
        val px = IntArray(w * h) { 0xFF2E8B88.toInt() }
        for (y in 10..22) for (x in 24..34) px[y * w + x] = 0xFF808080.toInt()
        val a = Cutout.pick(conf, px, w, h, listOf(intArrayOf(29, 16)), 4)!!
        assertEquals(1f, a[16 * w + 29], 0f)
        assertEquals(0f, a[8 * w + 6], 0f)
        assertEquals(0f, a[2 * w + 20], 0f)
        // A tap on the model's shape keeps that shape.
        val b = Cutout.pick(conf, px, w, h, listOf(intArrayOf(6, 8)), 4)!!
        assertEquals(1f, b[8 * w + 6], 0f)
        assertEquals(0f, b[16 * w + 29], 0f)
        // A tap on open water finds nothing.
        assertEquals(null, Cutout.pick(conf, px, w, h, listOf(intArrayOf(20, 2)), 4))
    }

    @Test
    fun blurKeepsAPlainMaskPlain() {
        val a = FloatArray(30 * 30) { 1f }
        val b = Cutout.blur(a, 30, 30, 3)
        b.forEach { assertEquals(1f, it, 1e-4f) }
    }

    @Test
    fun growAndShrinkMoveTheEdge() {
        val w = 30; val h = 30
        val a = square(w, h, 10, 10, 19, 19)
        val grown = Cutout.spread(a, w, h, 2, grow = true)
        val shrunk = Cutout.spread(a, w, h, 2, grow = false)
        assertEquals(1f, grown[8 * w + 8], 0f)
        assertEquals(0f, shrunk[10 * w + 10], 0f)
        assertEquals(1f, shrunk[15 * w + 15], 0f)
    }

    @Test
    fun brushErasesAndBringsBack() {
        val w = 20; val h = 20
        val paint = ByteArray(w * h)
        Cutout.dab(paint, w, h, 10f, 10f, 4f, -127)
        val a = FloatArray(w * h) { 1f }
        Cutout.applyPaint(a, paint)
        assertEquals(0f, a[10 * w + 10], 0.01f)
        assertEquals(1f, a[0], 0f)
        Cutout.dab(paint, w, h, 10f, 10f, 4f, 127)
        val b = FloatArray(w * h)
        Cutout.applyPaint(b, paint)
        assertEquals(1f, b[10 * w + 10], 0.01f)
    }

    @Test
    fun distanceIsZeroInsideAndGrowsOutside() {
        val w = 20; val h = 20
        val a = square(w, h, 5, 5, 9, 9)
        val d = Cutout.distance(a, w, h)
        assertEquals(0f, d[7 * w + 7], 0f)
        assertEquals(3f, d[7 * w + 12], 0.01f)
    }

    @Test
    fun composeAddsAnOutlineAroundTheSubject() {
        val w = 10; val h = 10
        val src = IntArray(w * h) { 0xFFFF0000.toInt() }
        val alpha = square(w, h, 3, 3, 6, 6)
        val pw = w + 2 * Cutout.PAD
        val ph = h + 2 * Cutout.PAD
        val out = IntArray(pw * ph)
        Cutout.compose(src, w, h, alpha, CutoutParams(outline = 2, outlineColor = 0xFFFFFFFF.toInt()), out)
        val centre = out[(Cutout.PAD + 4) * pw + Cutout.PAD + 4]
        val ring = out[(Cutout.PAD + 4) * pw + Cutout.PAD + 7]
        val far = out[0]
        assertEquals(0xFFFF0000.toInt(), centre)
        assertEquals(0xFFFFFFFF.toInt(), ring)
        assertEquals(0, far)
        val b = Cutout.bounds(out, pw, ph, 0)
        assertNotNull(b)
        assertTrue(b!![0] >= Cutout.PAD + 1)
    }

    @Test
    fun colorKeyRemovesAPlainBackground() {
        val w = 20; val h = 20
        val src = IntArray(w * h) { 0xFF00FF00.toInt() }
        for (y in 6..13) for (x in 6..13) src[y * w + x] = 0xFF2020A0.toInt()
        val c = Cutout.colorKey(src, w, h, 0.3f)
        assertEquals(0f, c[0], 0f)
        assertEquals(1f, c[10 * w + 10], 0f)
    }

    @Test
    fun swapSidesKeepsTheLine() {
        val tree = CollageNode.Split(Axis.Horizontal, CollageNode.Leaf("a"), CollageNode.Leaf("b"), 0.3f)
        val swapped = tree.swapSides(emptyList()) as CollageNode.Split
        assertEquals(listOf("b", "a"), swapped.ids)
        assertEquals(0.3f, swapped.ratio, 0f)
        assertEquals(Axis.Vertical, (tree.turnSplit(emptyList()) as CollageNode.Split).axis)
    }

    @Test
    fun cropsSurviveSaving() {
        val p = CollagePreset.create("x", CollageNode.Leaf("1"), CollageStyle()).copy(crops = mapOf("1#0" to TileCrop(0.8f, 0.1f, -0.2f)))
        val back = CollagePreset.fromJson(p.toJson())
        assertEquals(TileCrop(0.8f, 0.1f, -0.2f), back.crops["1#0"])
    }
}
