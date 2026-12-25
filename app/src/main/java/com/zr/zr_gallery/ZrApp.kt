package com.zr.zr_gallery

import android.app.Application
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.data.Backup
import com.zr.zr_gallery.data.FileOps
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.MediaRepository
import com.zr.zr_gallery.data.OwnFolders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A small picture of [item], about [px] pixels on its longer side.
 *
 * Loaded through MediaStore's own thumbnail cache, the same one the
 * phone's gallery uses, so most come straight from disk without decoding
 * the full photo or opening the video.
 */
data class Thumb(val item: MediaItem, val px: Int)

class ZrApp : Application(), ImageLoaderFactory {
    lateinit var settings: AppSettings
        private set
    lateinit var repo: MediaRepository
        private set
    lateinit var files: FileOps
        private set
    lateinit var ownFolders: OwnFolders
        private set
    lateinit var backup: Backup
        private set
    lateinit var stickers: com.zr.zr_gallery.data.StickerStore
        private set
    lateinit var insights: com.zr.zr_gallery.data.Insights
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = AppSettings(this)
        repo = MediaRepository(this)
        files = FileOps(this, repo)
        ownFolders = OwnFolders(this, files, settings)
        backup = Backup(this, settings)
        stickers = com.zr.zr_gallery.data.StickerStore(this)
        insights = com.zr.zr_gallery.data.Insights(this, repo, settings)
        // The smart index works while the app is on screen, and in a job while the phone charges.
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) = insights.screenOn()
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) = insights.screenOff()
        })
        com.zr.zr_gallery.data.SmartScanJob.schedule(this, (settings.smartOn || settings.smartPlace) && settings.smartHold.isEmpty())
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(ThumbFetcher.Factory())
            add(ThumbKeyer())
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.3).build() }
        // MediaStore keeps thumbnails on disk already; a second copy would
        // only cost storage.
        .diskCache(null)
        .crossfade(120)
        .respectCacheHeaders(false)
        .build()

    companion object {
        lateinit var instance: ZrApp
            private set
    }
}

private class ThumbFetcher(private val data: Thumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val bmp = options.context.contentResolver.loadThumbnail(data.item.uri, Size(data.px, data.px), null)
        DrawableResult(BitmapDrawable(options.context.resources, bmp), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbFetcher(data, options)
    }
}

private class ThumbKeyer : Keyer<Thumb> {
    override fun key(data: Thumb, options: Options) = com.zr.zr_gallery.ui.common.thumbKey(data.item, data.px)
}
