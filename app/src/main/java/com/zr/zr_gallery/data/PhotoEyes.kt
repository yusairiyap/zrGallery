package com.zr.zr_gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.zr.zr_gallery.model.Geo
import com.zr.zr_gallery.model.Insight
import com.zr.zr_gallery.model.Look
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

/** Waits for a Play services task without blocking a thread. */
suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { if (c.isActive) c.resume(it) }
    addOnFailureListener { if (c.isActive) c.resumeWithException(it) }
    addOnCanceledListener { c.cancel() }
}

/** A photo turned upright, about [maxPx] on its longer side. Null when it can't be read. */
fun decodeUpright(context: Context, item: MediaItem, maxPx: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, item.uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.isMutableRequired = false
        val long = max(info.size.width, info.size.height)
        if (long > maxPx) {
            val s = maxPx.toFloat() / long
            d.setTargetSize(max(1, (info.size.width * s).toInt()), max(1, (info.size.height * s).toInt()))
        }
    }
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}

/** Where a photo or video was taken, from the file itself. Needs the photo location permission. */
@Suppress("DEPRECATION")
fun readPlace(context: Context, item: MediaItem): Pair<Double, Double>? = try {
    val uri = MediaStore.setRequireOriginal(item.uri)
    if (item.isVideo) {
        val r = MediaMetadataRetriever()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { r.setDataSource(it.fileDescriptor) }
            Geo.parseIso6709(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        } finally {
            r.release()
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { s ->
            val at = FloatArray(2)
            if (ExifInterface(s).getLatLong(at)) at[0].toDouble() to at[1].toDouble() else null
        }
    }?.takeIf { Geo.valid(it.first, it.second) }
} catch (_: Exception) {
    null
}

/**
 * Looks at one picture at a time with Google's ML Kit, on the phone.
 *
 * Labels are built into the app. The text and face models are fetched by
 * Play services; until they arrive those steps stay open and are tried
 * again the next time.
 */
class PhotoEyes(private val context: Context) {
    private val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.5f).build())
    private val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val faces: FaceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build(),
    )
    private var canRead = true
    private var canSeeFaces = true

    fun close() {
        for (c in listOf(labeler, reader, faces)) try { c.close() } catch (_: Exception) {}
    }

    /** Runs the [steps] (a sum of the Insight constants) on [item] and returns [old] with the answers added. */
    suspend fun look(item: MediaItem, old: Insight, steps: Int): Insight {
        val frames = if (item.isVideo) videoFrames(item) else listOfNotNull(decodeUpright(context, item, 1280))
        // Damaged or not supported: don't try this file again.
        if (frames.isEmpty()) return old.copy(done = old.done or steps)
        var out = old
        try {
            // The middle frame of a video stands for its look.
            val main = frames[frames.size / 2]
            if (steps and Insight.LOOK != 0) out = pixels(main, out)
            if (steps and Insight.LABELS != 0) {
                val found = HashMap<String, Float>()
                for (f in frames) step { labeler.process(InputImage.fromBitmap(f, 0)).awaitTask() }?.forEach { l ->
                    val name = l.text.lowercase()
                    found[name] = max(found[name] ?: 0f, l.confidence)
                }
                out = out.copy(labels = found, done = out.done or Insight.LABELS)
            }
            if (steps and Insight.FACES != 0 && canSeeFaces) out = findFaces(frames, out)
            if (steps and Insight.TEXT != 0 && canRead) out = readText(item, main, out)
        } finally {
            frames.forEach { it.recycle() }
        }
        return out
    }

    private fun pixels(b: Bitmap, i: Insight): Insight {
        val s = 512f / max(b.width, b.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(b, max(8, (b.width * s).toInt()), max(8, (b.height * s).toInt()), true) else b
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val r = if (small.width >= 9 && small.height >= 8) Look.of(px, small.width, small.height) else null
        if (small !== b) small.recycle()
        if (r == null) return i.copy(done = i.done or Insight.LOOK)
        return i.copy(hash = r.hash, sharp = r.sharp, colourful = r.colourful, bright = r.bright, colours = r.colours, done = i.done or Insight.LOOK)
    }

    private suspend fun findFaces(frames: List<Bitmap>, i: Insight): Insight {
        var most = 0; var share = 0f; var smile = 0f
        for (f in frames) {
            val list = step(onMissing = { canSeeFaces = false; fetch() }) { faces.process(InputImage.fromBitmap(f, 0)).awaitTask() }
            if (!canSeeFaces) return i
            if (list == null) continue
            most = max(most, list.size)
            for (face in list) {
                share = max(share, face.boundingBox.width().toFloat() * face.boundingBox.height() / (f.width.toFloat() * f.height))
                smile = max(smile, face.smilingProbability ?: 0f)
            }
        }
        return i.copy(faces = most, faceShare = share.coerceIn(0f, 1f), smile = smile, done = i.done or Insight.FACES)
    }

    private suspend fun readText(item: MediaItem, main: Bitmap, i: Insight): Insight {
        val first = step(onMissing = { canRead = false; fetch() }) { reader.process(InputImage.fromBitmap(main, 0)).awaitTask() }
        if (!canRead) return i
        var text = first?.text.orEmpty()
        // Some words were seen: read again, sharper, so small print on a page comes out right.
        if (text.length > 12 && !item.isVideo && max(item.width, item.height) > 1600) {
            decodeUpright(context, item, 2400)?.let { big ->
                step { reader.process(InputImage.fromBitmap(big, 0)).awaitTask() }?.text?.let { if (it.length > text.length) text = it }
                big.recycle()
            }
        }
        return i.copy(text = text.take(4000), done = i.done or Insight.TEXT)
    }

    /** Runs one ML step. A picture it can't handle gives null; a model that isn't there yet calls [onMissing]. */
    private suspend fun <T> step(onMissing: () -> Unit = {}, run: suspend () -> T): T? = try {
        run()
    } catch (e: CancellationException) {
        throw e
    } catch (e: MlKitException) {
        if (e.errorCode == MlKitException.UNAVAILABLE || e.errorCode == MlKitException.NOT_FOUND) onMissing()
        null
    } catch (e: Exception) {
        Log.w("PhotoEyes", "A step failed", e)
        null
    }

    /** Asks Play services to get the missing models, in its own time. */
    private fun fetch() {
        try {
            ModuleInstall.getClient(context).installModules(
                ModuleInstallRequest.newBuilder().addApi(reader).addApi(faces).build(),
            )
        } catch (_: Exception) {
        }
    }

    private fun videoFrames(item: MediaItem): List<Bitmap> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, item.uri)
            val len = item.durationMs.takeIf { it > 0 } ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            listOf(0.15, 0.5, 0.85).mapNotNull { at ->
                r.getScaledFrameAtTime((len * 1000 * at).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 960, 960)
            }.map { b -> if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false) }
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    /** All the words in a photo, for "Copy text". Null when the text model isn't ready. */
    suspend fun words(item: MediaItem): String? {
        val b = decodeUpright(context, item, 2800) ?: return ""
        return try {
            reader.process(InputImage.fromBitmap(b, 0)).awaitTask().text
        } catch (e: MlKitException) {
            fetch()
            null
        } finally {
            b.recycle()
        }
    }
}
