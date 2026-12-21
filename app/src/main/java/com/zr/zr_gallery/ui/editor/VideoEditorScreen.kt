package com.zr.zr_gallery.ui.editor

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Sd
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.formatDuration
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.EditMath
import com.zr.zr_gallery.model.Geometry
import com.zr.zr_gallery.model.SpeedRamp
import com.zr.zr_gallery.model.TextItem
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.adjustments
import com.zr.zr_gallery.model.fadeAt
import com.zr.zr_gallery.model.filterPresets
import com.zr.zr_gallery.model.speedRampById
import com.zr.zr_gallery.model.speedRamps
import com.zr.zr_gallery.model.videoEffects
import com.zr.zr_gallery.model.videoFxById
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.pickSong
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Undo and redo for video edits. */
private class VideoHistory {
    val docs = androidx.compose.runtime.mutableStateListOf(VideoDoc())
    var index by androidx.compose.runtime.mutableIntStateOf(0)
    val doc: VideoDoc get() = docs[index]
    val canUndo get() = index > 0
    val canRedo get() = index < docs.lastIndex
    fun commit(d: VideoDoc) {
        if (d == doc) return
        while (docs.lastIndex > index) docs.removeAt(docs.lastIndex)
        docs.add(d)
        if (docs.size > 60) docs.removeAt(0)
        index = docs.lastIndex
    }
}

private val videoTools = listOf(
    ToolDef("trim", "Trim", Icons.Rounded.ContentCut),
    ToolDef("crop", "Crop", Icons.Rounded.Crop),
    ToolDef("adjust", "Adjust", Icons.Rounded.Tune),
    ToolDef("looks", "Looks", Icons.Rounded.AutoAwesome),
    ToolDef("effects", "Effects", Icons.Rounded.AutoFixHigh),
    ToolDef("speed", "Speed", Icons.Rounded.Speed),
    ToolDef("sound", "Sound", Icons.Rounded.VolumeUp),
    ToolDef("quality", "Quality", Icons.Rounded.HighQuality),
    ToolDef("text", "Text", Icons.Rounded.TextFields),
)

private val videoAspects = listOf(
    "Free" to 0f, "Original" to -1f, "Square" to 1f, "9:16" to 9f / 16f, "16:9" to 16f / 9f, "4:5" to 0.8f, "3:4" to 0.75f, "4:3" to 4f / 3f,
)

private val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)

/**
 * The video editor: trim, crop and turn, adjust colour, looks, moving
 * effects and fades, speed, sound and music, and text. Saved with Media3 Transformer as an H.264 MP4, as a copy
 * unless you choose to replace the original.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoEditorScreen(item: MediaItem) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val history = remember { VideoHistory() }
    var live by remember { mutableStateOf<VideoDoc?>(null) }
    val doc = live ?: history.doc
    fun edit(d: VideoDoc) { live = d }
    fun done() { live?.let { history.commit(it) }; live = null }
    fun set(d: VideoDoc) { live = null; history.commit(d) }

    var tool by remember { mutableStateOf("trim") }
    var tuneKey by remember { mutableStateOf("exposure") }
    var selectedText by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(1L)) }
    var videoSize by remember { mutableStateOf(IntSize(item.shownWidth.coerceAtLeast(1), item.shownHeight.coerceAtLeast(1))) }
    var frames by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onVideoSizeChanged(v: VideoSize) {
                if (v.width > 0 && v.height > 0) videoSize = IntSize((v.width * v.pixelWidthHeightRatio).roundToInt(), v.height)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && player.duration > 0) duration = player.duration
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    // The song that plays along, kept in step with the picture.
    val song = remember(doc.musicId) {
        if (doc.musicId < 0) null else ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(songUri(doc.musicId)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }
    DisposableEffect(song) { onDispose { song?.release() } }

    // Keep playback inside the trimmed part, at the chosen speed and volume.
    val docNow by rememberUpdatedState(doc)
    val songNow by rememberUpdatedState(song)
    LaunchedEffect(player) {
        while (true) {
            val d = docNow
            val end = if (d.trimEnd > 0) d.trimEnd else duration
            val p = player.currentPosition
            if (p >= end - 30 || p < d.trimStart - 200) player.seekTo(d.trimStart)
            position = player.currentPosition
            val speed = speedRampById(d.ramp)?.at((position - d.trimStart).toFloat() / keptLength(d, duration)) ?: d.speed
            if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
            val at = playedAt(d, position, duration)
            val fade = fadeAt(at, playLength(d, duration), d.fadeIn, d.fadeOut)
            player.volume = if (d.mute) 0f else d.volume.coerceAtMost(1f) * fade
            val s = songNow
            if (s != null) {
                s.volume = d.musicVolume.coerceAtMost(1f) * fade
                s.playWhenReady = player.isPlaying
                if (s.duration > 0) {
                    val want = at % s.duration
                    // Small slips are left alone: jumping would be heard, they would not.
                    if (abs(want - s.currentPosition) in 350..(s.duration - 350)) s.seekTo(want)
                }
            }
            delay(40)
        }
    }
    // Moving effects and fades, worked out for every frame drawn.
    var fxMs by remember { mutableLongStateOf(0L) }
    var texture by remember { mutableStateOf<TextureView?>(null) }
    val fx = videoFxById(doc.fx)
    val fades = doc.fadeIn > 0 || doc.fadeOut > 0
    LaunchedEffect(doc.fx, fades, doc.tone, texture) {
        if (fx == null && !fades) return@LaunchedEffect
        val base = ColorMath.matrix(doc.tone)
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            fxMs = playedAt(docNow, player.currentPosition, duration)
            fx?.colour?.let { c ->
                texture?.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(ColorMath.concat(c(fxMs / 1000f), base))) })
            }
        }
    }

    // Film strip for trimming.
    LaunchedEffect(item.key) {
        frames = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, item.uri)
                val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: item.durationMs
                val n = 10
                (0 until n).mapNotNull { i ->
                    val t = (dur * 1000L * (i + 0.5) / n).toLong()
                    r.getScaledFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)?.asImageBitmap()
                }
            } catch (_: Exception) {
                emptyList()
            } finally {
                try { r.release() } catch (_: Exception) {}
            }
        }
    }

    androidx.activity.compose.BackHandler(enabled = true) {
        scope.launch { if (history.doc.isUnchanged || overlays.confirm("Leave without saving?", "Your changes to this video will be lost.", "Leave")) nav.pop() }
    }

    val (ow, oh) = orientedSize(doc, videoSize.width, videoSize.height)
    val cropping = tool == "crop"
    val region = if (cropping) Crop() else doc.crop
    val pad = with(density) { (if (cropping) 20.dp else 4.dp).toPx() }
    val vmap = ViewMap(ow.toFloat(), oh.toFloat(), region, box.width.toFloat(), box.height.toFloat(), pad)
    val mapNow by rememberUpdatedState(vmap)

    fun save() {
        scope.launch {
            val choice = askSaveChoice(
                overlays, item, item.mime == "video/mp4",
                replaceNote = if (item.mime == "video/mp4") null else "Only for MP4 videos. An MP4 copy is saved instead.",
            ) ?: return@launch
            player.pause()
            busy = "Saving video… 0%"
            val out = File(ctx.cacheDir, "video_edit.mp4")
            try {
                val err = exportVideo(ctx, item.uri, videoSize.width, videoSize.height, duration, history.doc, out) { p -> busy = "Saving video… $p%" }
                if (err != null) {
                    overlays.toast("Could not save the video ($err)")
                    return@launch
                }
                busy = "Saving video… 100%"
                val ok = when (choice) {
                    SaveChoice.Copy -> app.files.saveEditedCopy(out, editedName(item, "mp4"), "video/mp4", copyFolder(item), item.takenMs, video = true) != null
                    SaveChoice.Replace -> app.files.replaceWith(item, out)
                }
                if (ok) {
                    overlays.toast(if (choice == SaveChoice.Copy) "Saved a copy in ${folderLabel(item)}" else "Original replaced")
                    nav.pop()
                } else overlays.toast(if (choice == SaveChoice.Replace) "The original was not changed" else "Could not save the video")
            } catch (_: Exception) {
                overlays.toast("Could not save the video")
            } finally {
                out.delete()
                busy = null
            }
        }
    }

    EditorScaffold(
        title = "Edit video",
        canUndo = history.canUndo && live == null,
        canRedo = history.canRedo && live == null,
        onUndo = { if (history.canUndo) history.index-- ; selectedText = null },
        onRedo = { if (history.canRedo) history.index++ },
        canReset = !doc.isUnchanged && live == null,
        onResetAll = { set(VideoDoc()); selectedText = null; player.seekTo(0) },
        onBack = { scope.launch { if (history.doc.isUnchanged || overlays.confirm("Leave without saving?", "Your changes to this video will be lost.", "Leave")) nav.pop() } },
        onCompare = null,
        onSave = { save() },
        canSave = !history.doc.isUnchanged && busy == null,
        busy = busy,
        tools = videoTools,
        tool = tool,
        onTool = { tool = it; if (it != "text") selectedText = null },
        preview = {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).onSizeChanged { box = it }
                        .pointerInput(tool) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val start = docNow
                                val m = mapNow
                                var handle = -1
                                var textId: Long? = null
                                // Words are placed on the cropped picture: parts of the region.
                                fun toFrame(p: Offset): Offset {
                                    val c = m.toCanvas(p)
                                    return Offset((c.x / m.cw - start.crop.l) / start.crop.w, (c.y / m.ch - start.crop.t) / start.crop.h)
                                }
                                when (tool) {
                                    "crop" -> handle = pickCropHandle(start.crop, m, down.position, 28.dp.toPx())
                                    "text" -> {
                                        val f = toFrame(down.position)
                                        val fw = start.crop.w * m.cw; val fh = start.crop.h * m.ch
                                        textId = start.texts.lastOrNull { hitVideoText(it, f, fw, fh) }?.id
                                        selectedText = textId
                                    }
                                }
                                var total = Offset.Zero
                                var moved = false
                                var multi = false
                                while (true) {
                                    val e = awaitPointerEvent()
                                    val pressed = e.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2 && textId != null) {
                                        multi = true
                                        val z = e.calculateZoom(); val r = e.calculateRotation(); val p = e.calculatePan()
                                        val cur = live ?: start
                                        val fw = start.crop.w * m.cw * m.s; val fh = start.crop.h * m.ch * m.s
                                        edit(cur.copy(texts = cur.texts.map {
                                            if (it.id != textId) it else it.copy(
                                                size = (it.size * z).coerceIn(0.015f, 0.4f), rotation = it.rotation + r,
                                                x = it.x + p.x / fw, y = it.y + p.y / fh,
                                            )
                                        }))
                                        e.changes.forEach { it.consume() }
                                        continue
                                    }
                                    if (multi) continue
                                    val c0 = pressed.first()
                                    total += c0.positionChange()
                                    if (total.getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (!moved) continue
                                    c0.consume()
                                    when (tool) {
                                        "crop" -> if (handle >= 0) {
                                            val g = Geometry(crop = start.crop, aspect = start.aspect)
                                            edit(start.copy(crop = dragCrop(g, handle, total.x / (m.s * m.cw), total.y / (m.s * m.ch), m.cw, m.ch)))
                                        }
                                        "text" -> if (textId != null) {
                                            val fw = start.crop.w * m.cw * m.s; val fh = start.crop.h * m.ch * m.s
                                            edit(start.copy(texts = start.texts.map { if (it.id != textId) it else it.copy(x = it.x + total.x / fw, y = it.y + total.y / fh) }))
                                        }
                                    }
                                }
                                if (!moved && !multi && tool != "crop" && tool != "text") {
                                    if (player.isPlaying) player.pause() else player.play()
                                }
                                done()
                            }
                        },
                ) {
                    val m = vmap
                    val (flipX, flipY) = preTurnFlips(doc)
                    val colour = remember(doc.tone) {
                        if (doc.tone == Tone()) null else Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(ColorMath.matrix(doc.tone))) }
                    }
                    val vw = videoSize.width.toFloat(); val vh = videoSize.height.toFloat()
                    // The turned, flipped video, placed so the region fills the frame.
                    val regionW = m.region.w * m.cw * m.s; val regionH = m.region.h * m.ch * m.s
                    Box(
                        Modifier.offset { IntOffset(m.ox.roundToInt(), m.oy.roundToInt()) }
                            .size(with(density) { regionW.toDp() }, with(density) { regionH.toDp() })
                            .clipToBounds(),
                    ) {
                        val cx = (m.cw / 2f - m.region.l * m.cw) * m.s
                        val cy = (m.ch / 2f - m.region.t * m.ch) * m.s
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                val move = if (cropping) null else fx?.move?.invoke(fxMs / 1000f, fxMs.toFloat() / playLength(doc, duration))
                                if (move != null) {
                                    scaleX = move.scale; scaleY = move.scale
                                    translationX = move.dx * size.width; translationY = move.dy * size.height
                                    rotationZ = move.turn
                                }
                            },
                        ) {
                            AndroidView(
                                factory = { c -> TextureView(c).also { player.setVideoTextureView(it); texture = it } },
                                // A colour effect sets its own paint, frame by frame.
                                update = { if (fx?.colour == null) it.setLayerPaint(colour) },
                                onRelease = { player.clearVideoTextureView(it); texture = null },
                                modifier = Modifier
                                    .layout { measurable, constraints ->
                                        // Bigger than the frame when cropped; the frame clips it.
                                        val w = (vw * m.s).roundToInt().coerceAtLeast(1)
                                        val h = (vh * m.s).roundToInt().coerceAtLeast(1)
                                        val p = measurable.measure(Constraints.fixed(w, h))
                                        layout(constraints.maxWidth, constraints.maxHeight) {
                                            p.place((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt())
                                        }
                                    }
                                    .graphicsLayer {
                                        rotationZ = (doc.rot90 % 4) * 90f
                                        scaleX = if (flipX) -1f else 1f
                                        scaleY = if (flipY) -1f else 1f
                                    },
                            )
                        }
                        // Words, drawn on the cropped picture.
                        if (!cropping && doc.texts.isNotEmpty()) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawIntoCanvas { cc -> for (t in doc.texts) EditRender.drawText(cc.nativeCanvas, t, size.width, size.height) }
                                val t = doc.texts.firstOrNull { it.id == selectedText }
                                if (t != null && tool == "text") {
                                    val r = EditRender.textBox(t, size.width, size.height)
                                    withTransform({ translate(t.x * size.width, t.y * size.height); rotate(t.rotation, Offset.Zero) }) {
                                        drawRect(Color.White, Offset(r.left, r.top), Size(r.width(), r.height()),
                                            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))))
                                    }
                                }
                            }
                        }
                    }
                    if (fades && !cropping) Canvas(Modifier.fillMaxSize()) {
                        val v = fadeAt(fxMs, playLength(doc, duration), doc.fadeIn, doc.fadeOut)
                        if (v < 1f) drawRect(Color.Black.copy(alpha = 1f - v), Offset(m.ox, m.oy), Size(regionW, regionH))
                    }
                    if (cropping) {
                        Canvas(Modifier.fillMaxSize()) {
                            val c = doc.crop
                            val tl = m.toView(c.l * m.cw, c.t * m.ch)
                            val br = m.toView(c.r * m.cw, c.b * m.ch)
                            val a0 = m.toView(0f, 0f); val a1 = m.toView(m.cw, m.ch)
                            val shade = Color.Black.copy(alpha = 0.55f)
                            drawRect(shade, a0, Size(a1.x - a0.x, tl.y - a0.y))
                            drawRect(shade, Offset(a0.x, br.y), Size(a1.x - a0.x, a1.y - br.y))
                            drawRect(shade, Offset(a0.x, tl.y), Size(tl.x - a0.x, br.y - tl.y))
                            drawRect(shade, Offset(br.x, tl.y), Size(a1.x - br.x, br.y - tl.y))
                            val w = br.x - tl.x; val h = br.y - tl.y
                            drawRect(Color.White, tl, Size(w, h), style = Stroke(1.5.dp.toPx()))
                            for (i in 1 until 3) {
                                drawLine(Color.White.copy(alpha = 0.45f), Offset(tl.x + w * i / 3, tl.y), Offset(tl.x + w * i / 3, br.y), 1.dp.toPx())
                                drawLine(Color.White.copy(alpha = 0.45f), Offset(tl.x, tl.y + h * i / 3), Offset(br.x, tl.y + h * i / 3), 1.dp.toPx())
                            }
                            val l = 18.dp.toPx(); val sw = 4.dp.toPx()
                            for (p in listOf(tl, Offset(br.x, tl.y), br, Offset(tl.x, br.y))) {
                                val sx = if (p.x == tl.x) 1f else -1f; val sy = if (p.y == tl.y) 1f else -1f
                                drawLine(Color.White, p, p + Offset(l * sx, 0f), sw)
                                drawLine(Color.White, p, p + Offset(0f, l * sy), sw)
                            }
                        }
                    }
                    if (!playing && !cropping && tool != "text") {
                        Box(Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TrimBar(
                    frames, duration, doc, position,
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                    playing = playing,
                    onSeek = { player.seekTo(it) },
                    onTrim = { s, e -> edit(doc.copy(trimStart = s, trimEnd = e)); player.seekTo(s) },
                    onTrimDone = { done() },
                    showHandles = tool == "trim",
                )
            }
        },
    ) {
        when (tool) {
            "trim" -> {
                val end = if (doc.trimEnd > 0) doc.trimEnd else duration
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Timer, null, tint = Ink.muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(formatDuration(playLength(doc, duration)), color = Ink.onGlass, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text("${formatDuration(doc.trimStart)} – ${formatDuration(end)}", color = Ink.muted, fontSize = 12.5.sp)
                }
                TileRow {
                    IconTile(Icons.Rounded.FirstPage, "Start here", false) { set(doc.copy(trimStart = position.coerceAtMost(end - 500).coerceAtLeast(0))) }
                    IconTile(Icons.Rounded.LastPage, "End here", false) { set(doc.copy(trimEnd = position.coerceAtLeast(doc.trimStart + 500))) }
                    IconTile(Icons.Rounded.RestartAlt, "Reset", false, enabled = doc.trimStart > 0 || doc.trimEnd > 0) { set(doc.copy(trimStart = 0, trimEnd = -1)) }
                }
            }
            "crop" -> {
                TileRow {
                    for ((label, a) in videoAspects) {
                        val ratio = if (a < 0f) ow.toFloat() / oh else a
                        GraphicTile(label, doc.aspect == a, onClick = {
                            set(doc.copy(aspect = a, crop = if (a == 0f) doc.crop else EditMath.cropForAspect(ratio, ow.toFloat(), oh.toFloat(), doc.crop)))
                        }) { AspectShape(ratio, doc.aspect == a) }
                    }
                }
                TileRow {
                    IconTile(Icons.Rounded.Rotate90DegreesCw, "Turn", false) {
                        val c = doc.crop
                        set(doc.copy(rot90 = (doc.rot90 + 1) % 4, crop = Crop(1f - c.b, c.l, 1f - c.t, c.r), aspect = if (doc.aspect > 0f) 1f / doc.aspect else doc.aspect))
                    }
                    IconTile(Icons.Rounded.Flip, "Mirror", doc.flipH) { set(doc.copy(flipH = !doc.flipH)) }
                    IconTile(Icons.Rounded.Flip, "Upside", doc.flipV, iconRotation = 90f) { set(doc.copy(flipV = !doc.flipV)) }
                    IconTile(Icons.Rounded.RestartAlt, "Reset", false, enabled = doc.crop != Crop() || doc.rot90 != 0 || doc.flipH || doc.flipV) {
                        set(doc.copy(crop = Crop(), aspect = 0f, rot90 = 0, flipH = false, flipV = false))
                    }
                }
            }
            "adjust" -> {
                val list = adjustments.filter { it.videoToo }
                TileRow {
                    for (a in list) IconTile(adjustIcon(a.key), a.label, tuneKey == a.key, changed = doc.tone.get(a.key) != 0f) { tuneKey = a.key }
                }
                val adj = list.firstOrNull { it.key == tuneKey } ?: list.first()
                val v = doc.tone.get(adj.key)
                EditSlider(adj.label, signed(v * 100), v, -1f..1f,
                    { edit(doc.copy(tone = doc.tone.with(adj.key, it))) }, { done() }, { set(doc.copy(tone = doc.tone.with(adj.key, 0f))) }, adjustIcon(adj.key))
            }
            "looks" -> {
                val still = frames.getOrNull(frames.size / 2)
                TileRow {
                    val ids = listOf("none") + filterPresets.map { it.id }
                    val names = listOf("Original") + filterPresets.map { it.name }
                    ids.forEachIndexed { i, id ->
                        val on = doc.tone.filter == id
                        Column(
                            Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable { set(doc.copy(tone = doc.tone.copy(filter = id, filterAmount = 1f))) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier.size(68.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))
                                    .border(if (on) 2.5.dp else 0.dp, if (on) Ink.accent else Color.Transparent, RoundedCornerShape(16.dp)),
                            ) {
                                if (still != null) Image(
                                    still, names[i], Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                                    colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                        androidx.compose.ui.graphics.ColorMatrix(ColorMath.matrix(Tone(filter = id))),
                                    ),
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(names[i], color = if (on) Ink.accent else Ink.muted, fontSize = 10.5.sp, maxLines = 1)
                        }
                    }
                }
                if (doc.tone.filter != "none") EditSlider("Strength", "${(doc.tone.filterAmount * 100).roundToInt()}%", doc.tone.filterAmount, 0f..1f,
                    { edit(doc.copy(tone = doc.tone.copy(filterAmount = it))) }, { done() }, icon = Icons.Rounded.Opacity)
            }
            "effects" -> {
                TileRow {
                    IconTile(Icons.Rounded.Block, "None", doc.fx == "") { set(doc.copy(fx = "")) }
                    for (e in videoEffects) IconTile(fxIcon(e.id), e.name, doc.fx == e.id) { set(doc.copy(fx = e.id)) }
                }
                EditSlider("Fade in", fadeText(doc.fadeIn), doc.fadeIn / 1000f, 0f..3f,
                    { edit(doc.copy(fadeIn = (it * 10).roundToInt() * 100)) }, { done() }, { set(doc.copy(fadeIn = 0)) })
                EditSlider("Fade out", fadeText(doc.fadeOut), doc.fadeOut / 1000f, 0f..3f,
                    { edit(doc.copy(fadeOut = (it * 10).roundToInt() * 100)) }, { done() }, { set(doc.copy(fadeOut = 0)) })
            }
            "speed" -> {
                TileRow {
                    for (s in speeds) {
                        val label = if (s == 1f) "1x" else "${s}x".replace(".0x", "x")
                        GraphicTile(if (s < 1f) "Slow" else if (s == 1f) "Normal" else "Fast", doc.ramp == "" && doc.speed == s, onClick = { set(doc.copy(speed = s, ramp = "")) }) {
                            Text(label, color = if (doc.ramp == "" && doc.speed == s) Ink.accent else Ink.onGlass, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                }
                Text("Speed that changes", color = Ink.muted, fontSize = 12.sp)
                TileRow {
                    for (r in speedRamps) {
                        val on = doc.ramp == r.id
                        GraphicTile(r.name, on, onClick = { set(doc.copy(ramp = if (on) "" else r.id, speed = 1f)) }) { RampShape(r, if (on) Ink.accent else Ink.onGlass) }
                    }
                }
            }
            "sound" -> {
                val hasSong = doc.musicId >= 0
                TileRow {
                    IconTile(Icons.Rounded.VolumeUp, "Sound on", !doc.mute) { set(doc.copy(mute = false)) }
                    IconTile(Icons.Rounded.VolumeOff, "Mute", doc.mute) { set(doc.copy(mute = true)) }
                    TileGap()
                    IconTile(Icons.Rounded.MusicNote, if (hasSong) "Change" else "Add music", hasSong) {
                        scope.launch {
                            val s = pickSong(overlays, "Background music") ?: return@launch
                            set(history.doc.copy(musicId = s.first, musicName = s.second))
                        }
                    }
                    if (hasSong) IconTile(Icons.Rounded.Delete, "No music", false) { set(doc.copy(musicId = -1, musicName = "")) }
                }
                if (!doc.mute) EditSlider("Volume", "${(doc.volume * 100).roundToInt()}%", doc.volume, 0f..2f,
                    { edit(doc.copy(volume = it)) }, { done() }, { set(doc.copy(volume = 1f)) }, Icons.Rounded.VolumeUp)
                if (hasSong) {
                    EditSlider("Music volume", "${(doc.musicVolume * 100).roundToInt()}%", doc.musicVolume, 0f..1f,
                        { edit(doc.copy(musicVolume = it)) }, { done() }, { set(doc.copy(musicVolume = 0.7f)) }, Icons.Rounded.MusicNote)
                    Hint(doc.musicName)
                }
            }
            "quality" -> {
                TileRow {
                    IconTile(Icons.Rounded.HighQuality, "Original", doc.shortSide == 0) { set(doc.copy(shortSide = 0)) }
                    IconTile(Icons.Rounded.Hd, "1080p", doc.shortSide == 1080) { set(doc.copy(shortSide = 1080)) }
                    IconTile(Icons.Rounded.Sd, "720p", doc.shortSide == 720) { set(doc.copy(shortSide = 720)) }
                }
                val (sw, sh) = videoOutputSize(doc, videoSize.width, videoSize.height)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AspectRatio, null, tint = Ink.muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("$sw × $sh", color = Ink.onGlass, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
            }
            else -> {
                val t = doc.texts.firstOrNull { it.id == selectedText }
                TileRow {
                    IconTile(Icons.Rounded.Add, "Add", false) {
                        scope.launch {
                            val text = overlays.askName("Add text", action = "Add", hint = "Your text") ?: return@launch
                            val n = TextItem(System.nanoTime(), text, y = 0.8f)
                            set(history.doc.copy(texts = history.doc.texts + n))
                            selectedText = n.id
                        }
                    }
                    IconTile(Icons.Rounded.Edit, "Words", false, enabled = t != null) {
                        val tt = t ?: return@IconTile
                        scope.launch {
                            val text = overlays.askName("Change text", tt.text, "Save", "Your text") ?: return@launch
                            set(history.doc.copy(texts = history.doc.texts.map { if (it.id == tt.id) it.copy(text = text) else it }))
                        }
                    }
                    IconTile(Icons.Rounded.FormatBold, "Bold", t?.bold == true, enabled = t != null) {
                        val tt = t ?: return@IconTile
                        set(doc.copy(texts = doc.texts.map { if (it.id == tt.id) it.copy(bold = !it.bold) else it }))
                    }
                    IconTile(Icons.Rounded.Delete, "Delete", false, enabled = t != null) {
                        val tt = t ?: return@IconTile
                        set(doc.copy(texts = doc.texts.filter { it.id != tt.id })); selectedText = null
                    }
                    if (t != null) {
                        TileGap()
                        listOf("Plain", "Shadow", "Box", "Outline").forEachIndexed { i, label ->
                            IconTile(Icons.Rounded.TextFields, label, t.style == i) {
                                set(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(style = i) else it }))
                            }
                        }
                    }
                }
                if (t != null) {
                    Swatches(penColors, t.color) { c -> set(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(color = c) else it })) }
                    EditSlider("Size", "${(t.size * 1000).roundToInt()}", t.size, 0.015f..0.3f,
                        { v -> edit(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(size = v) else it })) }, { done() }, icon = Icons.Rounded.FormatSize)
                }
            }
        }
    }
}

private fun fadeText(ms: Int) = if (ms == 0) "Off" else "%.1f s".format(ms / 1000f)

private fun fxIcon(id: String) = when (id) {
    "zoomin" -> Icons.Rounded.ZoomIn
    "zoomout" -> Icons.Rounded.ZoomOut
    "pulse" -> Icons.Rounded.FavoriteBorder
    "shake" -> Icons.Rounded.Vibration
    "sway" -> Icons.Rounded.Waves
    "handheld" -> Icons.Rounded.Videocam
    "disco" -> Icons.Rounded.Palette
    "film" -> Icons.Rounded.Theaters
    else -> Icons.Rounded.FlashOn
}

/** A little line that is high where the video plays fast. */
@Composable
private fun RampShape(r: SpeedRamp, color: Color) {
    Canvas(Modifier.size(34.dp, 24.dp)) {
        val path = androidx.compose.ui.graphics.Path()
        val top = r.steps.max()
        r.steps.forEachIndexed { i, s ->
            val x = size.width * (i + 0.5f) / r.steps.size; val y = size.height * (1f - 0.9f * s / top)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
    }
}

/** The film strip with trim handles and a play button. */
@Composable
private fun TrimBar(
    frames: List<ImageBitmap>,
    duration: Long,
    doc: VideoDoc,
    position: Long,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onTrim: (Long, Long) -> Unit,
    onTrimDone: () -> Unit,
    showHandles: Boolean,
) {
    val accent = Ink.accent
    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White) }
        Spacer(Modifier.width(8.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))) {
            val wPx = constraints.maxWidth.toFloat()
            val end = if (doc.trimEnd > 0) doc.trimEnd else duration
            val docNow by rememberUpdatedState(doc)
            Row(Modifier.fillMaxSize()) {
                for (f in frames) Image(f, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                if (frames.isEmpty()) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f)))
            }
            Canvas(
                Modifier.fillMaxSize().pointerInput(duration, showHandles) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val d = docNow
                        val e0 = if (d.trimEnd > 0) d.trimEnd else duration
                        val sx = d.trimStart.toFloat() / duration * wPx
                        val ex = e0.toFloat() / duration * wPx
                        val reach = 28.dp.toPx()
                        val which = when {
                            !showHandles -> 0
                            abs(down.position.x - sx) <= reach && abs(down.position.x - sx) <= abs(down.position.x - ex) -> 1
                            abs(down.position.x - ex) <= reach -> 2
                            else -> 0
                        }
                        fun at(x: Float) = (x / wPx * duration).toLong().coerceIn(0, duration)
                        if (which == 0) onSeek(at(down.position.x))
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.pressed } ?: break
                            c.consume()
                            val t = at(c.position.x)
                            when (which) {
                                1 -> onTrim(t.coerceAtMost(e0 - 500).coerceAtLeast(0), d.trimEnd)
                                2 -> onTrim(d.trimStart, t.coerceAtLeast(d.trimStart + 500).coerceAtMost(duration))
                                else -> onSeek(t)
                            }
                        }
                        if (which != 0) onTrimDone()
                    }
                },
            ) {
                val sx = doc.trimStart.toFloat() / duration * size.width
                val ex = end.toFloat() / duration * size.width
                val shade = Color.Black.copy(alpha = 0.6f)
                drawRect(shade, Offset.Zero, Size(sx, size.height))
                drawRect(shade, Offset(ex, 0f), Size(size.width - ex, size.height))
                drawRect(accent, Offset(sx, 0f), Size(ex - sx, size.height), style = Stroke(3.dp.toPx()))
                if (showHandles) {
                    val hw = 10.dp.toPx()
                    drawRect(accent, Offset(sx, 0f), Size(hw, size.height))
                    drawRect(accent, Offset(ex - hw, 0f), Size(hw, size.height))
                    drawLine(Color.White, Offset(sx + hw / 2, size.height * 0.35f), Offset(sx + hw / 2, size.height * 0.65f), 2.dp.toPx())
                    drawLine(Color.White, Offset(ex - hw / 2, size.height * 0.35f), Offset(ex - hw / 2, size.height * 0.65f), 2.dp.toPx())
                }
                val px = position.toFloat() / duration * size.width
                drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2.5.dp.toPx())
            }
        }
    }
}

/** True when frame point [f] (parts of the cropped picture) lands on [t]. */
private fun hitVideoText(t: TextItem, f: Offset, fw: Float, fh: Float): Boolean {
    val r = EditRender.textBox(t, fw, fh)
    val dx = (f.x - t.x) * fw; val dy = (f.y - t.y) * fh
    val a = Math.toRadians(-t.rotation.toDouble())
    val x = (dx * cos(a) - dy * sin(a)).toFloat()
    val y = (dx * sin(a) + dy * cos(a)).toFloat()
    val slack = max(fw, fh) * 0.02f
    return x >= r.left - slack && x <= r.right + slack && y >= r.top - slack && y <= r.bottom + slack
}
