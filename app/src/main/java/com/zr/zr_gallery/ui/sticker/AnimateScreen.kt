package com.zr.zr_gallery.ui.sticker

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Lens
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.formatSize
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.editor.IconTile
import com.zr.zr_gallery.ui.editor.Pill
import com.zr.zr_gallery.ui.editor.PillRow
import com.zr.zr_gallery.ui.editor.TileRow
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val shapes = listOf(
    Triple("whole", "Whole", Icons.Rounded.Fullscreen), Triple("square", "Square", Icons.Rounded.CropSquare),
    Triple("round", "Rounded", Icons.Rounded.RoundedCorner), Triple("circle", "Circle", Icons.Rounded.Lens),
    Triple("cutout", "Cut-out", Icons.Rounded.PersonOutline),
)

/** Makes an animated WhatsApp sticker or a GIF from a video, a GIF or several photos, with a live preview. */
@Composable
fun AnimateScreen(route: Route.Animate) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val video = route.items.firstOrNull()?.takeIf { it.isVideo }
    val gif = route.items.singleOrNull()?.takeIf { it.isGif }
    val photos = if (video == null && gif == null) route.items.filter { !it.isVideo } else emptyList()
    val length = (video?.durationMs ?: 0L).coerceAtLeast(500L)
    var range by remember { mutableStateOf(0f..minOf(length, 3000L).toFloat()) }
    var cut by remember { mutableStateOf(range) }
    var fps by remember { mutableStateOf(12) }
    var each by remember { mutableStateOf(400) }
    var look by remember { mutableStateOf(AnimateLook()) }
    var raw by remember { mutableStateOf<List<RawFrame>>(emptyList()) }
    var busy by remember { mutableStateOf<String?>("Getting the pictures…") }
    var saving by remember { mutableStateOf(false) }
    var masksReady by remember { mutableStateOf(false) }

    // Take the pictures out of the video or GIF again when the part or smoothness changes.
    LaunchedEffect(cut, fps, each) {
        delay(250)
        busy = "Getting the pictures…"
        masksReady = false
        val report: (Float) -> Unit = { busy = "Getting the pictures… ${(it * 100).toInt()}%" }
        try {
            raw = when {
                video != null -> AnimateMaker.fromVideo(ctx, video, cut.start.toLong(), cut.endInclusive.toLong(), fps, report)
                gif != null -> AnimateMaker.fromGif(ctx, gif, fps, report)
                else -> AnimateMaker.fromPhotos(ctx, photos, each, report)
            }
            if (raw.isEmpty()) overlays.toast("This file can't be read")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            raw = emptyList()
            overlays.toast("This file can't be read")
        }
        busy = null
    }
    // The cut-out needs a look at every picture, so it only runs when chosen.
    LaunchedEffect(look.shape, raw) {
        if (look.shape != "cutout" || raw.isEmpty() || masksReady) return@LaunchedEffect
        val frames = raw
        busy = "Finding the subject…"
        val ok = withContext(Dispatchers.Default) {
            Segmenter.foregrounds(ctx, frames.map { it.bitmap }, { busy = it }) { i, mask -> frames[i].mask = mask }
                .also { AnimateMaker.fillGaps(frames) } && frames.any { it.mask != null }
        }
        busy = null
        if (ok) masksReady = true else {
            look = look.copy(shape = "whole")
            overlays.toast("No clear subject found, or the cut-out isn't ready yet")
        }
    }

    // Preview: every picture drawn once at a small size, then played in a loop.
    var shown by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var plan by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    LaunchedEffect(raw, look, masksReady) {
        if (raw.isEmpty() || (look.shape == "cutout" && !masksReady)) return@LaunchedEffect
        delay(60)
        val frames = raw
        shown = withContext(Dispatchers.Default) { frames.map { AnimateMaker.compose(it, look, 320, 320, 5).asImageBitmap() } }
        plan = AnimateMaker.timeline(frames, look)
    }
    var at by remember { mutableStateOf(0) }
    LaunchedEffect(plan, shown) {
        var i = 0
        while (plan.isNotEmpty()) {
            val (pic, ms) = plan[i % plan.size]
            at = pic
            delay(ms.toLong())
            i++
        }
    }

    val ready = raw.size >= 2 && busy == null && !saving && (look.shape != "cutout" || masksReady)

    fun saveSticker() = scope.launch {
        saving = true
        try {
            busy = "Making the sticker…"
            val frames = raw; val l = look
            val bytes = AnimateMaker.sticker(frames, l) { busy = "Making the sticker… ${(it * 100).toInt()}%" }
            val still = withContext(Dispatchers.Default) { AnimateMaker.poster(frames, l) }
            app.stickers.addAnimated(bytes, still, l.caption.ifBlank { "Animated sticker" }, AnimateMaker.SIZE, AnimateMaker.SIZE)
            busy = null
            val n = app.stickers.library.count { it.animated }
            val need = com.zr.zr_gallery.data.WhatsAppStickers.MIN - n
            if (need > 0) {
                overlays.inform("Sticker saved", "${formatSize(bytes.size.toLong())}, in your sticker library. WhatsApp takes packs of 3 or more, so make $need more to send them.")
                nav.pop()
            } else if (overlays.confirm("Sticker saved", "Send your animated stickers to WhatsApp now?", "Send", danger = false)) {
                addStickersToWhatsApp(ctx, overlays, animated = true)
                nav.pop()
            } else nav.pop()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            overlays.inform("Couldn't make the sticker", "Try a shorter part or a simpler shape.")
        } finally {
            busy = null; saving = false
        }
    }

    fun saveGif() = scope.launch {
        saving = true
        val file = File(ctx.cacheDir, "make.gif")
        try {
            busy = "Making the GIF…"
            AnimateMaker.gif(raw, look, 480, file) { busy = "Making the GIF… ${(it * 100).toInt()}%" }
            val ok = app.files.saveEditedCopy(file, "zrGallery_${System.currentTimeMillis()}.gif", "image/gif", "Pictures/zrGallery/GIFs", 0, false)
            overlays.toast(if (ok != null) "GIF saved to Pictures/zrGallery/GIFs (${formatSize(file.length())})" else "Couldn't save the GIF")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            overlays.toast("Couldn't make the GIF")
        } finally {
            file.delete()
            busy = null; saving = false
        }
    }

    val preview: @Composable (Modifier) -> Unit = { mod ->
        Box(mod.aspectRatio(1f).clip(RoundedCornerShape(26.dp)), contentAlignment = Alignment.Center) {
            Checkerboard(Modifier.fillMaxSize(), dark = LocalDark.current)
            shown.getOrNull(at)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            busy?.let {
                Glass(Modifier.padding(20.dp), RoundedCornerShape(20.dp), strong = true) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(it, color = Ink.onGlass, fontSize = 14.sp)
                    }
                }
            }
        }
    }
    val controls: @Composable () -> Unit = {
        Glass(Modifier.fillMaxWidth(), RoundedCornerShape(26.dp), strong = true) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (video != null) Column {
                    Text("Part · %.1f s".format((range.endInclusive - range.start) / 1000), color = Ink.muted, fontSize = 12.sp)
                    RangeSlider(
                        range, { r ->
                            // At most 10 seconds: the end that moved pulls the other one along.
                            val max = AnimateMaker.MAX_MS.toFloat()
                            range = when {
                                r.endInclusive - r.start < 300f -> range
                                r.endInclusive - r.start <= max -> r
                                r.start != range.start -> r.start..(r.start + max)
                                else -> (r.endInclusive - max)..r.endInclusive
                            }
                        },
                        valueRange = 0f..length.toFloat(), onValueChangeFinished = { cut = range }, enabled = !saving,
                    )
                }
                TileRow { shapes.forEach { (id, name, icon) -> IconTile(icon, name, look.shape == id, enabled = !saving) { look = look.copy(shape = id) } } }
                PillRow {
                    if (look.shape == "cutout") Pill("White edge", look.outline) { look = look.copy(outline = !look.outline) }
                    Pill("Back and forth", look.boomerang) { look = look.copy(boomerang = !look.boomerang) }
                    listOf(0.5f to "Slow", 1f to "Normal", 1.5f to "Fast", 2f to "Faster").forEach { (v, n) -> Pill(n, look.speed == v) { look = look.copy(speed = v) } }
                }
                if (photos.isNotEmpty()) PillRow {
                    listOf(150 to "Flicker", 400 to "Quick", 800 to "Calm", 1500 to "Slideshow").forEach { (v, n) -> Pill(n, each == v) { each = v } }
                } else PillRow {
                    listOf(8 to "Small file", 12 to "Smooth", 15 to "Smoothest").forEach { (v, n) -> Pill(n, fps == v) { fps = v } }
                }
                OutlinedTextField(
                    look.caption, { look = look.copy(caption = it.take(40)) }, Modifier.fillMaxWidth(), singleLine = true, enabled = !saving,
                    label = { Text("Caption (optional)") }, shape = RoundedCornerShape(16.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ saveSticker() }, Modifier.weight(1f), enabled = ready) { Icon(Icons.Rounded.EmojiEmotions, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text("Sticker") }
                    FilledTonalButton({ saveGif() }, Modifier.weight(1f), enabled = ready) { Icon(Icons.Rounded.GifBox, null, Modifier.size(19.dp)); Spacer(Modifier.width(7.dp)); Text("GIF") }
                }
                Text(
                    "${plan.size} pictures · %.1f s".format(plan.sumOf { it.second } / 1000f) + " · stickers stay under 500 KB for WhatsApp",
                    color = Ink.muted, fontSize = 12.sp,
                )
            }
        }
    }

    val top = statusTop()
    GlassScreen(bars = {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
            Spacer(Modifier.width(12.dp))
            Text("Animate", color = Ink.onGlass, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = top + 64.dp).navigationBarsPadding().imePadding()) {
            if (maxWidth > maxHeight && maxWidth >= 640.dp) {
                Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { preview(Modifier) }
                    Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(rememberScrollState())) { controls() }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    preview(Modifier.widthIn(max = 420.dp).fillMaxWidth(0.86f))
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.widthIn(max = 640.dp)) { controls() }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

