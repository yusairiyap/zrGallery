package com.zr.zr_gallery.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves pictures zrGallery makes (collages, video snaps) into its own
 * phone folders, and makes sure those folders show under My albums and in
 * Smart albums.
 */
class OwnFolders(
    private val context: Context,
    private val files: FileOps,
    private val settings: AppSettings,
) {
    suspend fun save(bytes: ByteArray, filename: String, collage: Boolean, png: Boolean = false): Uri? {
        val uri = files.saveImage(
            bytes, filename,
            if (png) "image/png" else "image/jpeg",
            if (collage) COLLAGE_PATH else SNAP_PATH,
        ) ?: return null
        val bucket = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.query(
                    uri, arrayOf(MediaStore.MediaColumns.BUCKET_ID), null, null, null,
                )?.use { if (it.moveToFirst()) it.getLong(0).toString() else null }
            } catch (_: Exception) {
                null
            }
        }
        if (bucket != null) settings.setOwnFolder(collage, bucket)
        return uri
    }

    companion object {
        const val COLLAGE_PATH = "Pictures/zrGallery/Collages"
        const val SNAP_PATH = "Pictures/zrGallery/Snaps"
    }
}
