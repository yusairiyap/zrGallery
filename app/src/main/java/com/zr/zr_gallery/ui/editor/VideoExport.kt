package com.zr.zr_gallery.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop as CropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.TextItem
import com.zr.zr_gallery.model.Tone
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Everything one video edit holds. Times in ms; [trimEnd] < 0 means the end. */
data class VideoDoc(
    val trimStart: Long = 0,
    val trimEnd: Long = -1,
    val rot90: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val crop: Crop = Crop(),
    val aspect: Float = 0f,
    val tone: Tone = Tone(),
    val speed: Float = 1f,
    val mute: Boolean = false,
    /** 0..2; above 1 makes it louder. */
    val volume: Float = 1f,
    val texts: List<TextItem> = emptyList(),
    /** Shorter side of the saved video: 0 keeps the original size. */
    val shortSide: Int = 0,
) {
    val isUnchanged: Boolean get() = this == VideoDoc()
}

/** Size of the video after turning, before cropping. */
fun orientedSize(doc: VideoDoc, vw: Int, vh: Int): Pair<Int, Int> = if (doc.rot90 % 2 == 1) vh to vw else vw to vh

/** Even pixel size of the saved video. */
fun videoOutputSize(doc: VideoDoc, vw: Int, vh: Int): Pair<Int, Int> {
    val (ow, oh) = orientedSize(doc, vw, vh)
    var w = doc.crop.w * ow
    var h = doc.crop.h * oh
    if (doc.shortSide > 0) {
        val short = min(w, h)
        if (short > doc.shortSide) { val k = doc.shortSide / short; w *= k; h *= k }
    }
    fun even(v: Float) = max(2, (v / 2f).roundToInt() * 2)
    return even(w) to even(h)
}

/** Picture flips to use before the turn, so they act on the turned picture. */
fun preTurnFlips(doc: VideoDoc): Pair<Boolean, Boolean> =
    if (doc.rot90 % 2 == 1) doc.flipV to doc.flipH else doc.flipH to doc.flipV

/**
 * Saves the edit of the video at [uri] (shown size [vw] x [vh]) to [out]
 * with Media3 Transformer. [onProgress] gets 0..100. Returns null when it
 * worked, else a short reason.
 */
@OptIn(UnstableApi::class)
suspend fun exportVideo(
    ctx: Context,
    uri: android.net.Uri,
    vw: Int,
    vh: Int,
    durationMs: Long,
    doc: VideoDoc,
    out: File,
    onProgress: (Int) -> Unit,
): String? {
    val clip = MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(doc.trimStart.coerceAtLeast(0))
        .apply { if (doc.trimEnd in 1 until durationMs) setEndPositionMs(doc.trimEnd) }
        .build()
    val media = MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build()

    val video = ArrayList<Effect>()
    val (flipX, flipY) = preTurnFlips(doc)
    if (doc.rot90 % 4 != 0 || flipX || flipY) {
        video += ScaleAndRotateTransformation.Builder()
            .setScale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)
            // Media3 turns anticlockwise.
            .setRotationDegrees((360 - (doc.rot90 % 4) * 90).toFloat() % 360f)
            .build()
    }
    val c = doc.crop
    if (!c.isFull) video += CropEffect(c.l * 2f - 1f, c.r * 2f - 1f, 1f - c.b * 2f, 1f - c.t * 2f)
    if (doc.tone != Tone()) {
        val gl = ColorMath.toGl(ColorMath.matrix(doc.tone))
        video += RgbMatrix { _, _ -> gl }
    }
    val (ow, oh) = videoOutputSize(doc, vw, vh)
    video += Presentation.createForWidthAndHeight(ow, oh, Presentation.LAYOUT_SCALE_TO_FIT)
    if (doc.speed != 1f) video += SpeedChangeEffect(doc.speed)
    if (doc.texts.any { it.text.isNotBlank() }) {
        // The words drawn on a see-through picture the size of the video.
        val overlay = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlay)
        for (t in doc.texts) EditRender.drawText(canvas, t, ow.toFloat(), oh.toFloat())
        video += OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(overlay)))
    }

    val audio = ArrayList<AudioProcessor>()
    if (!doc.mute && doc.volume != 1f) {
        val mix = ChannelMixingAudioProcessor()
        for (n in 1..8) mix.putChannelMixingMatrix(ChannelMixingMatrix.create(n, n).scaleBy(doc.volume))
        audio += mix
    }
    if (!doc.mute && doc.speed != 1f) audio += SonicAudioProcessor().apply { setSpeed(doc.speed) }

    val edited = EditedMediaItem.Builder(media)
        .setRemoveAudio(doc.mute)
        .setEffects(Effects(audio, video))
        .build()

    out.delete()
    return suspendCancellableCoroutine { cont ->
        val main = Handler(Looper.getMainLooper())
        val holder = ProgressHolder()
        var transformer: Transformer? = null
        val tick = object : Runnable {
            override fun run() {
                val t = transformer ?: return
                if (t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                main.postDelayed(this, 250)
            }
        }
        transformer = Transformer.Builder(ctx)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    main.removeCallbacks(tick)
                    if (cont.isActive) cont.resume(null)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    main.removeCallbacks(tick)
                    if (cont.isActive) cont.resume("error ${exportException.errorCode}")
                }
            })
            .build()
        cont.invokeOnCancellation {
            main.post { transformer?.cancel(); main.removeCallbacks(tick) }
        }
        transformer?.start(edited, out.absolutePath)
        main.postDelayed(tick, 250)
    }
}
