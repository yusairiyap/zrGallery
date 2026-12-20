package com.zr.zr_gallery.ui.viewer

import android.app.WallpaperManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.glass.IconTile
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class UseChoice(val id: String, val icon: ImageVector, val label: String)

/** Whether "Use as" has anything to offer for [item]: wallpapers need a photo, the album background needs an album. */
fun canUseAs(item: MediaItem, source: AlbumSource?) = source != null || !item.isVideo

/**
 * Asks where to use [item]: as [source]'s background, or as the phone's
 * home or lock screen wallpaper, then does it.
 */
suspend fun useAs(context: Context, overlays: Overlays, settings: AppSettings, item: MediaItem, source: AlbumSource?) {
    val choices = buildList {
        if (source != null) add(UseChoice("album", Icons.Rounded.Wallpaper, "Album background"))
        if (!item.isVideo) {
            add(UseChoice("home", Icons.Rounded.Smartphone, "Home screen"))
            add(UseChoice("lock", Icons.Rounded.Lock, "Lock screen"))
            add(UseChoice("both", Icons.Rounded.PhoneAndroid, "Home and lock screen"))
        }
    }
    if (choices.isEmpty()) return
    val pick = overlays.sheet<String> { done -> UseAsSheet(choices, done) } ?: return
    if (pick == "album") {
        settings.setBackground(source!!.id, item.key)
        overlays.toast("Set as album background")
        return
    }
    val flags = when (pick) {
        "home" -> WallpaperManager.FLAG_SYSTEM
        "lock" -> WallpaperManager.FLAG_LOCK
        else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }
    overlays.toast("Setting wallpaper…")
    val ok = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(item.uri)!!.use {
                WallpaperManager.getInstance(context).setStream(it, null, true, flags)
            }
        }.isSuccess
    }
    overlays.toast(
        if (!ok) "Couldn't set the wallpaper"
        else when (pick) {
            "home" -> "Set as home screen wallpaper"
            "lock" -> "Set as lock screen wallpaper"
            else -> "Set as home and lock screen wallpaper"
        },
    )
}

@Composable
private fun UseAsSheet(choices: List<UseChoice>, done: (String?) -> Unit) {
    SheetPanel {
        SheetTitle("Use as")
        Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in choices.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in row) {
                        Column(
                            Modifier.weight(1f).height(104.dp).clip(RoundedCornerShape(20.dp))
                                .background(Ink.accent.copy(alpha = 0.08f))
                                .border(1.dp, Ink.muted.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                                .clickable { done(c.id) }
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            IconTile(c.icon, Ink.accent, 40)
                            Spacer(Modifier.height(8.dp))
                            Text(c.label, color = Ink.onGlass, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                textAlign = TextAlign.Center, maxLines = 2, lineHeight = 16.sp)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
