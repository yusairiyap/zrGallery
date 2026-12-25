package com.zr.zr_gallery.ui.smart

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.ScanProgress
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.IconTile
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetAction
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A rounded glass button with an icon and a word. */
@Composable
fun Pill(icon: ImageVector?, label: String, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Glass(modifier.clip(shape).clickable(onClick = onClick), shape = shape, live = false, contentAlignment = Alignment.Center) {
        Row(
            Modifier.background(if (active) Ink.accent.copy(alpha = 0.22f) else androidx.compose.ui.graphics.Color.Transparent, shape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = Ink.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(label, color = if (active) Ink.accent else Ink.onGlass, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Explains the smart index and turns it on. Shown until the user decides. */
@Composable
fun SmartOptIn(modifier: Modifier = Modifier) {
    val s = app.settings
    Glass(modifier.fillMaxWidth(), RoundedCornerShape(26.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.AutoAwesome, Ink.accent)
                Spacer(Modifier.width(12.dp))
                Text("Let your phone sort your photos", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Finds cars, food, pets, documents, receipts and more, so you can search for them. " +
                    "It all happens on this phone, nothing is uploaded. You can turn it off again in Settings.",
                color = Ink.muted, fontSize = 14.sp,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = { s.setSmartOn(true) }) { Text("Turn on") }
        }
    }
}

@Composable
fun rememberProgress(): ScanProgress {
    val p by app.insights.progress.collectAsState()
    return p
}

/** "Looking through your photos" with a bar, Pause and Stop. Draws nothing when there is nothing to do. */
@Composable
fun ScanLine(modifier: Modifier = Modifier) {
    val p = rememberProgress()
    val s = app.settings
    val overlays = com.zr.zr_gallery.ui.glass.LocalOverlays.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val paused = s.smartHold == "paused" && p.done < p.total && (s.smartOn || s.smartPlace)
    val long = p.running && p.total - p.done > com.zr.zr_gallery.data.Insights.LONG
    // The first long look is the moment a notification starts to make sense.
    androidx.compose.runtime.LaunchedEffect(long) {
        if (long && android.os.Build.VERSION.SDK_INT >= 33 && !s.askedNotify) {
            s.noteAskedNotify()
            com.zr.zr_gallery.data.ActivityBridge.requestPermission(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    if (!paused && (s.smartHold.isNotEmpty() || !p.running && p.waiting == null)) return
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (paused) "Paused" else p.waiting ?: "Looking through your photos", color = Ink.onGlass, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(p.text(), color = Ink.muted, fontSize = 13.sp)
            }
            Spacer(Modifier.width(10.dp))
            GlassIconButton(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Resume" else "Pause", { s.changeSmartHold(if (paused) "" else "paused") }, size = 40.dp)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Rounded.Close, "Stop", {
                scope.launch {
                    if (overlays.confirm("Stop looking through photos?", "What was found so far stays. Carry on any time in Settings, Smart features.", "Stop")) s.changeSmartHold("stopped")
                }
            }, size = 40.dp)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
    }
}

/** What a long press on a smart album offers. */
fun smartAlbumActions(source: AlbumSource, scope: CoroutineScope, overlays: Overlays) {
    val s = app.settings
    val lib = app.repo.library.value
    val list = buildList {
        add(SheetAction(Icons.Rounded.PhotoAlbum, "Keep as my album", "Copies what is in it now to a new album of yours") {
            scope.launch {
                val name = overlays.askName("New album", source.name.substringBefore(" · "), "Create") ?: return@launch
                val items = source.items(lib, s)
                s.createAlbum(name, items.map { it.key })
                overlays.toast("Album made with ${items.size} items")
            }
        })
        if (source.id.startsWith("search:")) {
            val id = source.id.removePrefix("search:")
            add(SheetAction(Icons.Rounded.Edit, "Rename") {
                scope.launch { overlays.askName("Rename", source.name)?.let { s.renameSearch(id, it) } }
            })
            add(SheetAction(Icons.Rounded.Delete, "Delete this saved search", "Your photos stay where they are", danger = true) { s.deleteSearch(id) })
        }
        if (source.isGuess) add(SheetAction(Icons.Rounded.VisibilityOff, "Don't show this album", "Bring it back in Settings, Smart features") {
            s.setAutoHidden(source.id, true)
        })
    }
    overlays.actions(source.name, list)
}

/** A small label, with a cross when it can be removed. */
@Composable
fun Tag(label: String, onRemove: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Ink.accent.copy(alpha = 0.16f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Ink.onGlass, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (onRemove != null) {
                Spacer(Modifier.width(5.dp))
                Icon(Icons.Rounded.Close, "Remove", tint = Ink.muted, modifier = Modifier.size(15.dp).clickable(onClick = onRemove))
            }
        }
    }
}
