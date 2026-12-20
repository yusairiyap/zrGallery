package com.zr.zr_gallery.data

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads the phone's whole photo and video index once into memory, then
 * keeps it fresh.
 *
 * One MediaStore query of about 15 small columns takes well under a second
 * even for tens of thousands of files, and after that every folder, smart
 * album and count is a quick filter in memory. That is what makes smart
 * albums and big folders open instantly, unlike the Flutter build which
 * ran a new paged query for each one.
 */
class MediaRepository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _library = MutableStateFlow(Library())
    val library: StateFlow<Library> = _library

    private val lock = Mutex()
    private var pending: Job? = null
    private var observer: ContentObserver? = null

    /** Loads now. Safe to call again; later calls reload. */
    fun load() {
        scope.launch { reload() }
    }

    /** Reloads a moment from now, so a burst of changes reloads only once. */
    fun refresh(delayMs: Long = 800) {
        pending?.cancel()
        pending = scope.launch {
            delay(delayMs)
            reload()
        }
    }

    /** A second look a little later, without cancelling a reload already queued. */
    fun reloadSoon(delayMs: Long) {
        scope.launch { delay(delayMs); reload() }
    }

    fun startWatching() {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        // The phone announces changes on each collection's own address, and a
        // file saved by a browser or app may only show up on the Downloads or
        // Images one, so listen to all of them, not just the general one.
        val uris = listOf(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL),
        )
        for (u in uris) context.contentResolver.registerContentObserver(u, true, o)
        observer = o
    }

    private suspend fun reload() = lock.withLock {
        val items = try {
            withContext(Dispatchers.IO) { query() }
        } catch (_: SecurityException) {
            emptyList()
        }
        // The phone sends change notices for small things (a thumbnail being
        // cached), so only publish when something visible changed.
        val old = _library.value
        if (old.loaded && old.all == items) return@withLock
        _library.value = build(items)
    }

    private fun build(items: List<MediaItem>): Library {
        val folders = items.groupBy { it.bucketId }
            .map { (id, list) ->
                Folder(
                    id = id,
                    name = list.first().bucketName.ifEmpty { "Folder" },
                    items = list,
                    relativePath = list.first().relativePath,
                )
            }
            // The phone's own order: by the newest item, like most galleries.
            .sortedByDescending { it.newest?.dateMs ?: 0L }
        return Library(all = items, folders = folders, loaded = true)
    }

    private fun query(): List<MediaItem> {
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            MediaStore.Files.FileColumns.ORIENTATION,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.RELATIVE_PATH,
        )
        val where = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (" +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, " +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val order = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, " +
            "${MediaStore.Files.FileColumns.DATE_ADDED} DESC, " +
            "${MediaStore.Files.FileColumns._ID} DESC"
        val out = ArrayList<MediaItem>(4096)
        context.contentResolver.query(uri, projection, where, null, order)?.use { cur ->
            while (cur.moveToNext()) {
                val isVideo = cur.getInt(1) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                out += MediaItem(
                    id = cur.getLong(0),
                    isVideo = isVideo,
                    mime = cur.getString(2) ?: if (isVideo) "video/*" else "image/*",
                    name = cur.getString(3) ?: "",
                    width = cur.getInt(4),
                    height = cur.getInt(5),
                    orientation = cur.getInt(6),
                    size = cur.getLong(7),
                    durationMs = cur.getLong(8),
                    takenMs = cur.getLong(9),
                    addedSec = cur.getLong(10),
                    modifiedSec = cur.getLong(11),
                    bucketId = cur.getLong(12).toString(),
                    bucketName = cur.getString(13) ?: "",
                    relativePath = cur.getString(14) ?: "",
                )
            }
        }
        // Items without a taken date sort by their added date instead.
        out.sortWith(compareByDescending<MediaItem> { it.dateMs }.thenByDescending { it.id })
        return out
    }

    /** Audio files for slideshow music, newest first, at most 500. */
    suspend fun audio(): List<Pair<Long, String>> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Pair<Long, String>>()
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE),
                null, null, "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { cur ->
                while (cur.moveToNext() && out.size < 500) {
                    out += cur.getLong(0) to (cur.getString(1) ?: "Music")
                }
            }
        } catch (_: SecurityException) {
        }
        out
    }
}
