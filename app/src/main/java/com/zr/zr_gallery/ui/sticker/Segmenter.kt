package com.zr.zr_gallery.ui.sticker

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.zr.zr_gallery.data.awaitTask
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds the main subject of a photo on the phone, with Google's ML Kit
 * subject segmentation (it runs through Google Play services; nothing is
 * uploaded). The first use may download the model once.
 */
object Segmenter {
    /**
     * One confidence value (0 to 1) per pixel of [bitmap], row by row, or
     * null when the cut-out can't run on this phone. [status] tells the
     * screen what is happening.
     */
    suspend fun foreground(context: Context, bitmap: Bitmap, status: (String) -> Unit): FloatArray? {
        var out: FloatArray? = null
        return if (foregrounds(context, listOf(bitmap), status) { _, mask -> out = mask }) out else null
    }

    /** The same for several pictures in a row, like the frames of a video. False when it can't run. */
    suspend fun foregrounds(context: Context, bitmaps: List<Bitmap>, status: (String) -> Unit, onMask: (Int, FloatArray?) -> Unit): Boolean {
        val options = SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val installer = ModuleInstall.getClient(context)
            val available = try {
                installer.areModulesAvailable(segmenter).awaitTask().areModulesAvailable()
            } catch (_: Exception) {
                true // Let process() try and report.
            }
            if (!available) {
                status("Getting the cut-out tool ready (one time only)…")
                val done = CompletableDeferred<Boolean>()
                val listener = InstallStatusListener { update ->
                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> done.complete(true)
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED -> done.complete(false)
                        else -> update.progressInfo?.let { p ->
                            if (p.totalBytesToDownload > 0) {
                                status("Getting the cut-out tool ready… ${p.bytesDownloaded * 100 / p.totalBytesToDownload}%")
                            }
                        }
                    }
                }
                val request = ModuleInstallRequest.newBuilder().addApi(segmenter).setListener(listener).build()
                try {
                    val response = installer.installModules(request).awaitTask()
                    if (response.areModulesAlreadyInstalled()) done.complete(true)
                    val ok = withTimeoutOrNull(120_000) { done.await() } ?: false
                    if (!ok) return false
                } finally {
                    installer.unregisterListener(listener)
                }
            }
            for ((i, bitmap) in bitmaps.withIndex()) {
                status(if (bitmaps.size == 1) "Finding the subject…" else "Finding the subject… ${i + 1} of ${bitmaps.size}")
                val mask = segmenter.process(InputImage.fromBitmap(bitmap, 0)).awaitTask().foregroundConfidenceMask
                if (mask == null) { onMask(i, null); continue }
                mask.rewind()
                val out = FloatArray(mask.remaining())
                mask.get(out)
                onMask(i, if (out.size == bitmap.width * bitmap.height) out else null)
            }
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        } finally {
            try { segmenter.close() } catch (_: Exception) {}
        }
    }
}
