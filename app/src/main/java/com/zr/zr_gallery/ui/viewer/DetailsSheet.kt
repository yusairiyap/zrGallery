package com.zr.zr_gallery.ui.viewer

import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.formatDuration
import com.zr.zr_gallery.data.formatSize
import com.zr.zr_gallery.ui.glass.IconTile
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date

/** Extra facts read from the file itself: camera settings or video stream info. */
private data class Extra(val camera: String? = null, val shot: String? = null, val stream: String? = null)

/** Size, resolution, dates and camera info for one photo or video. */
@Composable
fun DetailsSheet(item: MediaItem) {
    val context = LocalContext.current
    var extra by remember(item.key) { mutableStateOf(Extra()) }
    LaunchedEffect(item.key) {
        extra = withContext(Dispatchers.IO) { runCatching { readExtra(context, item) }.getOrDefault(Extra()) }
    }
    val w = item.shownWidth
    val h = item.shownHeight
    SheetPanel {
        SheetTitle(item.name, item.mime)
        DetailRow(Icons.Rounded.InsertDriveFile, "Size", formatSize(item.size))
        if (w > 0 && h > 0) {
            val mp = w.toLong() * h / 1_000_000.0
            DetailRow(Icons.Rounded.AspectRatio, "Resolution", "$w × $h" + if (mp >= 0.1) "  ·  %.1f MP".format(mp) else "")
        }
        if (item.isVideo && item.durationMs > 0) DetailRow(Icons.Rounded.Schedule, "Length", formatDuration(item.durationMs))
        if (extra.stream != null) DetailRow(Icons.Rounded.Speed, "Video", extra.stream!!)
        if (item.takenMs > 0) DetailRow(Icons.Rounded.CalendarToday, "Taken", dateText(context, item.takenMs))
        if (item.addedSec > 0) DetailRow(Icons.Rounded.CalendarToday, "Added", dateText(context, item.addedSec * 1000))
        if (item.modifiedSec > 0) DetailRow(Icons.Rounded.Edit, "Modified", dateText(context, item.modifiedSec * 1000))
        if (extra.camera != null) DetailRow(Icons.Rounded.CameraAlt, "Camera", extra.camera!!)
        if (extra.shot != null) DetailRow(Icons.Rounded.Tune, "Settings", extra.shot!!)
        val index = com.zr.zr_gallery.ui.common.rememberSmart()
        index.places[item.key]?.let { DetailRow(Icons.Rounded.Place, "Place", "${it.name}, ${it.country}") }
        index.insights[item.key]?.let { i ->
            val seen = i.labels.entries.sortedByDescending { it.value }.take(8).joinToString(", ") { it.key }
            if (seen.isNotEmpty()) DetailRow(Icons.Rounded.AutoAwesome, "In this ${if (item.isVideo) "video" else "photo"}", seen)
            if (i.faces > 0) DetailRow(Icons.Rounded.Face, "Faces", "${i.faces}")
        }
        val path = item.relativePath.trimEnd('/')
        DetailRow(Icons.Outlined.Folder, "Folder", if (path.isNotEmpty()) path else item.bucketName)
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, Ink.accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink.muted, fontSize = 12.5.sp)
            Text(value, color = Ink.onGlass, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun dateText(context: android.content.Context, ms: Long): String {
    val d = Date(ms)
    return DateFormat.getMediumDateFormat(context).format(d) + ", " + DateFormat.getTimeFormat(context).format(d)
}

@Suppress("DEPRECATION")
private fun readExtra(context: android.content.Context, item: MediaItem): Extra {
    if (item.isVideo) {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, item.uri)
            val bitrate = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
            val fps = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()
            val parts = buildList {
                if (fps != null && fps > 0f) add("%.0f fps".format(fps))
                if (bitrate != null && bitrate > 0) add("%.1f Mbps".format(bitrate / 1_000_000.0))
            }
            Extra(stream = parts.joinToString("  ·  ").ifEmpty { null })
        } finally {
            r.release()
        }
    }
    val exif = context.contentResolver.openInputStream(item.uri)?.use { ExifInterface(it) } ?: return Extra()
    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
    val camera = when {
        model.isEmpty() -> make
        make.isEmpty() || model.startsWith(make, ignoreCase = true) -> model
        else -> "$make $model"
    }.ifEmpty { null }
    val shot = buildList {
        exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0).takeIf { it > 0 }?.let { add("f/%.1f".format(it)) }
        exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 }?.let {
            add(if (it >= 1) "%.1f s".format(it) else "1/%.0f s".format(1 / it))
        }
        exif.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, 0).takeIf { it > 0 }?.let { add("ISO $it") }
        exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, 0.0).takeIf { it > 0 }?.let { add("%.1f mm".format(it)) }
    }.joinToString("  ·  ").ifEmpty { null }
    return Extra(camera = camera, shot = shot)
}
