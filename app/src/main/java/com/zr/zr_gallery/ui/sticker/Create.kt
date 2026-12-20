package com.zr.zr_gallery.ui.sticker

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
                } else {
                    Text("Stickers are made from photos, not videos.", color = Ink.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        when (choice) {
            "collage" -> { onStarted(); nav.push(Route.Collage(ids = items.map { it.key })) }
            "sticker" -> if (openStickerMaker(nav, items)) onStarted()
        }
    }
}
