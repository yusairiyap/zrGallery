package com.zr.zr_gallery.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Crop as CropEffect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.FxMove
import com.zr.zr_gallery.model.SpeedRamp
import com.zr.zr_gallery.model.TextItem
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.fadeAt
import com.zr.zr_gallery.model.speedRampById
import com.zr.zr_gallery.model.videoFxById
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.ByteBuffer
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
    /** Id of a moving effect, or "". */
    val fx: String = "",
    /** Id of a speed that changes through the video, used in place of [speed], or "". */
    val ramp: String = "",
    /** Fade from and to black, in ms. */
    val fadeIn: Int = 0,
    val fadeOut: Int = 0,
    /** MediaStore id of a song to play along, or -1. It repeats when the video is longer. */
    val musicId: Long = -1,
    val musicName: String = "",
    val musicVolume: Float = 0.7f,
) {
    val isUnchanged: Boolean get() = this == VideoDoc()
}

/** Size of the video after turning, before cropping. */
fun orientedSize(doc: VideoDoc, vw: Int, vh: Int): Pair<Int, Int> = if (doc.rot90 % 2 == 1) vh to vw else vw to vh

/** Length in ms of the part that is kept, before any speed change. */
fun keptLength(doc: VideoDoc, duration: Long): Long = ((if (doc.trimEnd > 0) min(doc.trimEnd, duration) else duration) - doc.trimStart).coerceAtLeast(1)

/** How long the finished video plays, in ms. */
fun playLength(doc: VideoDoc, duration: Long): Long {
    val kept = keptLength(doc, duration)
    return speedRampById(doc.ramp)?.playTime(kept) ?: (kept / doc.speed).toLong()
}

/** Where [position] of the original lands in the finished video, in ms. */
fun playedAt(doc: VideoDoc, position: Long, duration: Long): Long {
    val at = (position - doc.trimStart).coerceAtLeast(0)
    return speedRampById(doc.ramp)?.played(at, keptLength(doc, duration)) ?: (at / doc.speed).toLong()
}

fun songUri(id: Long): android.net.Uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

/** [ramp] over a video of [lengthMs], the way Media3 asks for it. */
@OptIn(UnstableApi::class)
private class RampSpeed(private val ramp: SpeedRamp, lengthMs: Long) : SpeedProvider {
    private val starts = ramp.starts(lengthMs * 1000)
    private fun index(us: Long) = starts.indexOfLast { it <= us }.coerceAtLeast(0)
    override fun getSpeed(timeUs: Long): Float = ramp.steps[index(timeUs)]
    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
        val now = index(timeUs)
        for (i in now + 1..ramp.steps.lastIndex) if (ramp.steps[i] != ramp.steps[now]) return starts[i]
        return C.TIME_UNSET
    }
}

/** Turns the sound down with the picture's fades. */
@OptIn(UnstableApi::class)
private class FadeSound(private val totalMs: Long, private val inMs: Int, private val outMs: Int) : BaseAudioProcessor() {
    private var frames = 0L

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (f.encoding == C.ENCODING_PCM_16BIT) f else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(input: ByteBuffer) {
        if (!input.hasRemaining()) return
        val out = replaceOutputBuffer(input.remaining())
        val f = inputAudioFormat
        while (input.remaining() >= f.bytesPerFrame) {
            val v = fadeAt(frames * 1000 / f.sampleRate, totalMs, inMs, outMs)
            repeat(f.channelCount) { out.putShort((input.short * v).toInt().toShort()) }
            frames++
        }
        input.position(input.limit())
        out.flip()
    }

    override fun onFlush() { frames = 0 }
    override fun onReset() { frames = 0 }
}

/** One moment of a moving effect as Media3 wants it: middle at 0, up is plus, edges at 1. */
private fun fxMatrix(m: FxMove, aspect: Float) = android.graphics.Matrix().apply {
    // Turn in square units, or a wide picture would shear.
    postScale(aspect, 1f)
    postRotate(-m.turn)
    postScale(m.scale / aspect, m.scale)
    postTranslate(m.dx * 2f, -m.dy * 2f)
}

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
    val ramp = speedRampById(doc.ramp)?.let { RampSpeed(it, keptLength(doc, durationMs)) }
    if (ramp != null) video += SpeedChangeEffect(ramp)
    else if (doc.speed != 1f) video += SpeedChangeEffect(doc.speed)
    // From here on, times are those of the finished video.
    val length = playLength(doc, durationMs)
    val fx = videoFxById(doc.fx)
    fx?.move?.let { move ->
        val aspect = ow.toFloat() / oh
        video += MatrixTransformation { us -> fxMatrix(move(us / 1_000_000f, us / 1000f / length), aspect) }
    }
    fx?.colour?.let { colour -> video += RgbMatrix { us, _ -> ColorMath.toGl(colour(us / 1_000_000f)) } }
    if (doc.texts.any { it.text.isNotBlank() }) {
        // The words drawn on a see-through picture the size of the video.
        val overlay = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(overlay)
        for (t in doc.texts) EditRender.drawText(canvas, t, ow.toFloat(), oh.toFloat())
        video += OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(overlay)))
    }
    val fades = doc.fadeIn > 0 || doc.fadeOut > 0
    if (fades) video += RgbMatrix { us, _ ->
        val v = fadeAt(us / 1000, length, doc.fadeIn, doc.fadeOut)
        ColorMath.toGl(ColorMath.scale(v, v, v))
    }

    val audio = ArrayList<AudioProcessor>()
    fun volume(v: Float) = ChannelMixingAudioProcessor().also { mix ->
        for (n in 1..8) mix.putChannelMixingMatrix(ChannelMixingMatrix.create(n, n).scaleBy(v))
    }
    if (!doc.mute && doc.volume != 1f) audio += volume(doc.volume)
    if (!doc.mute && ramp != null) audio += SpeedChangingAudioProcessor(ramp)
    else if (!doc.mute && doc.speed != 1f) audio += SonicAudioProcessor().apply { setSpeed(doc.speed) }

    val edited = EditedMediaItem.Builder(media)
        .setRemoveAudio(doc.mute)
        .setEffects(Effects(audio, video))
        .build()
    val tracks = arrayListOf(EditedMediaItemSequence(listOf(edited)))
    if (doc.musicId >= 0) {
        val song = EditedMediaItem.Builder(MediaItem.fromUri(songUri(doc.musicId)))
            .setRemoveVideo(true)
            .setEffects(Effects(listOf(volume(doc.musicVolume)), emptyList()))
            .build()
        // Repeats until the video ends.
        tracks += EditedMediaItemSequence(listOf(song), true)
    }
    val composition = Composition.Builder(tracks)
        .apply { if (fades) setEffects(Effects(listOf(FadeSound(length, doc.fadeIn, doc.fadeOut)), emptyList())) }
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
        transformer?.start(composition, out.absolutePath)
        main.postDelayed(tick, 250)
    }
}
