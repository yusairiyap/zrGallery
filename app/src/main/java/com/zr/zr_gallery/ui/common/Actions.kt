package com.zr.zr_gallery.ui.common

import android.content.ClipData
import android.graphics.Canvas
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
    val shadow = object : View.DragShadowBuilder(view) {
        val size = (72 * density).toInt()
        override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
            outShadowSize.set(size, size)
            outShadowTouchPoint.set(size / 2, size / 2)
        }
        override fun onDrawShadow(canvas: Canvas) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, p)
            p.color = android.graphics.Color.WHITE
            p.textSize = 26 * density
            p.textAlign = Paint.Align.CENTER
            p.isFakeBoldText = true
            canvas.drawText("${items.size}", size / 2f, size / 2f + 9 * density, p)
        }
    }
    view.startDragAndDrop(clip, shadow, null, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ)
}
