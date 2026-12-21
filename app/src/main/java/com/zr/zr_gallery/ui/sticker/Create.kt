package com.zr.zr_gallery.ui.sticker

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One video or GIF, or at least two photos. */
fun canAnimate(items: List<MediaItem>) = items.size == 1 && (items[0].isVideo || items[0].isGif) || items.count { !it.isVideo } >= 2 && items.none { it.isVideo }

/** Picks a video, a GIF or some photos, then opens the animated sticker and GIF maker. */
fun pickToAnimate(nav: Nav, scope: CoroutineScope) {
    nav.push(Route.Picker("Pick a video, a GIF or some photos", listOf(AlbumSource.videos(), AlbumSource.gifs(), AlbumSource.photos()), multiple = true) { picked ->
        // A video wins from photos picked along with it.
        val items = picked.firstOrNull { it.isVideo }?.let { listOf(it) } ?: picked
        scope.launch { if (canAnimate(items)) nav.push(Route.Animate(items)) }
    })
}

/**
 * "Create…": make a collage or a sticker from [items]. Several photos make
 * one sticker with every subject cut out. [onStarted] runs once something
 * opens, for example to clear a selection.
 */
fun createFrom(items: List<MediaItem>, scope: CoroutineScope, overlays: Overlays, nav: Nav, onStarted: () -> Unit = {}) {
    if (items.isEmpty()) return
    scope.launch {
        val photos = items.count { !it.isVideo }
        val choice = overlays.sheet<String> { done ->
            SheetPanel {
                SheetTitle("Create", if (items.size == 1) "From this ${if (items[0].isVideo) "video" else "photo"}" else "From ${items.size} items")
                SheetRow(Icons.Rounded.DashboardCustomize, "Collage", "A live layout you can resize, swap and zoom") { done("collage") }
                if (photos > 0) {
                    SheetRow(
                        Icons.Rounded.ContentCut, "Sticker",
                        when {
                            photos == 1 -> "Cuts out the subject as a transparent PNG"
                            photos <= MAX_STICKER_PHOTOS -> "Cuts out the subject of each photo into one sticker"
                            else -> "Uses the first $MAX_STICKER_PHOTOS photos, each subject cut out into one sticker"
                        },
                    ) { done("sticker") }
                }
                if (canAnimate(items)) SheetRow(
                    Icons.Rounded.GifBox, "Animated sticker or GIF",
                    if (items.size == 1) "Pick a part, cut out the subject, add a caption" else "Your photos one after the other",
                ) { done("animate") }
                Spacer(Modifier.height(6.dp))
            }
        }
        when (choice) {
            "collage" -> { onStarted(); nav.push(Route.Collage(ids = items.map { it.key })) }
            "animate" -> { onStarted(); nav.push(Route.Animate(items)) }
            "sticker" -> if (openStickerMaker(nav, items)) onStarted()
        }
    }
}
