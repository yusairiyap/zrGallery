package com.zr.zr_gallery.ui.common

import android.content.Context
import android.util.Size
import android.view.TextureView
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zr.zr_gallery.Thumb
import com.zr.zr_gallery.ZrApp
import com.zr.zr_gallery.data.Library
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.formatDuration
import com.zr.zr_gallery.ui.theme.LocalDark
import com.zr.zr_gallery.ui.theme.presetById
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val app: ZrApp get() = ZrApp.instance

@Composable
fun rememberLibrary(): Library {
    val lib by app.repo.library.collectAsState()
    return lib
}

/** What the phone worked out about the photos so far. */
@Composable
fun rememberSmart(): com.zr.zr_gallery.data.SmartIndex {
    val index by app.insights.index.collectAsState()
    return index
}

/** Thumbnail sizes come in a few steps so the cache can reuse them. */
/** The memory cache key a [Thumb] of [item] at [px] is stored under. */
fun thumbKey(item: MediaItem, px: Int) = "thumb:${item.id}:$px:${item.modifiedSec}"

fun thumbSizeFor(px: Int): Int = when {
    px <= 128 -> 128
    px <= 192 -> 192
    px <= 256 -> 256
    px <= 384 -> 384
    px <= 512 -> 512
    px <= 768 -> 768
    px <= 1024 -> 1024
    px <= 1536 -> 1536
    else -> 2048
}

/** A sized MediaStore thumbnail, fast and cached in memory. */
@Composable
fun ThumbImage(
    item: MediaItem,
    px: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val ctx = LocalContext.current
    val request = remember(item.key, px) {
        // Show a smaller copy that is already in memory (from the grid the
        // item was tapped in) while this size loads, so nothing blinks empty.
        val cache = coil.Coil.imageLoader(ctx).memoryCache
        val ready = cache?.get(coil.memory.MemoryCache.Key(thumbKey(item, px))) != null
        val stand = if (ready) null else listOf(2048, 1536, 1024, 768, 512, 384, 256, 192, 128).filter { it != px }
            .map { thumbKey(item, it) }
            .firstOrNull { cache?.get(coil.memory.MemoryCache.Key(it)) != null }
        ImageRequest.Builder(ctx).data(Thumb(item, px))
            .placeholderMemoryCacheKey(stand)
            .crossfade(if (ready || stand != null) 0 else 100)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = item.name,
        contentScale = contentScale,
        modifier = modifier,
    )
}

/** The full picture at about screen size (GIFs play). */
@Composable
fun FullImage(item: MediaItem, modifier: Modifier = Modifier, maxPx: Int = 2560, contentScale: ContentScale = ContentScale.Fit) {
    val ctx = LocalContext.current
    val request = remember(item.key, maxPx) {
        ImageRequest.Builder(ctx)
            .data(item.uri)
            .size(maxPx)
            .placeholderMemoryCacheKey(thumbKey(item, 512))
            .crossfade(false)
            .build()
    }
    AsyncImage(model = request, contentDescription = item.name, contentScale = contentScale, modifier = modifier)
}

private val textShadow = androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset(0f, 1f), 6f)

/** One photo or video in a grid. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AssetTile(
    item: MediaItem,
    px: Int,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selecting: Boolean = false,
    favorite: Boolean = false,
    radius: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
    /** Load the original photo on top of the thumbnail (one per row). */
    full: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val tint by animateFloatAsState(if (selected) 1f else 0f, tween(180), label = "sel")
    val shape = RoundedCornerShape(radius.dp)
    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            // Only when asked for: a click handler here would take the taps
            // that the album grid's own gestures need to open the viewer.
            .then(
                if (onClick != null || onLongClick != null) Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick)
                else Modifier,
            )
            // Same shape as the photo, so no square corner shows behind it.
            .background(if (LocalDark.current) Color(0xFF15141C) else Color(0xFFE6E4EE), shape),
    ) {
        Box(Modifier.fillMaxSize().clip(shape)) {
            ThumbImage(item, thumbSizeFor(px), Modifier.fillMaxSize(), contentScale)
            if (full && !item.isVideo) FullImage(item, Modifier.fillMaxSize(), maxPx = 4096, contentScale = contentScale)
            // Selected: a light wash of the accent colour, no frame.
            if (tint > 0f) Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.28f * tint)))
        }
        if (item.isVideo) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(6.dp)
                    .background(Color(0x8C000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(2.dp))
                Text(formatDuration(item.durationMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (favorite) {
            Icon(
                Icons.Rounded.Favorite, null, tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(15.dp),
            )
        }
        if (selecting) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else Color(0x40000000))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/** A muted looping video, cropped or fitted to its box. */
@Composable
fun LoopingVideo(item: MediaItem, modifier: Modifier = Modifier, crop: Boolean = true) {
    val ctx = LocalContext.current
    val player = remember(item.key) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) player.pause()
            if (e == Lifecycle.Event.ON_RESUME) player.play()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player.release() }
    }
    VideoSurface(player, modifier, crop, fallback = item)
}

/** Draws [player] into a TextureView sized to fit or cover the box. */
@Composable
fun VideoSurface(player: Player, modifier: Modifier = Modifier, crop: Boolean = false, fallback: MediaItem? = null) {
    var video by remember(player) { mutableStateOf(player.videoSize) }
    // Keep the still on top until the first frame is really drawn, so a
    // new video never shows an empty surface for a moment.
    var drawn by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { video = videoSize }
            override fun onRenderedFirstFrame() { drawn = true }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (drawn || fallback == null) 1f else 0.02f, androidx.compose.animation.core.tween(200), label = "frame",
    )
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val vw = video.width * video.pixelWidthHeightRatio
        val vh = video.height.toFloat()
        val bw = constraints.maxWidth.toFloat()
        val bh = constraints.maxHeight.toFloat()
        val ratio = if (vw > 0 && vh > 0) vw / vh else bw / bh.coerceAtLeast(1f)
        val boxRatio = bw / bh.coerceAtLeast(1f)
        val (w, h) = if ((ratio > boxRatio) == crop) bh * ratio to bh else bw to bw / ratio
        val d = LocalDensity.current
        // The still sits under the video until the video has faded in.
        if (shown < 1f && fallback != null) ThumbImage(fallback, 512, Modifier.fillMaxSize(), if (crop) ContentScale.Crop else ContentScale.Fit)
        AndroidView(
            factory = { c -> TextureView(c).also { player.setVideoTextureView(it) } },
            update = { player.setVideoTextureView(it) },
            onRelease = { player.clearVideoTextureView(it) },
            // Fades in over the still once the first frame is drawn, so the
            // switch from thumbnail to video is soft. Never fully clear, so
            // the surface is still created and drawn.
            modifier = with(d) { Modifier.requiredSize(w.toDp(), h.toDp()) }.graphicsLayer { alpha = shown },
        )
    }
}

/** A folder's custom background: a photo, or a muted looping video, with a soft fade for text. */
@Composable
fun FolderBackground(
    assetId: String,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    scrim: Boolean = true,
    /** Draw the photo at its real size (capped so huge photos can't run out of memory). */
    full: Boolean = false,
) {
    val lib = rememberLibrary()
    val item = lib.item(assetId)
    val dark = LocalDark.current
    Box(modifier) {
        if (item != null) {
            if (item.isVideo && animate) LoopingVideo(item, Modifier.fillMaxSize())
            else {
                ThumbImage(item, 512, Modifier.fillMaxSize())
                // The sharp copy loads on top, so the soft one shows until it's ready.
                if (full && !item.isVideo) FullImage(item, Modifier.fillMaxSize(), maxPx = 4096, contentScale = ContentScale.Crop)
            }
        }
        if (scrim) {
            val c = if (dark) Color.Black else Color.White
            val stops = if (dark) listOf(0.15f, 0.45f, 0.82f) else listOf(0.05f, 0.35f, 0.78f)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to c.copy(alpha = stops[0]),
                        0.35f to c.copy(alpha = stops[1]),
                        1f to c.copy(alpha = stops[2]),
                    ),
                ),
            )
        }
    }
}

private val accentCache = HashMap<String, Int?>()

/** The lively colour of a photo, used to tint a folder's buttons. */
@Composable
fun rememberAccent(item: MediaItem?): Color? {
    val ctx = LocalContext.current
    val value by produceState<Int?>(item?.let { accentCache[it.key] }, item?.key) {
        if (item == null) { value = null; return@produceState }
        if (accentCache.containsKey(item.key)) { value = accentCache[item.key]; return@produceState }
        value = withContext(Dispatchers.IO) { paletteColor(ctx, item) }.also { accentCache[item.key] = it }
    }
    return value?.let { Color(it) }
}

private fun paletteColor(ctx: Context, item: MediaItem): Int? = try {
    val bmp = ctx.contentResolver.loadThumbnail(item.uri, Size(160, 160), null)
    val p = Palette.from(bmp).maximumColorCount(16).generate()
    val sw = p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.darkVibrantSwatch ?: p.dominantSwatch
    sw?.rgb
} catch (_: Exception) { null }

/** The app's background: soft gradient with glowing colour blobs, a preset, a plain colour or a photo. */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier, choice: String = app.settings.appBackground) {
    val dark = LocalDark.current
    val scheme = MaterialTheme.colorScheme
    if (choice.startsWith("asset:")) {
        Box(modifier.background(if (dark) Color(0xFF06060A) else Color(0xFFF3F2FA))) {
            FolderBackground(choice.removePrefix("asset:"), Modifier.fillMaxSize(), full = app.settings.hqBackgrounds)
        }
        return
    }
    var base = if (dark) listOf(Color(0xFF0B0A14), Color(0xFF06060A)) else listOf(Color(0xFFF6F3FF), Color(0xFFEEF3FB))
    var glow = 1f
    if (choice.startsWith("grad:")) {
        presetById(choice.removePrefix("grad:"))?.let { base = it.colors(dark); glow = 0.45f }
    } else if (choice.startsWith("color:")) {
        choice.removePrefix("color:").toLongOrNull()?.let {
            val c = Color(it.toInt())
            val soft = if (dark) lerp(c, Color.Black, 0.55f) else lerp(c, Color.White, 0.72f)
            base = listOf(soft, soft); glow = 0f
        }
    }
    val p = scheme.primary; val t = scheme.tertiary; val s = scheme.secondary
    Box(
        modifier.drawBehind {
            drawRect(Brush.linearGradient(base, Offset.Zero, Offset(size.width, size.height)))
            if (glow > 0f) {
                fun blob(ax: Float, ay: Float, color: Color, alpha: Float, sizeDp: Float) {
                    val r = sizeDp.dp.toPx() / 2f * 1.3f
                    val cx = (ax + 1f) / 2f * size.width
                    val cy = (ay + 1f) / 2f * size.height
                    drawCircle(
                        Brush.radialGradient(listOf(color.copy(alpha = alpha * glow), Color.Transparent), Offset(cx, cy), r),
                        r, Offset(cx, cy),
                    )
                }
                blob(-1.1f, -0.9f, p, if (dark) 0.35f else 0.30f, 360f)
                blob(1.2f, -0.2f, t, if (dark) 0.28f else 0.24f, 320f)
                blob(-0.4f, 1.2f, s, if (dark) 0.22f else 0.20f, 380f)
            }
        },
    )
}

/** A grey shimmering placeholder. */
@Composable
fun Shimmer(modifier: Modifier = Modifier) {
    val dark = LocalDark.current
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "sh")
    val x by t.animateFloat(
        -1f, 2f,
        androidx.compose.animation.core.infiniteRepeatable(tween(1300)), label = "x",
    )
    val base = if (dark) Color(0x14FFFFFF) else Color(0x0F000000)
    val hi = if (dark) Color(0x24FFFFFF) else Color(0x1F000000)
    Box(
        modifier.drawBehind {
            drawRect(
                Brush.linearGradient(
                    listOf(base, hi, base),
                    Offset(size.width * (x - 0.5f), 0f), Offset(size.width * (x + 0.5f), size.height),
                ),
            )
        },
    )
}

@Suppress("unused")
private fun Color.argb() = toArgb()
