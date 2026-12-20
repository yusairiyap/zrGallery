package com.zr.zr_gallery.ui.common

import android.content.ClipData
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.Point
import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.data.FolderTarget
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.theme.Ink

private fun countText(n: Int) = if (n == 1) "1 item" else "$n items"

/** Lets the user pick a phone folder (or make one) and moves or copies [items] there. Returns how many. */
suspend fun moveOrCopyFiles(o: Overlays, items: List<MediaItem>, move: Boolean, currentFolderId: String? = null): Int {
    if (items.isEmpty()) return 0
    val verb = if (move) "Move" else "Copy"
    val folders = app.files.folders(app.repo.library.value).filter { it.id != currentFolderId }
    val target = o.sheet<FolderTarget> { done ->
        SheetPanel {
            SheetTitle("$verb ${countText(items.size)} to")
            SheetRow(Icons.Rounded.CreateNewFolder, "New folder", "Made in Pictures") { done(FolderTarget("", "")) }
            for (f in folders) {
                SheetRow(
                    null, f.name, "${f.count} · ${f.relativePath.trimEnd('/')}",
                    leading = {
                        val c = f.cover
                        if (c != null) ThumbImage(c, 128, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                    },
                ) { done(f) }
            }
        }
    } ?: return 0
    val dest = if (target.relativePath.isEmpty()) {
        val name = o.askName("New folder", action = "Create")?.replace(Regex("[\\\\/:*?\"<>|]"), "")?.trim()
        if (name.isNullOrEmpty()) return 0
        FolderTarget(name, "Pictures/$name/")
    } else target
    val done = if (move) app.files.move(items, dest.relativePath) else app.files.copy(items, dest.relativePath)
    app.repo.refresh(300)
    o.toast(
        if (done == 0) "Nothing was ${if (move) "moved" else "copied"}"
        else "${if (move) "Moved" else "Copied"} $done to ${dest.name}",
    )
    return done
}

/** Asks once, then sends [items] to the phone's trash. Returns the ids that are gone. */
suspend fun deleteFiles(o: Overlays, items: List<MediaItem>): List<String> {
    if (items.isEmpty()) return emptyList()
    val ok = o.confirm(
        "Delete ${if (items.size == 1) "this item" else "${items.size} items"}?",
        "The files go to your phone's trash, where you can restore them for about 30 days. Android will ask you to allow it.",
    )
    if (!ok) return emptyList()
    val gone = app.files.delete(items)
    app.repo.refresh(300)
    o.toast(if (gone.isEmpty()) "Nothing was deleted" else "Deleted ${gone.size}")
    return gone
}

/**
 * Deletes a whole phone folder: every photo and video in it goes to the
 * phone's trash. Asks first, then Android asks too. True when anything went.
 */
suspend fun deleteFolder(o: Overlays, name: String, items: List<MediaItem>): Boolean {
    if (items.isEmpty()) {
        o.toast("$name has nothing to delete")
        return false
    }
    val ok = o.confirm(
        "Delete the folder \"$name\"?",
        "All ${items.size} photos and videos in it go to your phone's trash, where you can restore them for about 30 days. Android will ask you to allow it.",
        "Delete folder",
    )
    if (!ok) return false
    val gone = app.files.delete(items)
    app.repo.refresh(300)
    o.toast(if (gone.isEmpty()) "Nothing was deleted" else "Deleted ${gone.size} from $name")
    return gone.isNotEmpty()
}

/** Picks one of the user's own albums, or makes a new one. Returns its id. */
suspend fun pickCustomAlbum(o: Overlays, title: String, exclude: String? = null): String? {
    val s = app.settings
    val albums = s.customAlbums.filter { it.id != exclude }
    val picked = o.sheet<String> { done ->
        SheetPanel {
            SheetTitle(title)
            SheetRow(Icons.Rounded.PlaylistAdd, "New album") { done("") }
            for (a in albums) {
                val lib = rememberLibrary()
                val cover = a.assetIds.firstNotNullOfOrNull { lib.item(it) }
                SheetRow(
                    Icons.Rounded.PhotoAlbum, a.name, countText(a.assetIds.size),
                    leading = if (cover != null) ({ ThumbImage(cover, 128, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) }) else null,
                ) { done(a.id) }
            }
        }
    } ?: return null
    if (picked.isNotEmpty()) return picked
    val name = o.askName("New album", action = "Create") ?: return null
    return s.createAlbum(name).id
}

/** Adds (or moves) [items] to an album the user picks. */
suspend fun addToAlbum(o: Overlays, items: List<MediaItem>, fromAlbum: String? = null, move: Boolean = false): Boolean {
    val s = app.settings
    val target = pickCustomAlbum(o, if (move) "Move to album" else "Add to album", fromAlbum) ?: return false
    val ids = items.map { it.key }
    val added = s.addToAlbum(target, ids)
    if (move && fromAlbum != null) s.removeFromAlbum(fromAlbum, ids)
    val name = s.customAlbum(target)?.name ?: "album"
    o.toast(if (move) "Moved ${ids.size} to $name" else "$added added to $name")
    return true
}

/** Starts a system drag of [items] so they can be dropped into another app. */
fun dragOut(view: View, items: List<MediaItem>, accent: Int) {
    if (items.isEmpty()) return
    val resolver = view.context.contentResolver
    val clip = ClipData.newUri(resolver, "zrGallery", items.first().uri)
    items.drop(1).forEach { clip.addItem(ClipData.Item(it.uri)) }
    val density = view.resources.displayMetrics.density
    // Up to three real pictures, the first one on top, fanned out like a stack.
    val pics = items.take(3).map { dragPicture(view, it) }
    val shadow = object : View.DragShadowBuilder(view) {
        val card = (112 * density)
        val pad = (22 * density)
        val w = (card + pad * 2).toInt()
        val h = (card + pad * 2).toInt()
        override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
            outShadowSize.set(w, h)
            outShadowTouchPoint.set(w / 2, h / 2)
        }
        override fun onDrawShadow(canvas: Canvas) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val r = 16 * density
            val cx = w / 2f; val cy = h / 2f
            val angles = listOf(0f, -7f, 7f)
            for (k in pics.indices.reversed()) {
                canvas.save()
                canvas.rotate(angles[k], cx, cy)
                val rect = RectF(cx - card / 2, cy - card / 2, cx + card / 2, cy + card / 2)
                // Soft shadow, white rim, then the picture clipped to a rounded card.
                p.color = android.graphics.Color.argb(70, 0, 0, 0)
                canvas.drawRoundRect(RectF(rect).apply { offset(0f, 4 * density) }, r, r, p)
                p.color = android.graphics.Color.WHITE
                canvas.drawRoundRect(RectF(rect).apply { inset(-2 * density, -2 * density) }, r + 2 * density, r + 2 * density, p)
                val bmp = pics[k]
                val path = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(path)
                if (bmp != null) {
                    // Centre-crop into the square card.
                    val s = maxOf(card / bmp.width, card / bmp.height)
                    val dw = bmp.width * s; val dh = bmp.height * s
                    canvas.drawBitmap(bmp, null, RectF(cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2), p)
                } else {
                    p.color = accent
                    canvas.drawRect(rect, p)
                }
                canvas.restore()
                if (k == 0 && items[0].isVideo) {
                    p.color = android.graphics.Color.argb(150, 0, 0, 0)
                    canvas.drawCircle(cx, cy, 18 * density, p)
                    p.color = android.graphics.Color.WHITE
                    val t = Path().apply {
                        moveTo(cx - 6 * density, cy - 9 * density)
                        lineTo(cx + 10 * density, cy)
                        lineTo(cx - 6 * density, cy + 9 * density)
                        close()
                    }
                    canvas.drawPath(t, p)
                }
                canvas.restore()
            }
            if (items.size > 1) {
                // How many are being moved, on the top card's corner.
                val bx = cx + card / 2 - 4 * density; val by = cy - card / 2 + 4 * density
                p.color = android.graphics.Color.WHITE
                canvas.drawCircle(bx, by, 17 * density, p)
                p.color = accent
                canvas.drawCircle(bx, by, 15 * density, p)
                p.color = android.graphics.Color.WHITE
                p.textSize = 15 * density
                p.textAlign = Paint.Align.CENTER
                p.isFakeBoldText = true
                canvas.drawText("${items.size}", bx, by + 5 * density, p)
            }
        }
    }
    view.startDragAndDrop(clip, shadow, null, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ)
}

/** A small picture of [item] for the drag preview: from memory if it's there, else from the phone. */
private fun dragPicture(view: View, item: MediaItem): Bitmap? {
    val cache = coil.Coil.imageLoader(view.context).memoryCache
    for (px in listOf(384, 512, 256, 768, 192, 1024, 128)) {
        val b = cache?.get(coil.memory.MemoryCache.Key(thumbKey(item, px)))?.bitmap ?: continue
        // Hardware pictures can't be drawn on the drag canvas, so copy to a plain one.
        return try { b.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Throwable) { null }
    }
    return try {
        view.context.contentResolver.loadThumbnail(item.uri, android.util.Size(256, 256), null)
    } catch (_: Throwable) { null }
}
