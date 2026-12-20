package com.zr.zr_gallery.ui.slideshow

import android.content.ContentUris
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.common.FullImage
import com.zr.zr_gallery.ui.common.ThumbImage
import com.zr.zr_gallery.ui.common.VideoSurface
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.viewer.findActivity
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Full-screen slideshow: slow pan and zoom on photos, videos played through, crossfades and optional music. */
@Composable
fun SlideshowScreen(route: Route.Slideshow) {
    val settings = app.settings
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val items = route.items
    if (items.isEmpty()) return
    var index by remember { mutableIntStateOf(route.start.coerceIn(0, items.lastIndex)) }
    var paused by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    val current = items[index]

    val window = ctx.findActivity()?.window
    DisposableEffect(Unit) {
        window?.let {
            it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val c = WindowCompat.getInsetsController(it, it.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            window?.let {
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Background music from Settings, looping.
    val music = remember {
        settings.musicId?.toLongOrNull()?.let { id ->
            ExoPlayer.Builder(ctx).build().apply {
                setMediaItem(androidx.media3.common.MediaItem.fromUri(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)))
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
                prepare()
            }
        }
    }
    DisposableEffect(music) { onDispose { music?.release() } }
    LaunchedEffect(paused) { music?.playWhenReady = !paused }

    val slideHaze = com.zr.zr_gallery.ui.glass.rememberScreenHaze()
    fun next() { index = (index + 1) % items.size; step++ }
    fun previous() { index = (index - 1 + items.size) % items.size; step++ }

    // Photos move on after the set time; videos when they end.
    LaunchedEffect(step, paused, current.isVideo) {
        if (!paused && !current.isVideo) {
            delay((settings.slideSeconds * 1000).toLong())
            next()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { chrome = !chrome } }) {
        // The slides are the blur source for the controls on top.
        com.zr.zr_gallery.ui.glass.HazeSource(slideHaze, Modifier.fillMaxSize()) {
            Crossfade(step to current, animationSpec = tween(900), label = "slide") { (s, item) ->
                if (item.isVideo) SlideVideo(item, muted = music != null, paused = paused, onEnded = { if (s == step) next() })
                else KenBurns(item, seed = s, enabled = settings.kenBurns && !paused, durationMs = (settings.slideSeconds * 1000).toInt() + 900)
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(com.zr.zr_gallery.ui.glass.LocalHaze provides slideHaze) {
        AnimatedVisibility(chrome, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)) {
                Row(Modifier.fillMaxWidth().align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Rounded.Close, "Close", { nav.pop() })
                    Box(Modifier.weight(1f))
                    Glass(shape = RoundedCornerShape(20.dp)) {
                        Text("${index + 1} / ${items.size}", color = Ink.onGlass, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
                Glass(Modifier.align(Alignment.BottomCenter), RoundedCornerShape(32.dp), strong = true) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { previous() }) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Ink.onGlass) }
                        FilledIconButton(onClick = { paused = !paused }, modifier = Modifier.size(52.dp)) {
                            Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Play" else "Pause", modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = { next() }) { Icon(Icons.Rounded.SkipNext, "Next", tint = Ink.onGlass) }
                    }
                }
            }
        }
        }
    }
}

/** A photo that slowly zooms and drifts from one spot toward another. */
@Composable
private fun KenBurns(item: MediaItem, seed: Int, enabled: Boolean, durationMs: Int) {
    val r = remember(item.key, seed) { Random(seed * 7919 + item.key.hashCode()) }
    val from = remember(item.key, seed) { r.nextFloat() to r.nextFloat() }
    val to = remember(item.key, seed) { r.nextFloat() to r.nextFloat() }
    val zoomIn = remember(item.key, seed) { r.nextBoolean() }
    val t = remember(item.key, seed) { Animatable(0f) }
    LaunchedEffect(enabled) {
        if (enabled) t.animateTo(1f, tween(((1f - t.value) * durationMs).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val v = t.value
            val s = if (zoomIn) 1f + 0.22f * v else 1.22f - 0.22f * v
            scaleX = s; scaleY = s
            transformOrigin = TransformOrigin(from.first + (to.first - from.first) * v, from.second + (to.second - from.second) * v)
        },
    ) {
        ThumbImage(item, 1024, Modifier.fillMaxSize(), ContentScale.Crop)
        if (!item.isGif) FullImage(item, Modifier.fillMaxSize(), maxPx = 2200, contentScale = ContentScale.Crop)
    }
}

@Composable
private fun SlideVideo(item: MediaItem, muted: Boolean, paused: Boolean, onEnded: () -> Unit) {
    val ctx = LocalContext.current
    val ended by rememberUpdatedState(onEnded)
    val player = remember(item.key) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
            volume = if (muted) 0f else 1f
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) ended() }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    LaunchedEffect(paused) { player.playWhenReady = !paused }
    VideoSurface(player, Modifier.fillMaxSize(), crop = false, fallback = item)
}
