package com.zr.zr_gallery.ui.common

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.data.ActivityBridge
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.theme.Ink

/** Asks for one song from the phone: its MediaStore id and name, or null. */
suspend fun pickSong(overlays: Overlays, title: String): Pair<Long, String>? {
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    if (!ActivityBridge.requestPermission(perm)) {
        overlays.toast("Allow music access to pick a song")
        return null
    }
    val songs = app.repo.audio()
    return overlays.sheet { done ->
        SheetPanel {
            SheetTitle(title)
            if (songs.isEmpty()) Text("No music found on this phone", color = Ink.muted, modifier = Modifier.padding(24.dp))
            for (song in songs) SheetRow(Icons.Rounded.MusicNote, song.second) { done(song) }
        }
    }
}
