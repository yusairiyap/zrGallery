package com.zr.zr_gallery.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.Immutable

/**
 * One photo or video from Android's MediaStore (the phone's media index).
 *
 * [key] is the MediaStore row id as text. The Flutter build used the same
 * ids, so favourites, albums and collages saved there still point at the
 * right files.
 */
@Immutable
data class MediaItem(
    val id: Long,
    val isVideo: Boolean,
    val mime: String,
    val name: String,
    val width: Int,
    val height: Int,
    val orientation: Int,
    val size: Long,
    val durationMs: Long,
    /** When the photo was taken, in ms. 0 when unknown. */
    val takenMs: Long,
    val addedSec: Long,
    val modifiedSec: Long,
    val bucketId: String,
    val bucketName: String,
    val relativePath: String,
) {
    val key: String = id.toString()

    val uri: Uri
        get() = ContentUris.withAppendedId(
            if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            id,
        )

    /** The date shown and sorted by: taken date, else when it was added. */
    val dateMs: Long get() = if (takenMs > 0) takenMs else addedSec * 1000

    val isGif: Boolean get() = mime == "image/gif"

    /** Width and height as shown, after the photo's rotation tag. */
    val shownWidth: Int get() = if (orientation % 180 == 90) height else width
    val shownHeight: Int get() = if (orientation % 180 == 90) width else height

    /** Width / height as shown, or 1 when unknown. */
    val ratio: Float
        get() = if (shownWidth > 0 && shownHeight > 0) {
            (shownWidth.toFloat() / shownHeight).coerceIn(0.3f, 3.5f)
        } else 1f
}

/** A phone folder (MediaStore bucket). [id] matches the Flutter build's ids. */
@Immutable
data class Folder(
    val id: String,
    val name: String,
    /** Newest first. */
    val items: List<MediaItem>,
    val relativePath: String,
) {
    val count: Int get() = items.size
    val newest: MediaItem? get() = items.firstOrNull()
}

/** Everything zrGallery knows about the phone's photos and videos. */
@Immutable
data class Library(
    /** Every photo and video, newest first. */
    val all: List<MediaItem> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val loaded: Boolean = false,
) {
    val byId: Map<String, MediaItem> by lazy { all.associateBy { it.key } }
    val foldersById: Map<String, Folder> by lazy { folders.associateBy { it.id } }

    fun item(id: String): MediaItem? = byId[id]
}

/** Orders [items] the way Settings says: newest, oldest, edited or name. */
fun sortItems(items: List<MediaItem>, sort: String): List<MediaItem> = when (sort) {
    "oldest" -> items.sortedWith(compareBy<MediaItem> { it.dateMs }.thenBy { it.id })
    "edited" -> items.sortedWith(compareByDescending<MediaItem> { it.modifiedSec }.thenByDescending { it.id })
    "name" -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    else -> items.sortedWith(compareByDescending<MediaItem> { it.dateMs }.thenByDescending { it.id })
}

fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toDouble())
    else -> "$bytes B"
}
