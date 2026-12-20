package com.zr.zr_gallery.ui.collage

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.TileCrop
import kotlin.math.max
import kotlin.math.min

/**
 * How one collage tile shows its photo or video, at its real proportions:
 * drag to move it around, pinch to zoom in, or out until the whole picture
 * shows. Saved with the collage as a [TileCrop].
 */
@Stable
class CropState(initial: TileCrop = TileCrop()) {
    var zoom by mutableFloatStateOf(initial.zoom); private set
    var x by mutableFloatStateOf(initial.x); private set
    var y by mutableFloatStateOf(initial.y); private set

    val crop: TileCrop get() = TileCrop(zoom, x, y)

    fun reset() { zoom = 1f; x = 0f; y = 0f }

    /** The zoom actually used in [tile]: never smaller than showing the whole picture. */
    fun zoomIn(tile: Size, cover: Size) = zoom.coerceIn(minZoom(tile, cover), MAX)

    /** Where the picture's centre is from the tile's centre, in pixels. */
    fun offset(tile: Size, cover: Size): Offset {
        val z = zoomIn(tile, cover)
        val dw = cover.width * z
        val dh = cover.height * z
        val mx = max(0f, (dw - tile.width) / 2f)
        val my = max(0f, (dh - tile.height) / 2f)
        return Offset((x * dw).coerceIn(-mx, mx), (y * dh).coerceIn(-my, my))
    }

    /** A pinch by [zoomBy] around [centroid] (from the tile's centre) and a drag by [pan]. */
    fun transform(tile: Size, cover: Size, centroid: Offset, zoomBy: Float, pan: Offset) {
        if (tile.width <= 0f || tile.height <= 0f || cover.width <= 0f) return
        val minZ = minZoom(tile, cover)
        val old = zoom.coerceIn(minZ, MAX)
        val new = (old * zoomBy).coerceIn(minZ, MAX)
        val f = new / old
        val t = offset(tile, cover)
        val moved = centroid + (t - centroid) * f + pan
        val dw = cover.width * new
        val dh = cover.height * new
        val mx = max(0f, (dw - tile.width) / 2f)
        val my = max(0f, (dh - tile.height) / 2f)
        zoom = new
        x = moved.x.coerceIn(-mx, mx) / dw
        y = moved.y.coerceIn(-my, my) / dh
    }

    companion object {
        const val MAX = 6f

        /** The picture's size when it just covers [tile], like a centre crop. */
        fun cover(tile: Size, ratio: Float): Size {
            if (tile.width <= 0f || tile.height <= 0f) return tile
            val r = if (ratio > 0f) ratio else 1f
            return if (r > tile.width / tile.height) Size(tile.height * r, tile.height) else Size(tile.width, tile.width / r)
        }

        /** The zoom that shows the whole picture inside [tile]. */
        fun minZoom(tile: Size, cover: Size): Float =
            if (cover.width <= 0f || cover.height <= 0f) 1f else min(1f, min(tile.width / cover.width, tile.height / cover.height))

        /** Width / height of [item] as shown, 1 when unknown. */
        fun ratioOf(item: MediaItem?): Float =
            if (item != null && item.shownWidth > 0 && item.shownHeight > 0) item.shownWidth.toFloat() / item.shownHeight else 1f
    }
}
