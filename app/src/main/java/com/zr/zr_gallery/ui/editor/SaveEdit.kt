package com.zr.zr_gallery.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.ExifInterface
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** How to keep an edit. */
enum class SaveChoice { Copy, Replace }

/** The folder name a file is in, for messages. */
fun folderLabel(item: MediaItem): String =
    item.relativePath.trimEnd('/').substringAfterLast('/').ifEmpty { item.bucketName.ifEmpty { "the same folder" } }

/** Where a saved copy goes: next to the original, or Pictures/zrGallery when that is unknown. */
fun copyFolder(item: MediaItem): String = item.relativePath.ifEmpty { if (item.isVideo) "Movies/zrGallery/" else "Pictures/zrGallery/" }

/** "trip.jpg" -> "trip_edited.jpg" (Android adds a number if the name is taken). */
fun editedName(item: MediaItem, ext: String): String {
    val base = item.name.substringBeforeLast('.', item.name).ifEmpty { if (item.isVideo) "video" else "photo" }
    return "${base}_edited.$ext"
}

/**
 * Asks whether to save a copy (the safe default) or replace the original.
 * Replacing is only offered when [canReplace], and asks once more.
 */
suspend fun askSaveChoice(overlays: Overlays, item: MediaItem, canReplace: Boolean, replaceNote: String? = null): SaveChoice? {
    val folder = folderLabel(item)
    val pick = overlays.sheet<SaveChoice> { done ->
        SheetPanel {
            SheetTitle("Save your edit", "The original stays as it is unless you choose to replace it.")
            SheetRow(Icons.Rounded.AddPhotoAlternate, "Save as a copy", "A new file next to the original, in $folder") { done(SaveChoice.Copy) }
            if (canReplace) {
                SheetRow(Icons.Rounded.SwapHoriz, "Replace the original", "Changes ${item.name}. Android asks you to allow it.", danger = true) {
                    done(SaveChoice.Replace)
                }
            } else if (replaceNote != null) {
                SheetRow(Icons.Rounded.SwapHoriz, "Replace the original", replaceNote) {}
            }
            SheetRow(Icons.Rounded.Close, "Keep editing") { done(null) }
        }
    } ?: return null
    if (pick == SaveChoice.Replace) {
        val sure = overlays.confirm(
            "Replace the original?",
            "${item.name} will be changed for good. Saving a copy keeps it instead.",
            action = "Replace",
        )
        if (!sure) return null
    }
    return pick
}

/** File type for a saved photo: the original's when it can be written, else JPEG. */
data class PhotoFormat(val mime: String, val ext: String, val format: Bitmap.CompressFormat, val quality: Int)

@Suppress("DEPRECATION")
fun photoFormatFor(item: MediaItem): PhotoFormat = when (item.mime) {
    "image/png" -> PhotoFormat("image/png", "png", Bitmap.CompressFormat.PNG, 100)
    "image/webp" -> PhotoFormat(
        "image/webp", "webp",
        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 95,
    )
    else -> PhotoFormat("image/jpeg", "jpg", Bitmap.CompressFormat.JPEG, 95)
}

/** Replacing keeps the file type, so it is only offered for JPEG, PNG and WebP. */
fun canReplacePhoto(item: MediaItem): Boolean = photoFormatFor(item).mime == item.mime

// Tag names as Exif spells them, so every one works on every Android version.
private val exifTags = listOf(
    "DateTime", "DateTimeOriginal", "DateTimeDigitized", "OffsetTime", "OffsetTimeOriginal", "OffsetTimeDigitized",
    "SubSecTime", "SubSecTimeOriginal", "Make", "Model", "FNumber", "ExposureTime", "FocalLength",
    "FocalLengthIn35mmFilm", "Flash", "WhiteBalance", "LensMake", "LensModel", "ISOSpeedRatings",
    "GPSLatitude", "GPSLatitudeRef", "GPSLongitude", "GPSLongitudeRef", "GPSAltitude", "GPSAltitudeRef",
    "GPSTimeStamp", "GPSDateStamp",
)

/**
 * Writes [bmp] to a file in the app's cache in [fmt], carrying the
 * original's date, camera and place details over (JPEG only).
 */
suspend fun encodePhoto(ctx: Context, item: MediaItem, bmp: Bitmap, fmt: PhotoFormat): File = withContext(Dispatchers.IO) {
    val out = File(ctx.cacheDir, "edit_out.${fmt.ext}")
    FileOutputStream(out).use { bmp.compress(fmt.format, fmt.quality, it) }
    if (fmt.mime == "image/jpeg") {
        try {
            val src = ctx.contentResolver.openInputStream(item.uri)?.use { ExifInterface(it) }
            val dst = ExifInterface(out.path)
            if (src != null) {
                for (tag in exifTags) src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
            }
            dst.setAttribute("Orientation", "1")
            dst.setAttribute("Software", "zrGallery")
            dst.saveAttributes()
        } catch (_: Exception) {
            // The picture is fine without the details.
        }
    }
    out
}
