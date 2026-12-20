package com.zr.zr_gallery.ui.viewer

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.formatDuration
import com.zr.zr_gallery.ui.common.VideoSurface
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Mute stays on while moving between videos, until switched off. */
private var sessionMuted = false

private const val DRAG_DISMISS = 1
private const val DRAG_SEEK = 2
private const val DRAG_VOLUME = 3
private const val DRAG_BRIGHTNESS = 4

/**
 * Full video player: pinch to zoom, swipe to seek, up/down on the right
 * for volume and on the left for brightness, down in the middle to close,
 * double-tap the sides to jump 10 s, a film strip timeline, speed, loop
 * and a frame snap.
 */
@Composable
fun VideoPage(
    item: MediaItem,
    active: Boolean,
    chromeVisible: Boolean,
    controlsLift: Dp,
    onToggleChrome: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onDismissDrag: (Float) -> Unit,
    onDismissEnd: (Float) -> Unit,
    onPlayingChanged: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val settings = app.settings
    val scope = rememberCoroutineScope()
    val overlays = LocalOverlays.current
    val zoom = remember { ZoomState(6f) }
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    // Read only while drawing the timeline, so moving it every frame skips recomposition.
    val smooth = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(item.durationMs) }
    var loop by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(sessionMuted) }
    var hint by remember { mutableStateOf<Pair<ImageVector, String>?>(null) }
    var hintId by remember { mutableLongStateOf(0L) }
    // Kept after the chip starts hiding, so it fades out with its words.
    var lastHint by remember { mutableStateOf<Pair<ImageVector, String>?>(null) }
    var flash by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    val activity = ctx.findActivity()
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    fun showHint(icon: ImageVector, text: String) { hint = icon to text; lastHint = icon to text; hintId++ }
    val playingCallback by rememberUpdatedState(onPlayingChanged)
    LaunchedEffect(hintId) { if (hint != null) { delay(700); hint = null } }

    fun lock() = onLockChanged(zoomed || (playing && !settings.videoSwipePages))

    val onScreen by rememberUpdatedState(active)
    // Pages next to the one on screen get their player ready too, paused, so
    // the first frame is already drawn when they slide in: no flash of a
    // still or an empty frame.
    LaunchedEffect(Unit) {
        if (player == null) {
            player = ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
                repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                volume = if (sessionMuted) 0f else 1f
                playWhenReady = false
                prepare()
            }
        }
    }
    // Plays once this page has settled on screen, also when swiped back to;
    // pauses as soon as another page settles.
    LaunchedEffect(active, player) {
        val pl = player ?: return@LaunchedEffect
        if (active) {
            muted = sessionMuted
            pl.volume = if (muted) 0f else 1f
            if (pl.playbackState == Player.STATE_ENDED) pl.seekTo(0)
            pl.play()
        } else {
            pl.pause()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    val p = player
    DisposableEffect(p) {
        if (p == null) return@DisposableEffect onDispose {}
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                playingCallback(isPlaying)
                if (isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else if (onScreen) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                lock()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (p.duration > 0) duration = p.duration
            }
        }
        p.addListener(l)
        onDispose { p.removeListener(l) }
    }
    LaunchedEffect(p) {
        // Every frame while playing, so the timeline glides instead of stepping.
        var lastText = 0L
        while (isActive && p != null) {
            if (p.isPlaying) androidx.compose.runtime.withFrameNanos { } else delay(120)
            val now = p.currentPosition
            smooth.longValue = now
            val clock = android.os.SystemClock.uptimeMillis()
            if (clock - lastText >= 250 || !p.isPlaying) { position = now; lastText = clock }
        }
    }

    fun jump(sec: Int) {
        val pl = player ?: return
        pl.seekTo((pl.currentPosition + sec * 1000L).coerceIn(0L, duration))
        showHint(if (sec > 0) Icons.Rounded.Forward10 else Icons.Rounded.Replay10, "${if (sec > 0) "+" else ""}${sec}s")
    }
    fun setMute(m: Boolean) {
        muted = m; sessionMuted = m; player?.volume = if (m) 0f else 1f
        showHint(if (m) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (m) "Muted" else "Sound on")
    }
    fun snap() {
        val at = player?.currentPosition ?: return
        flash = true
        scope.launch {
            delay(140); flash = false
        }
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                try {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(ctx, item.uri)
                    val bmp = r.getFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                    r.release()
                    bmp?.let { ByteArrayOutputStream().also { o -> it.compress(Bitmap.CompressFormat.JPEG, 95, o) }.toByteArray() }
                } catch (_: Exception) { null }
            }
            val saved = bytes?.let { app.ownFolders.save(it, "zrGallery_snap_${System.currentTimeMillis()}.jpg", collage = false) }
            overlays.toast(if (saved != null) "Saved ${formatDuration(at)} to Video snaps" else "Could not save this frame")
        }
    }

    // One-finger swipes.
    var seekTarget by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0.5f) }
    val handler = remember {
        object : DragHandler {
            override fun classify(start: Offset, horizontal: Boolean, size: Size): Int {
                if (player == null) return if (horizontal) 0 else DRAG_DISMISS
                if (horizontal) return if (settings.videoSwipePages) 0 else DRAG_SEEK
                val x = start.x / size.width
                return when {
                    settings.videoSwipeCloses -> DRAG_DISMISS
                    x > 0.65f -> { level = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC); DRAG_VOLUME }
                    x < 0.35f -> { level = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: 0.5f; DRAG_BRIGHTNESS }
                    else -> DRAG_DISMISS
                }
            }
            override fun drag(kind: Int, total: Offset, delta: Offset) {
                val h = zoom.size.height.coerceAtLeast(1f)
                val w = zoom.size.width.coerceAtLeast(1f)
                when (kind) {
                    DRAG_DISMISS -> onDismissDrag(total.y)
                    DRAG_SEEK -> {
                        val range = if (duration < 90_000) duration else 90_000L
                        val d = (total.x / w * range).toLong()
                        seekTarget = ((player?.currentPosition ?: 0L) + d).coerceIn(0L, duration)
                        showHint(if (d >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, "${formatDuration(seekTarget)} / ${formatDuration(duration)}")
                    }
                    DRAG_VOLUME -> {
                        level = (level - delta.y / (h * 0.7f)).coerceIn(0f, 1f)
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).roundToInt(), 0)
                        showHint(if (level == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "${(level * 100).roundToInt()}%")
                    }
                    DRAG_BRIGHTNESS -> {
                        level = (level - delta.y / (h * 0.7f)).coerceIn(0.02f, 1f)
                        activity?.window?.let { win -> win.attributes = win.attributes.apply { screenBrightness = level } }
                        showHint(Icons.Rounded.Brightness6, "${(level * 100).roundToInt()}%")
                    }
                }
            }
            override fun end(kind: Int, velocityY: Float) {
                if (kind == DRAG_SEEK) player?.seekTo(seekTarget)
                if (kind == DRAG_DISMISS) onDismissEnd(velocityY)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } } }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .zoomGestures(zoom, scope, handler) { zoomed = it; lock() }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleChrome() },
                        onDoubleTap = { at ->
                            val x = at.x / size.width
                            if (zoom.zoomed || x in 0.33f..0.67f) scope.launch { zoom.toggle(at, 2.2f); zoomed = zoom.zoomed; lock() }
                            else jump(if (x < 0.33f) -10 else 10)
                        },
                    )
                },
        ) {
            Box(Modifier.fillMaxSize().zoomLayer(zoom)) {
                // The still stays put under the video, so nothing swaps in and out.
                com.zr.zr_gallery.ui.common.ThumbImage(item, 512, Modifier.fillMaxSize(), ContentScale.Fit)
                if (p != null) VideoSurface(p, Modifier.fillMaxSize(), crop = false, fallback = item)
            }
        }
        if (flash) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.5f)))
        androidx.compose.animation.AnimatedVisibility(
            hint != null,
            Modifier.align(Alignment.Center),
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 700f), initialScale = 0.8f),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(220)) +
                androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(220), targetScale = 0.9f),
        ) {
            val (icon, text) = hint ?: lastHint ?: return@AnimatedVisibility
            Glass(shape = RoundedCornerShape(22.dp)) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Ink.onGlass)
                    Spacer(Modifier.width(10.dp))
                    Text(text, color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
        AnimatedVisibility(
            chromeVisible && p != null,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            val menuAnchor = rememberAnchor()
            Glass(
                Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = controlsLift + 18.dp).widthIn(max = 720.dp).fillMaxWidth(),
                RoundedCornerShape(24.dp), strong = true,
            ) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", {
                        val pl = player ?: return@GlassIconButton
                        if (pl.isPlaying) pl.pause() else { if (pl.playbackState == Player.STATE_ENDED) pl.seekTo(0); pl.play() }
                    }, size = 40.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(formatDuration(position), color = Ink.onGlass, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    FilmScrubber(item, { smooth.longValue }, duration, Modifier.weight(1f).height(40.dp)) { player?.seekTo(it) }
                    Spacer(Modifier.width(8.dp))
                    Text(formatDuration(duration), color = Ink.muted, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(Icons.Rounded.CameraAlt, "Save this frame as a photo", { snap() }, size = 36.dp)
                    Spacer(Modifier.width(4.dp))
                    GlassIconButton(Icons.Rounded.MoreHoriz, "More", {
                        overlays.menu(menuAnchor.rect, listOf(
                            MenuEntry.Item(if (muted) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (muted) "Sound on" else "Mute") { setMute(!muted) },
                            MenuEntry.Item(Icons.Rounded.Repeat, "Loop", checked = loop) {
                                loop = !loop; player?.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                showHint(if (loop) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, if (loop) "Loop on" else "Loop off")
                            },
                            MenuEntry.Choices(Icons.Rounded.Speed, "Speed", speeds.map { "${it}x".replace(".0x", "x") }, speeds.indexOf(speed).coerceAtLeast(0)) {
                                speed = speeds[it]; player?.playbackParameters = PlaybackParameters(speed)
                                showHint(Icons.Rounded.Speed, "${speed}x".replace(".0x", "x"))
                            },
                        ))
                    }, Modifier.anchor(menuAnchor), size = 36.dp)
                }
            }
        }
    }
}

private val speeds = listOf(0.5f, 1f, 1.5f, 2f)

/** Frames of the last few videos, so the strip doesn't load again each time it shows. */
private val filmCache = object : LinkedHashMap<String, androidx.compose.runtime.snapshots.SnapshotStateList<ImageBitmap?>>(4, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, androidx.compose.runtime.snapshots.SnapshotStateList<ImageBitmap?>>?) = size > 3
}

/** A slim strip of the video's frames that works as its timeline. Drag or tap to scrub. */
@Composable
fun FilmScrubber(item: MediaItem, position: () -> Long, duration: Long, modifier: Modifier = Modifier, onSeek: (Long) -> Unit) {
    val ctx = LocalContext.current
    // Kept across the controls hiding and showing; made again only for another video.
    val frames = remember(item.key) {
        filmCache.getOrPut(item.key) { mutableStateListOf<ImageBitmap?>().apply { repeat(10) { add(null) } } }
    }
    LaunchedEffect(item.key) {
        if (frames.none { it == null }) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            try {
                val r = MediaMetadataRetriever()
                r.setDataSource(ctx, item.uri)
                val total = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: item.durationMs).coerceAtLeast(1)
                for (i in 0 until 10) {
                    val t = total * (2 * i + 1) / 20
                    if (frames[i] != null) continue
                    val b = r.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
                    if (b != null) withContext(Dispatchers.Main) { frames[i] = b.asImageBitmap() }
                }
                r.release()
            } catch (_: Exception) {}
        }
    }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    val d = LocalDensity.current
    BoxWithConstraints(
        modifier.clip(RoundedCornerShape(10.dp))
            .pointerInput(duration) {
                detectTapGestures { onSeek((it.x / size.width * duration).toLong().coerceIn(0, duration)) }
            }
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { scrub = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { scrub = null },
                    onDragCancel = { scrub = null },
                ) { c, _ ->
                    c.consume()
                    val f = (c.position.x / size.width).coerceIn(0f, 1f)
                    scrub = f
                    onSeek((f * duration).toLong())
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            frames.forEach { f ->
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0x33000000))) {
                    if (f != null) Image(f, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        // Worked out in the draw and layout steps only, so a frame-by-frame
        // position never recomposes the strip.
        fun frac() = (scrub ?: if (duration > 0) position().toFloat() / duration else 0f).coerceIn(0f, 1f)
        val tint = accent.copy(alpha = 0.22f)
        Box(Modifier.fillMaxSize().drawBehind { drawRect(tint, size = size.copy(width = size.width * frac())) })
        Box(
            Modifier.offset { IntOffset((constraints.maxWidth * frac()).roundToInt() - 2.dp.roundToPx(), 0) }.width(4.dp).fillMaxHeight()
                .background(Color.White, RoundedCornerShape(2.dp)),
        )
    }
}

