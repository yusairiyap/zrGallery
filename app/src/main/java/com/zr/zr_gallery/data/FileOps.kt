package com.zr.zr_gallery.data

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A phone folder that files can be moved or copied into. */
data class FolderTarget(
    val name: String,
    /** Like "Pictures/Trips/". */
    val relativePath: String,
    /** Null for a folder that doesn't exist yet. */
    val id: String? = null,
    val count: Int = 0,
    val cover: MediaItem? = null,
)

/**
 * Real file changes: move, copy, delete and save. Android asks the user to
 * allow changes to files other apps made, with one dialog per batch.
 */
class FileOps(private val context: Context, private val repo: MediaRepository) {
    private val resolver get() = context.contentResolver

    /** Every phone folder with its path, biggest first. */
    fun folders(lib: Library): List<FolderTarget> = lib.folders
        .filter { it.relativePath.isNotEmpty() && it.count > 0 }
        .map { FolderTarget(it.name, it.relativePath, it.id, it.count, it.newest) }
        .sortedByDescending { it.count }

    /** Moves [items] into [relativePath]. Returns how many moved. */
    suspend fun move(items: List<MediaItem>, relativePath: String): Int {
        if (items.isEmpty()) return 0
        val path = clean(relativePath)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val req = MediaStore.createWriteRequest(resolver, items.map { it.uri })
            if (!ActivityBridge.ask(req.intentSender)) return 0
        }
        var done = 0
        withContext(Dispatchers.IO) {
            for (item in items) {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, path) }
                done += try {
                    resolver.update(item.uri, values, null, null).coerceAtMost(1)
                } catch (e: RecoverableSecurityException) {
                    // Android 10 asks for each file separately.
                    val ok = withContext(Dispatchers.Main) { ActivityBridge.ask(e.userAction.actionIntent.intentSender) }
                    if (ok) resolver.update(item.uri, values, null, null).coerceAtMost(1) else 0
                } catch (_: Exception) {
                    0
                }
            }
        }
        repo.refresh(300)
        return done
    }

    /** Copies [items] into [relativePath]. Returns how many were copied. */
    suspend fun copy(items: List<MediaItem>, relativePath: String): Int {
        val path = clean(relativePath)
        var done = 0
        withContext(Dispatchers.IO) {
            for (item in items) {
                try {
                    val out = insert(item.name, item.mime, path, item.isVideo) { stream ->
                        resolver.openInputStream(item.uri)?.use { it.copyTo(stream) }
                            ?: error("Can't read ${item.name}")
                    }
                    if (out != null) done++
                } catch (_: Exception) {
                    // Skip a file that can't be copied and carry on.
                }
            }
        }
        repo.refresh(300)
        return done
    }

    /**
     * Sends [items] to the phone's trash, where they can be restored for
     * about 30 days (Android 11+), or deletes them on Android 10.
     * Returns the ids that are gone.
     */
    suspend fun delete(items: List<MediaItem>): List<String> {
        if (items.isEmpty()) return emptyList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val req = MediaStore.createTrashRequest(resolver, items.map { it.uri }, true)
            if (!ActivityBridge.ask(req.intentSender)) return emptyList()
            repo.refresh(300)
            return items.map { it.key }
        }
        val gone = mutableListOf<String>()
        withContext(Dispatchers.IO) {
            for (item in items) {
                try {
                    if (resolver.delete(item.uri, null, null) > 0) gone += item.key
                } catch (e: RecoverableSecurityException) {
                    val ok = withContext(Dispatchers.Main) { ActivityBridge.ask(e.userAction.actionIntent.intentSender) }
                    if (ok && resolver.delete(item.uri, null, null) > 0) gone += item.key
                } catch (_: Exception) {
                }
            }
        }
        repo.refresh(300)
        return gone
    }

    /** Saves a JPEG or PNG made in the app. Returns its new MediaStore uri. */
    suspend fun saveImage(bytes: ByteArray, name: String, mime: String, relativePath: String): Uri? =
        withContext(Dispatchers.IO) {
            insert(name, mime, clean(relativePath), video = false) { it.write(bytes) }
        }.also { repo.refresh(300) }

    /**
     * Saves an edited photo or video from [file] as a new file in
     * [relativePath], dated like the original ([takenMs]) so it sits next to it.
     */
    suspend fun saveEditedCopy(file: java.io.File, name: String, mime: String, relativePath: String, takenMs: Long, video: Boolean): Uri? =
        withContext(Dispatchers.IO) {
            insert(name, mime, clean(relativePath), video, extra = {
                if (takenMs > 0) put(MediaStore.MediaColumns.DATE_TAKEN, takenMs)
            }) { out -> file.inputStream().use { it.copyTo(out) } }
        }.also { repo.refresh(300) }

    /**
     * Writes [file] over [item]'s own file. Android asks the user to allow
     * it first. True when the original was replaced.
     */
    suspend fun replaceWith(item: MediaItem, file: java.io.File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val req = MediaStore.createWriteRequest(resolver, listOf(item.uri))
            if (!ActivityBridge.ask(req.intentSender)) return false
        }
        val ok = withContext(Dispatchers.IO) {
            fun write(): Boolean {
                val out = resolver.openOutputStream(item.uri, "wt") ?: return false
                out.use { o -> file.inputStream().use { it.copyTo(o) } }
                return true
            }
            try {
                write()
            } catch (e: RecoverableSecurityException) {
                val allowed = withContext(Dispatchers.Main) { ActivityBridge.ask(e.userAction.actionIntent.intentSender) }
                allowed && try { write() } catch (_: Exception) { false }
            } catch (_: Exception) {
                false
            }
        }
        if (ok && !item.isVideo) {
            // The new picture is saved upright, so the old turn tag no longer applies.
            try {
                resolver.update(item.uri, ContentValues().apply { put(MediaStore.Images.Media.ORIENTATION, 0) }, null, null)
            } catch (_: Exception) {
            }
        }
        repo.refresh(300)
        return ok
    }

    private fun insert(
        name: String,
        mime: String,
        path: String,
        video: Boolean,
        extra: ContentValues.() -> Unit = {},
        write: (java.io.OutputStream) -> Unit,
    ): Uri? {
        val collection = if (video) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, path)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            extra()
        }
        val uri = resolver.insert(collection, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use(write) ?: error("No output")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    companion object {
        /** Ends with "/" and has no characters Android refuses in names. */
        fun clean(path: String): String {
            val parts = path.split('/').map { it.replace(Regex("""[\\:*?"<>|]"""), "").trim() }
                .filter { it.isNotEmpty() }
            return parts.joinToString("/") + "/"
        }
    }
}
