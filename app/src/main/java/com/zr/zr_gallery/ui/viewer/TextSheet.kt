package com.zr.zr_gallery.ui.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.PhotoEyes
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.smart.Pill
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the words in a photo, on the phone, to select, copy or share. */
@Composable
fun TextSheet(item: MediaItem, done: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember(item.key) { mutableStateOf<String?>(null) }
    var failed by remember(item.key) { mutableStateOf(false) }
    LaunchedEffect(item.key) {
        val eyes = PhotoEyes(ctx)
        try {
            text = withContext(Dispatchers.Default) { eyes.words(item) }
            failed = text == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            eyes.close()
        }
    }
    SheetPanel {
        SheetTitle("Text in this photo")
        val t = text
        when {
            failed -> Text(
                "The text reader isn't ready. Google Play services is getting it, so try again in a minute with internet on.",
                color = Ink.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            t == null -> Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Text("Reading…", color = Ink.onGlass)
            }
            t.isBlank() -> Text("No words found.", color = Ink.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            else -> {
                SelectionContainer(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { Text(t, color = Ink.onGlass, fontSize = 15.sp) }
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(Icons.Rounded.ContentCopy, "Copy all", Modifier.weight(1f)) {
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Text from photo", t))
                        done()
                    }
                    Pill(Icons.Rounded.Share, "Share", Modifier.weight(1f)) {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))
                        done()
                    }
                }
            }
        }
    }
}
