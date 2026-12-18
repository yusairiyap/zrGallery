package com.zr.zr_gallery

import android.content.ClipData
import android.content.ClipDescription
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.WindowManager
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

// FlutterFragmentActivity (not FlutterActivity) is required by local_auth,
// which shows the fingerprint dialog for the vault.
class MainActivity : FlutterFragmentActivity() {
    // Set from Settings > High refresh rate. Off lets the screen fall back
    // to the system's own choice, which saves battery on 120 Hz panels.
    private var highRefresh = true

    // Video frames for the scrubber are read one at a time on this thread,
    // with the last video kept open so previews come back quickly.
    private val frameThread = Executors.newSingleThreadExecutor()
    private var frameRetriever: MediaMetadataRetriever? = null
    private var frameVideoId: Long = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferHighRefreshRate()
    }

    override fun onResume() {
        super.onResume()
        preferHighRefreshRate()
    }

    // Many phones and tablets keep apps at 60 Hz unless the app asks for more.
    // Pick the fastest display mode that keeps the current resolution, so
    // scrolling and animations run at 90/120/144 Hz where the screen supports it.
    private fun preferHighRefreshRate() {
        val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val current = disp.mode
        val best = disp.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return
        val wanted = if (highRefresh) best.modeId else 0
        val params = window.attributes
        if (params.preferredDisplayModeId != wanted) {
            params.preferredDisplayModeId = wanted
            window.attributes = params
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        // Keeps the screen awake while videos or slideshows play.
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.zr.zr_gallery/screen")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "keepOn" -> {
                        if (call.arguments == true) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                        result.success(null)
                    }
                    "dragOut" -> result.success(dragOut(call.arguments as Map<*, *>))
                    "frames" -> {
                        val args = call.arguments as Map<*, *>
                        val id = (args["id"] as String).toLong()
                        val times = (args["ms"] as List<*>).map { (it as Number).toLong() }
                        val height = (args["height"] as Number).toInt()
                        val exact = args["exact"] == true
                        frameThread.execute {
                            val out = try {
                                frames(id, times, height, exact)
                            } catch (e: Exception) {
                                emptyList<ByteArray?>()
                            }
                            runOnUiThread { result.success(out) }
                        }
                    }
                    "snapFrame" -> {
                        val args = call.arguments as Map<*, *>
                        val id = (args["id"] as String).toLong()
                        val ms = (args["ms"] as Number).toLong()
                        // Decoding a frame can take a moment, so keep it off
                        // the UI thread.
                        Thread {
                            val bytes = try {
                                snapFrame(id, ms)
                            } catch (e: Exception) {
                                null
                            }
                            runOnUiThread { result.success(bytes) }
                        }.start()
                    }
                    "highRefresh" -> {
                        highRefresh = call.arguments == true
                        preferHighRefreshRate()
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }
    }

    // Starts a system drag that other apps (a browser, chat, notes, or an app
    // in split screen) can drop. The items go as MediaStore content links,
    // and the drop target gets read access to just those items.
    private fun dragOut(args: Map<*, *>): Boolean {
        val ids = (args["ids"] as? List<*>)?.mapNotNull { (it as? String)?.toLongOrNull() }
            ?: return false
        if (ids.isEmpty()) return false
        val videos = (args["videos"] as? List<*>)?.map { it == true } ?: emptyList()
        val mimes = (args["mimes"] as? List<*>)?.mapNotNull { it as? String }
            ?.distinct()?.toTypedArray() ?: arrayOf("image/*")
        val uris = ids.mapIndexed { i, id ->
            val base = if (videos.getOrNull(i) == true) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            ContentUris.withAppendedId(base, id)
        }
        val clip = ClipData(ClipDescription("zrGallery", mimes), ClipData.Item(uris[0]))
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        val bytes = args["thumb"] as? ByteArray
        val bitmap = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        val view = window.decorView
        return view.startDragAndDrop(
            clip,
            ThumbShadow(view, bitmap, uris.size),
            null,
            View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
        )
    }

    // The picture under the finger while dragging: a rounded thumbnail,
    // with a count badge when several items go.
    private class ThumbShadow(
        view: View,
        private val bitmap: Bitmap?,
        private val count: Int,
    ) : View.DragShadowBuilder(view) {
        private val density = view.resources.displayMetrics.density
        private val size = (128 * density).toInt()

        override fun onProvideShadowMetrics(outSize: Point, outTouch: Point) {
            outSize.set(size, size)
            outTouch.set(size / 2, size / 2)
        }

        override fun onDrawShadow(canvas: Canvas) {
            val s = size.toFloat()
            val clip = Path().apply {
                addRoundRect(RectF(0f, 0f, s, s), 18 * density, 18 * density, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clip)
            val bmp = bitmap
            if (bmp == null) {
                canvas.drawColor(Color.DKGRAY)
            } else {
                val side = minOf(bmp.width, bmp.height)
                val left = (bmp.width - side) / 2
                val top = (bmp.height - side) / 2
                canvas.drawBitmap(
                    bmp,
                    Rect(left, top, left + side, top + side),
                    RectF(0f, 0f, s, s),
                    Paint(Paint.FILTER_BITMAP_FLAG),
                )
            }
            canvas.restore()
            if (count > 1) {
                val r = 15 * density
                val cx = s - r - 6 * density
                val cy = r + 6 * density
                canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(124, 92, 255)
                })
                val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 13 * density
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                canvas.drawText(count.toString(), cx, cy - (text.ascent() + text.descent()) / 2, text)
            }
        }
    }

    // The video frame at [ms] milliseconds, full size, as a JPEG.
    private fun snapFrame(id: Long, ms: Long): ByteArray? {
        val uri = ContentUris.withAppendedId(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
        )
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(this, uri)
            val frame = retriever.getFrameAtTime(
                ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: return null
            val out = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, 95, out)
            frame.recycle()
            return out.toByteArray()
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
            }
        }
    }

    // Small frames of video [id] at each time in [times] (milliseconds),
    // [height] pixels tall, as JPEGs. Runs on frameThread only.
    private fun frames(id: Long, times: List<Long>, height: Int, exact: Boolean): List<ByteArray?> {
        if (frameVideoId != id) {
            try {
                frameRetriever?.release()
            } catch (e: Exception) {
            }
            val uri = ContentUris.withAppendedId(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id
            )
            frameRetriever = MediaMetadataRetriever().apply { setDataSource(this@MainActivity, uri) }
            frameVideoId = id
        }
        val r = frameRetriever ?: return emptyList()
        val option = if (exact) {
            MediaMetadataRetriever.OPTION_CLOSEST
        } else {
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        }
        return times.map { ms ->
            try {
                val full = r.getFrameAtTime(ms * 1000, option) ?: return@map null
                val scale = height.toFloat() / full.height
                val small = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        full, (full.width * scale).toInt().coerceAtLeast(1), height, true
                    )
                } else {
                    full
                }
                val out = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, 80, out)
                if (small !== full) small.recycle()
                full.recycle()
                out.toByteArray()
            } catch (e: Exception) {
                null
            }
        }
    }
}
