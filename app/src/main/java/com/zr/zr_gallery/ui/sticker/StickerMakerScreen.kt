package com.zr.zr_gallery.ui.sticker

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Deblur
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.model.Cutout
import com.zr.zr_gallery.model.CutoutParams
import com.zr.zr_gallery.data.StickerProject
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.rememberScreenHaze
import com.zr.zr_gallery.ui.glass.HazeSource
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val WORK_PX = 1280

/** The picture being cut out, at working size. */
private class Work(val bitmap: Bitmap, val pixels: IntArray, val w: Int, val h: Int) {
    /** Sliders are in units of a 1000 px picture; this turns them into pixels here. */
    val k: Float get() = max(w, h) / 1000f
    val pw: Int get() = w + 2 * Cutout.PAD
    val ph: Int get() = h + 2 * Cutout.PAD
}

private val outlineChoices = listOf(
    "None" to 0,
    "White" to 0xFFFFFFFF.toInt(),
    "Black" to 0xFF111111.toInt(),
    "Accent" to 1,
)

/**
 * Make a sticker: the subject is cut out on the phone, then refined with
 * sliders and an erase / restore brush, and saved as a transparent PNG.
 */
@Composable
fun StickerMakerScreen(route: Route.StickerMaker) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val store = app.stickers
    val accent = MaterialTheme.colorScheme.primary

    var work by remember { mutableStateOf<Work?>(null) }
    var conf by remember { mutableStateOf<FloatArray?>(null) }
    var ai by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("Opening the photo…") }
    var failed by remember { mutableStateOf(false) }

    // Sliders, in 1000 px units.
    var threshold by remember { mutableFloatStateOf(0.5f) }
    var keepLargest by remember { mutableStateOf(store.keepLargest) }
    var grow by remember { mutableFloatStateOf(0f) }
    var feather by remember { mutableFloatStateOf(1.2f) }
    var outlineUnits by remember { mutableFloatStateOf(if (store.defaultOutline) 12f else 0f) }
    var outlineChoice by remember { mutableIntStateOf(if (store.defaultOutline) 1 else 0) }

    var tool by remember { mutableStateOf("cut") }
    // 0 move the picture, 1 erase, 2 bring back.
    var brushMode by remember { mutableIntStateOf(1) }
    var brushSize by remember { mutableFloatStateOf(0.35f) }
    var version by remember { mutableIntStateOf(0) }
    var paint by remember { mutableStateOf(ByteArray(0)) }
    val undo = remember { ArrayList<ByteArray>() }
    val redo = remember { ArrayList<ByteArray>() }
    var stackVersion by remember { mutableIntStateOf(0) }

    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    var original by remember { mutableStateOf<ImageBitmap?>(null) }
    var comparing by remember { mutableStateOf(false) }
    var backdrop by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var cursor by remember { mutableStateOf<Offset?>(null) }

    val mutex = remember { Mutex() }
    val buffers = remember { arrayOfNulls<Bitmap>(2) }
    // Plain holders, not Compose state: only the background redraw touches them.
    val cache = remember { arrayOfNulls<Any>(3) } // [0] key, [1] stage-one alpha, [2] which buffer is next

    fun params(wk: Work) = CutoutParams(
        threshold = threshold,
        keepLargest = keepLargest,
        grow = (grow * wk.k).roundToInt(),
        feather = (feather * wk.k).roundToInt(),
        outline = if (outlineChoice == 0) 0 else (outlineUnits * wk.k).roundToInt().coerceAtMost(Cutout.PAD - 2),
        outlineColor = when (outlineChoice) {
            0 -> 0
            3 -> accent.toArgb()
            else -> outlineChoices[outlineChoice].second
        },
    )

    // Regions of each photo inside a multi-photo picture, for "main subject only".
    var regions by remember { mutableStateOf<List<IntArray>>(emptyList()) }
    // "Tap to keep": spots the person tapped; only shapes joined to them stay.
    var focus by remember { mutableStateOf<List<IntArray>>(emptyList()) }
    var tapKeep by remember { mutableStateOf(false) }

    // Open the photos (or the saved sticker), then find the subjects.
    LaunchedEffect(route) {
        val editId = route.editId
        if (editId != null) {
            val project = if (store.hasProject(editId)) StickerProject.load(store.projectDir(editId)) else null
            val loaded: Work?
            if (project != null) {
                val src = project.source
                val px = IntArray(src.width * src.height)
                src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
                loaded = Work(src, px, src.width, src.height)
                conf = FloatArray(px.size) { (project.confidence[it].toInt() and 0xFF) / 255f }
                paint = project.paint
                ai = project.ai
                regions = project.regions
                threshold = project.params.threshold
                keepLargest = project.params.keepLargest
                project.sliders["grow"]?.let { grow = it }
                project.sliders["feather"]?.let { feather = it }
                project.sliders["outline"]?.let { outlineUnits = it }
                project.sliders["outlineChoice"]?.let { outlineChoice = it.roundToInt().coerceIn(0, outlineChoices.lastIndex) }
                focus = (0 until 64).mapNotNull { i ->
                    val fx = project.sliders["f${i}x"] ?: return@mapNotNull null
                    val fy = project.sliders["f${i}y"] ?: return@mapNotNull null
                    intArrayOf(fx.roundToInt(), fy.roundToInt())
                }
            } else {
                // Made before stickers could be edited: start from the sticker
                // itself, its see-through parts as the cut-out.
                loaded = withContext(Dispatchers.IO) {
                    try {
                        val b = android.graphics.BitmapFactory.decodeFile(store.file(editId).path, android.graphics.BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        }) ?: return@withContext null
                        val px = IntArray(b.width * b.height)
                        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
                        Work(b, px, b.width, b.height)
                    } catch (_: Exception) { null }
                }
                if (loaded != null) {
                    conf = FloatArray(loaded.pixels.size) { ((loaded.pixels[it] ushr 24) and 0xFF) / 255f }
                    paint = ByteArray(loaded.w * loaded.h)
                    keepLargest = false
                    feather = 0f
                    outlineChoice = 0
                    regions = listOf(intArrayOf(0, loaded.w - 1))
                }
            }
            if (loaded == null) { failed = true; status = "This sticker can't be opened"; return@LaunchedEffect }
            original = padded(loaded)
            work = loaded
            return@LaunchedEffect
        }

        // New sticker from one or more photos.
        val pictures = withContext(Dispatchers.IO) {
            route.items.mapNotNull { item ->
                try {
                    val raw = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, item.uri)) { dec, info, _ ->
                        val s = info.size
                        val m = max(s.width, s.height)
                        if (m > WORK_PX) {
                            val f = WORK_PX.toFloat() / m
                            dec.setTargetSize((s.width * f).roundToInt().coerceAtLeast(1), (s.height * f).roundToInt().coerceAtLeast(1))
                        }
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    if (raw.config == Bitmap.Config.ARGB_8888) raw else raw.copy(Bitmap.Config.ARGB_8888, false)
                } catch (_: Exception) {
                    null
                }
            }
        }
        if (pictures.isEmpty()) { failed = true; status = "This photo can't be opened"; return@LaunchedEffect }
        // Each photo's subject on its own, then all of them side by side.
        val masks = ArrayList<FloatArray>()
        var allAi = true
        for ((i, b) in pictures.withIndex()) {
            status = if (pictures.size > 1) "Finding the subjects (${i + 1} of ${pictures.size})…" else "Finding the subject…"
            val m = Segmenter.foreground(ctx, b) { s -> status = if (pictures.size > 1) "$s (${i + 1} of ${pictures.size})" else s }
            if (m == null) {
                allAi = false
                val px = IntArray(b.width * b.height)
                b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
                masks += Cutout.colorKey(px, b.width, b.height, 0.5f)
            } else {
                masks += m
            }
        }
        ai = allAi
        if (!allAi) overlays.toast("Auto cut-out isn't available on this phone, so plain backgrounds are removed instead")
        val (loaded, mask, parts) = withContext(Dispatchers.Default) { combine(pictures, masks) }
        paint = ByteArray(loaded.w * loaded.h)
        regions = parts
        original = padded(loaded)
        work = loaded
        conf = mask
    }

    // Redraw the sticker whenever a slider or the brush changes. Older runs
    // are dropped as soon as a newer one starts.
    LaunchedEffect(work, conf, threshold, keepLargest, grow, feather, outlineUnits, outlineChoice, version, accent, regions, focus) {
        val wk = work ?: return@LaunchedEffect
        val c = conf ?: return@LaunchedEffect
        val p = params(wk)
        val strokes = paint.copyOf()
        val parts = regions
        val spots = focus
        val bmp = withContext(Dispatchers.Default) {
            mutex.withLock {
                val key = listOf(p.threshold, p.keepLargest, p.grow, parts.size, spots.joinToString(";") { "${it[0]},${it[1]}" })
                val s1 = (cache[1] as? FloatArray)?.takeIf { cache[0] == key } ?: run {
                    var a = Cutout.baseAlpha(c, p.threshold)
                    ensureActive()
                    // Taps pick shapes on the whole photo; otherwise the usual cut.
                    val picked = if (spots.isNotEmpty()) Cutout.pick(c, wk.pixels, wk.w, wk.h, spots, max(wk.w, wk.h) / 25) else null
                    if (picked != null) a = picked
                    else if (p.keepLargest) Cutout.keepLargestIn(a, wk.w, wk.h, parts)
                    ensureActive()
                    if (p.grow != 0) a = Cutout.spread(a, wk.w, wk.h, kotlin.math.abs(p.grow), p.grow > 0)
                    cache[0] = key; cache[1] = a
                    a
                }
                ensureActive()
                var a = s1.copyOf()
                Cutout.applyPaint(a, strokes)
                if (p.feather > 0) a = Cutout.blur(a, wk.w, wk.h, p.feather)
                ensureActive()
                val out = IntArray(wk.pw * wk.ph)
                Cutout.compose(wk.pixels, wk.w, wk.h, a, p, out)
                val i = (cache[2] as? Int) ?: 0
                val target = buffers[i]?.takeIf { it.width == wk.pw && it.height == wk.ph }
                    ?: Bitmap.createBitmap(wk.pw, wk.ph, Bitmap.Config.ARGB_8888).also { buffers[i] = it }
                target.setPixels(out, 0, wk.pw, 0, 0, wk.pw, wk.ph)
                cache[2] = 1 - i
                target
            }
        }
        shown = bmp.asImageBitmap()
    }

    fun save() {
        val wk = work ?: return
        val c = conf ?: return
        if (saving) return
        val editId = route.editId
        scope.launch {
            val name = if (editId != null) null else overlays.askName("Name your sticker", "Sticker ${store.library.size + 1}") ?: return@launch
            saving = true
            try {
                val p = params(wk)
                val strokes = paint.copyOf()
                val parts = regions
                val result = withContext(Dispatchers.Default) {
                    mutex.withLock {
                        val a = Cutout.alpha(c, strokes, wk.w, wk.h, p, parts, focus, wk.pixels)
                        val out = IntArray(wk.pw * wk.ph)
                        Cutout.compose(wk.pixels, wk.w, wk.h, a, p, out)
                        val b = Cutout.bounds(out, wk.pw, wk.ph, 6) ?: return@withLock null
                        val cw = b[2] - b[0] + 1
                        val ch = b[3] - b[1] + 1
                        val full = Bitmap.createBitmap(wk.pw, wk.ph, Bitmap.Config.ARGB_8888)
                        full.setPixels(out, 0, wk.pw, 0, 0, wk.pw, wk.ph)
                        val cropped = Bitmap.createBitmap(full, b[0], b[1], cw, ch)
                        val bytes = ByteArrayOutputStream().also { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                        Triple(bytes, cw, ch)
                    }
                }
                if (result == null) {
                    overlays.toast("Nothing is left to save. Bring back part of the photo first.")
                    return@launch
                }
                val (bytes, cw, ch) = result
                val id = if (editId != null) {
                    store.replace(editId, bytes, cw, ch)
                    editId
                } else {
                    store.add(bytes, name ?: "Sticker", cw, ch).id
                }
                // Keep what's needed to edit it again later.
                try {
                    StickerProject.save(
                        store.projectDir(id),
                        StickerProject(
                            wk.bitmap,
                            ByteArray(c.size) { (c[it] * 255f).roundToInt().coerceIn(0, 255).toByte() },
                            strokes, ai, p,
                            mapOf("grow" to grow, "feather" to feather, "outline" to outlineUnits, "outlineChoice" to outlineChoice.toFloat()) +
                                focus.take(64).flatMapIndexed { i, f -> listOf("f${i}x" to f[0].toFloat(), "f${i}y" to f[1].toFloat()) },
                            parts,
                        ),
                    )
                } catch (_: Exception) {}
                var copied = false
                if (editId == null && store.saveCopy) {
                    copied = try {
                        app.files.saveImage(bytes, "zrGallery_sticker_${System.currentTimeMillis()}.png", "image/png", "Pictures/zrGallery/Stickers") != null
                    } catch (_: Exception) { false }
                }
                overlays.toast(
                    when {
                        editId != null -> "Sticker updated everywhere it's placed"
                        copied -> "Sticker saved. A PNG copy is in Pictures/zrGallery/Stickers"
                        else -> "Sticker saved"
                    },
                )
                nav.pop()
                route.onSaved?.invoke(id)
            } catch (_: Exception) {
                overlays.toast("Could not save the sticker")
            } finally {
                saving = false
            }
        }
    }

    fun pushUndo() {
        undo.add(paint.copyOf())
        if (undo.size > 20) undo.removeAt(0)
        redo.clear()
        stackVersion++
    }

    val haze = rememberScreenHaze()
    Box(Modifier.fillMaxSize()) {
        HazeSource(haze, Modifier.fillMaxSize()) {
            AppBackdrop(Modifier.fillMaxSize())
            // The picture, with its see-through parts shown.
            Box(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 64.dp, bottom = 230.dp, start = 12.dp, end = 12.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .onSizeChanged { box = it }
                    .pointerInput(tool, brushMode, work, brushSize, tapKeep) {
                        val wk = work ?: return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val painting = tool == "brush" && brushMode != 0
                            val picking = tool == "cut" && tapKeep
                            var moved = false
                            var stroke = false
                            var twoFingers = false
                            var last = down.position
                            fun toImage(pt: Offset): Offset {
                                val c = Offset(box.width / 2f, box.height / 2f)
                                val q = c + (pt - c - pan) / zoom
                                val s0 = min(box.width.toFloat() / wk.pw, box.height.toFloat() / wk.ph)
                                val left = (box.width - wk.pw * s0) / 2f
                                val top = (box.height - wk.ph * s0) / 2f
                                return Offset((q.x - left) / s0 - Cutout.PAD, (q.y - top) / s0 - Cutout.PAD)
                            }
                            val radius = (6f + brushSize * 70f) * wk.k
                            val target = if (brushMode == 1) -127 else 127
                            fun stamp(from: Offset, to: Offset) {
                                val a = toImage(from)
                                val b = toImage(to)
                                val dist = (b - a).getDistance()
                                val steps = max(1, ceil(dist / (radius * 0.3f)).toInt())
                                for (s in 0..steps) {
                                    val t = s / steps.toFloat()
                                    Cutout.dab(paint, wk.w, wk.h, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, radius, target)
                                }
                                version++
                            }
                            if (painting) cursor = down.position
                            while (true) {
                                val e = awaitPointerEvent()
                                val pressed = e.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    // A tap with the brush leaves one dab.
                                    if (painting && !stroke && !twoFingers) { pushUndo(); stamp(last, last) }
                                    // A tap in "Tap to keep" marks a part to keep.
                                    if (picking && !moved && !twoFingers) {
                                        val at = toImage(last)
                                        if (at.x >= 0f && at.y >= 0f && at.x < wk.w && at.y < wk.h) {
                                            focus = focus + intArrayOf(at.x.roundToInt(), at.y.roundToInt())
                                        }
                                    }
                                    break
                                }
                                if (pressed.size >= 2) {
                                    twoFingers = true
                                    cursor = null
                                    val z = e.calculateZoom()
                                    val p = e.calculatePan()
                                    val cen = e.calculateCentroid()
                                    val newZoom = (zoom * z).coerceIn(1f, 8f)
                                    val f = newZoom / zoom
                                    val c = Offset(box.width / 2f, box.height / 2f)
                                    pan = if (newZoom <= 1.001f) Offset.Zero else (pan * f + (cen - c) * (1f - f) + p)
                                    zoom = newZoom
                                    e.changes.forEach { it.consume() }
                                    continue
                                }
                                if (twoFingers) continue
                                val ch = pressed.first()
                                val delta = ch.positionChange()
                                if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                if (painting) {
                                    if (!stroke) { pushUndo(); stroke = true }
                                    stamp(last, ch.position)
                                    cursor = ch.position
                                } else if (zoom > 1f) {
                                    pan += delta
                                }
                                last = ch.position
                                ch.consume()
                            }
                            cursor = null
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (backdrop) {
                    0 -> Checkerboard(Modifier.fillMaxSize(), cell = 12f, dark = com.zr.zr_gallery.ui.theme.LocalDark.current)
                    1 -> Box(Modifier.fillMaxSize().background(Color(0xFF101014)))
                    2 -> Box(Modifier.fillMaxSize().background(Color(0xFFF4F4F7)))
                    else -> Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.35f)))
                }
                // While brushing, the whole photo shows faintly underneath, so
                // you can see what is left to bring back or erase.
                val ghost = original
                if ((tool == "brush" || tool == "cut") && !comparing && ghost != null && shown != null) {
                    Image(
                        ghost, null,
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom; scaleY = zoom
                            translationX = pan.x; translationY = pan.y
                            alpha = 0.32f
                        },
                        contentScale = ContentScale.Fit,
                    )
                }
                val picture = if (comparing) original else shown ?: original
                if (picture != null) {
                    Image(
                        picture, "Sticker preview",
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom; scaleY = zoom
                            translationX = pan.x; translationY = pan.y
                        },
                        contentScale = ContentScale.Fit,
                    )
                }
                // The spots tapped in "Tap to keep".
                val wkm = work
                if (tool == "cut" && tapKeep && focus.isNotEmpty() && wkm != null && box.width > 0) {
                    val s0 = min(box.width.toFloat() / wkm.pw, box.height.toFloat() / wkm.ph)
                    val left = (box.width - wkm.pw * s0) / 2f
                    val topY = (box.height - wkm.ph * s0) / 2f
                    val c = Offset(box.width / 2f, box.height / 2f)
                    val dot = accent
                    Canvas(Modifier.fillMaxSize()) {
                        for (f in focus) {
                            val q = Offset(left + (f[0] + Cutout.PAD) * s0, topY + (f[1] + Cutout.PAD) * s0)
                            val at = c + (q - c) * zoom + pan
                            drawCircle(Color.White, 9.dp.toPx(), at)
                            drawCircle(dot, 6.dp.toPx(), at)
                        }
                    }
                }
                cursor?.let { at ->
                    val wk = work
                    if (wk != null) {
                        val s0 = min(box.width.toFloat() / wk.pw, box.height.toFloat() / wk.ph)
                        val r = (6f + brushSize * 70f) * wk.k * s0 * zoom
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(Color.Black.copy(alpha = 0.45f), r, at, style = Stroke(3.dp.toPx()))
                            drawCircle(Color.White, r, at, style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
        }

        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
            // What is happening, on frosted glass over the picture.
            if (shown == null || saving) {
                Glass(Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 340.dp), RoundedCornerShape(22.dp), strong = true) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!failed) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(if (saving) "Saving…" else status, color = Ink.onGlass, textAlign = TextAlign.Start)
                    }
                }
            }
            // Top bar.
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 12.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(10.dp))
                Text(if (route.editId != null) "Edit sticker" else "Make a sticker", color = Ink.onGlass, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                GlassIconButton(Icons.Rounded.Contrast, "Change the preview background", { backdrop = (backdrop + 1) % 4 })
                Spacer(Modifier.width(8.dp))
                // Hold to see the photo as it was.
                Glass(
                    Modifier.size(44.dp).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            comparing = true
                            do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                            comparing = false
                        }
                    },
                    CircleShape, contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Visibility, "Hold to compare", tint = if (comparing) Ink.accent else Ink.onGlass, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(CircleShape).background(if (shown != null && !saving) accent else accent.copy(alpha = 0.4f))
                        .clickable(enabled = shown != null && !saving) { save() }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Tools.
            Glass(
                Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp).widthIn(max = 560.dp).fillMaxWidth(),
                RoundedCornerShape(28.dp), strong = true,
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Box(Modifier.fillMaxWidth().height(160.dp)) {
                        AnimatedContent(tool, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tool") { t ->
                            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                when (t) {
                                    "cut" -> {
                                        Labeled("Cut strength", "${(threshold * 100).roundToInt()}%") {
                                            Slider(threshold, { threshold = it }, valueRange = 0.1f..0.9f)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.CenterFocusStrong, null, tint = Ink.muted, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text("Main subject only", color = Ink.onGlass, fontSize = 14.sp)
                                                Text(
                                                    when {
                                                        focus.isNotEmpty() -> "Off while you pick parts by tapping"
                                                        regions.size > 1 -> "Keeps the main subject of each photo"
                                                        else -> "Drops small separate bits"
                                                    },
                                                    color = Ink.muted, fontSize = 12.sp,
                                                )
                                            }
                                            Switch(keepLargest, { keepLargest = it }, enabled = focus.isEmpty())
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ModeChip(Icons.Rounded.TouchApp, if (focus.isEmpty()) "Tap to keep" else "Tap to keep · ${focus.size}", tapKeep) {
                                                tapKeep = !tapKeep
                                                if (tapKeep && focus.isEmpty()) overlays.toast("Tap the thing you want in the photo. Everything else goes.")
                                            }
                                            if (focus.isNotEmpty()) ModeChip(Icons.AutoMirrored.Rounded.Undo, "Undo tap", false) { focus = focus.dropLast(1) }
                                            if (focus.isNotEmpty()) ModeChip(Icons.Rounded.CleaningServices, "Clear", false) { focus = emptyList() }
                                        }
                                    }
                                    "brush" -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            ModeChip(Icons.Rounded.CleaningServices, "Erase", brushMode == 1) { brushMode = 1 }
                                            ModeChip(Icons.Rounded.Healing, "Restore", brushMode == 2) { brushMode = 2 }
                                            ModeChip(Icons.Rounded.OpenWith, "Move", brushMode == 0) { brushMode = 0 }
                                            Spacer(Modifier.weight(1f))
                                            @Suppress("UNUSED_EXPRESSION") stackVersion
                                            GlassIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", {
                                                if (undo.isNotEmpty()) {
                                                    redo.add(paint.copyOf())
                                                    val prev = undo.removeAt(undo.lastIndex)
                                                    System.arraycopy(prev, 0, paint, 0, paint.size)
                                                    version++; stackVersion++
                                                }
                                            }, size = 38.dp, tint = if (undo.isNotEmpty()) null else Ink.muted)
                                            GlassIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", {
                                                if (redo.isNotEmpty()) {
                                                    undo.add(paint.copyOf())
                                                    val next = redo.removeAt(redo.lastIndex)
                                                    System.arraycopy(next, 0, paint, 0, paint.size)
                                                    version++; stackVersion++
                                                }
                                            }, size = 38.dp, tint = if (redo.isNotEmpty()) null else Ink.muted)
                                        }
                                        Labeled("Brush size", "${(6 + brushSize * 70).roundToInt()}") {
                                            Slider(brushSize, { brushSize = it })
                                        }
                                        Text("Paint with one finger, pinch with two to zoom in", color = Ink.muted, fontSize = 11.5.sp)
                                    }
                                    "edge" -> {
                                        Labeled("Smooth edge", "${feather.roundToInt()}") {
                                            Slider(feather, { feather = it }, valueRange = 0f..8f)
                                        }
                                        Labeled("Grow or shrink edge", "${if (grow > 0.4f) "+" else ""}${grow.roundToInt()}") {
                                            Slider(grow, { grow = it }, valueRange = -10f..10f)
                                        }
                                    }
                                    else -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            outlineChoices.forEachIndexed { i, (label, argb) ->
                                                val swatch = when (i) { 0 -> Color.Transparent; 3 -> accent; else -> Color(argb) }
                                                Column(
                                                    Modifier.clip(RoundedCornerShape(14.dp))
                                                        .background(if (outlineChoice == i) Ink.accent.copy(alpha = 0.16f) else Color.Transparent)
                                                        .clickable { outlineChoice = i; if (i != 0 && outlineUnits < 2f) outlineUnits = 12f }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                ) {
                                                    Box(
                                                        Modifier.size(26.dp).clip(CircleShape).background(swatch)
                                                            .border(if (outlineChoice == i) 2.dp else 1.dp, if (outlineChoice == i) Ink.accent else Ink.muted.copy(alpha = 0.5f), CircleShape),
                                                    ) {
                                                        if (i == 0) Canvas(Modifier.fillMaxSize()) {
                                                            drawLine(Color.Red.copy(alpha = 0.8f), Offset(size.width * 0.2f, size.height * 0.8f), Offset(size.width * 0.8f, size.height * 0.2f), 2.dp.toPx())
                                                        }
                                                    }
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(label, color = Ink.onGlass, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                        if (outlineChoice != 0) Labeled("Outline width", "${outlineUnits.roundToInt()}") {
                                            Slider(outlineUnits, { outlineUnits = it }, valueRange = 2f..28f)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ToolTab(Icons.Rounded.AutoFixHigh, "Cut", tool == "cut") { tool = "cut" }
                        ToolTab(Icons.Rounded.Brush, "Brush", tool == "brush") { tool = "brush" }
                        ToolTab(Icons.Rounded.Deblur, "Edge", tool == "edge") { tool = "edge" }
                        ToolTab(Icons.Rounded.BorderOuter, "Outline", tool == "outline") { tool = "outline" }
                    }
                }
            }
        }
    }
}

@Composable
private fun Labeled(title: String, value: String, content: @Composable () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            Text(title, color = Ink.onGlass, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(value, color = Ink.muted, fontSize = 13.sp)
        }
        Box(Modifier.height(36.dp)) { content() }
    }
}

@Composable
private fun ModeChip(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(if (on) Ink.accent.copy(alpha = 0.2f) else Ink.onGlass.copy(alpha = 0.06f))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (on) Ink.accent else Ink.muted, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = if (on) Ink.accent else Ink.onGlass, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun ToolTab(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Ink.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (on) Ink.accent else Ink.onGlass, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) Ink.accent else Ink.onGlass, fontSize = 11.5.sp)
    }
}

/** The picture on a canvas [Cutout.PAD] bigger on each side, lined up with the sticker preview. */
private suspend fun padded(w: Work): ImageBitmap = withContext(Dispatchers.Default) {
    val out = Bitmap.createBitmap(w.pw, w.ph, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(out).drawBitmap(w.bitmap, Cutout.PAD.toFloat(), Cutout.PAD.toFloat(), null)
    out.asImageBitmap()
}

/**
 * Puts several photos side by side at the same height, with a gap, and
 * their cut-out masks the same way. One photo comes back as it is.
 */
private fun combine(pictures: List<Bitmap>, masks: List<FloatArray>): Triple<Work, FloatArray, List<IntArray>> {
    if (pictures.size == 1) {
        val b = pictures[0]
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Triple(Work(b, px, b.width, b.height), masks[0], listOf(intArrayOf(0, b.width - 1)))
    }
    var height = minOf(1000, pictures.maxOf { it.height })
    fun widthAt(b: Bitmap, h: Int) = max(1, (b.width * h.toFloat() / b.height).roundToInt())
    var gap = (height * 0.06f).roundToInt()
    var total = pictures.sumOf { widthAt(it, height) } + gap * (pictures.size - 1)
    if (total > 2400) {
        val k = 2400f / total
        height = max(1, (height * k).roundToInt())
        gap = (height * 0.06f).roundToInt()
        total = pictures.sumOf { widthAt(it, height) } + gap * (pictures.size - 1)
    }
    val out = Bitmap.createBitmap(total, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    val conf = FloatArray(total * height)
    val parts = ArrayList<IntArray>()
    var x = 0
    for ((i, b) in pictures.withIndex()) {
        val w = widthAt(b, height)
        canvas.drawBitmap(b, null, android.graphics.Rect(x, 0, x + w, height), paint)
        val m = masks[i]
        for (yy in 0 until height) {
            val sy = (yy * b.height / height).coerceIn(0, b.height - 1)
            for (xx in 0 until w) {
                val sx = (xx * b.width / w).coerceIn(0, b.width - 1)
                conf[yy * total + x + xx] = m[sy * b.width + sx]
            }
        }
        parts += intArrayOf(x, x + w - 1)
        x += w + gap
    }
    val px = IntArray(total * height)
    out.getPixels(px, 0, total, 0, 0, total, height)
    return Triple(Work(out, px, total, height), conf, parts)
}
