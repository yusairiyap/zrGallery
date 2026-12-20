package com.zr.zr_gallery.ui.editor

import androidx.compose.ui.geometry.Offset
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.Geometry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** How the canvas is laid into the preview box. */
internal class ViewMap(val cw: Float, val ch: Float, val region: Crop, boxW: Float, boxH: Float, pad: Float) {
    val s: Float
    val ox: Float
    val oy: Float
    init {
        val rw = max(1f, region.w * cw); val rh = max(1f, region.h * ch)
        s = max(0.0001f, min((boxW - 2 * pad) / rw, (boxH - 2 * pad) / rh))
        ox = (boxW - rw * s) / 2f
        oy = (boxH - rh * s) / 2f
    }
    fun toCanvas(p: Offset) = Offset((p.x - ox) / s + region.l * cw, (p.y - oy) / s + region.t * ch)
    fun toView(x: Float, y: Float) = Offset((x - region.l * cw) * s + ox, (y - region.t * ch) * s + oy)
}

/** Which part of the crop frame a touch grabs: 0-3 corners (TL, TR, BR, BL), 4-7 edges (L, T, R, B), 8 inside, -1 none. */
internal fun pickCropHandle(c: Crop, m: ViewMap, p: Offset, reach: Float): Int {
    val tl = m.toView(c.l * m.cw, c.t * m.ch)
    val br = m.toView(c.r * m.cw, c.b * m.ch)
    val corners = listOf(tl, Offset(br.x, tl.y), br, Offset(tl.x, br.y))
    corners.forEachIndexed { i, v -> if ((v - p).getDistance() <= reach * 1.3f) return i }
    val inY = p.y in tl.y..br.y; val inX = p.x in tl.x..br.x
    if (inY && abs(p.x - tl.x) <= reach) return 4
    if (inX && abs(p.y - tl.y) <= reach) return 5
    if (inY && abs(p.x - br.x) <= reach) return 6
    if (inX && abs(p.y - br.y) <= reach) return 7
    if (inX && inY) return 8
    return -1
}

/** The crop after dragging [handle] by (dx, dy) canvas parts, keeping the aspect if one is set. */
internal fun dragCrop(g: Geometry, handle: Int, dx: Float, dy: Float, cw: Float, ch: Float): Crop {
    val c = g.crop
    val minS = 0.06f
    if (handle == 8) {
        val nx = (c.l + dx).coerceIn(0f, 1f - c.w); val ny = (c.t + dy).coerceIn(0f, 1f - c.h)
        return Crop(nx, ny, nx + c.w, ny + c.h)
    }
    var l = c.l; var t = c.t; var r = c.r; var b = c.b
    when (handle) {
        0 -> { l += dx; t += dy }
        1 -> { r += dx; t += dy }
        2 -> { r += dx; b += dy }
        3 -> { l += dx; b += dy }
        4 -> l += dx
        5 -> t += dy
        6 -> r += dx
        7 -> b += dy
    }
    l = l.coerceIn(0f, c.r - minS); r = r.coerceIn(c.l + minS, 1f)
    t = t.coerceIn(0f, c.b - minS); b = b.coerceIn(c.t + minS, 1f)
    val aspect = if (g.aspect < 0f) cw / ch else g.aspect
    if (aspect <= 0f) return Crop(l, t, r, b)
    // Keep the shape: width leads for corners and side edges, height for top and bottom edges.
    val k = cw / (aspect * ch) // height part per width part
    return when (handle) {
        5, 7 -> {
            var h = b - t
            var w = h / k
            if (w > 1f) { w = 1f; h = w * k }
            val cx = c.cx.coerceIn(w / 2, 1f - w / 2)
            if (handle == 5) Crop(cx - w / 2, b - h, cx + w / 2, b) else Crop(cx - w / 2, t, cx + w / 2, t + h)
        }
        4, 6 -> {
            var w = r - l
            var h = w * k
            if (h > 1f) { h = 1f; w = h / k }
            val cy = c.cy.coerceIn(h / 2, 1f - h / 2)
            if (handle == 4) Crop(r - w, cy - h / 2, r, cy + h / 2) else Crop(l, cy - h / 2, l + w, cy + h / 2)
        }
        else -> {
            var w = r - l
            var h = w * k
            // Keep inside the canvas from the fixed corner.
            val anchorX = if (handle == 0 || handle == 3) c.r else c.l
            val anchorY = if (handle == 0 || handle == 1) c.b else c.t
            val maxW = if (handle == 0 || handle == 3) anchorX else 1f - anchorX
            val maxH = if (handle == 0 || handle == 1) anchorY else 1f - anchorY
            if (w > maxW) { w = maxW; h = w * k }
            if (h > maxH) { h = maxH; w = h / k }
            val nl = if (handle == 0 || handle == 3) anchorX - w else anchorX
            val nt = if (handle == 0 || handle == 1) anchorY - h else anchorY
            Crop(nl, nt, nl + w, nt + h)
        }
    }.clamped()
}

