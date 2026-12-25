package com.zr.zr_gallery.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Details
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Texture
import androidx.compose.material.icons.rounded.Dehaze
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.AutoMode
import com.zr.zr_gallery.model.AutoStraighten
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Crop
import com.zr.zr_gallery.model.EditDoc
import com.zr.zr_gallery.model.EditMath
import com.zr.zr_gallery.model.Fill
import com.zr.zr_gallery.model.Focus
import com.zr.zr_gallery.model.Geometry
import com.zr.zr_gallery.model.Heal
import com.zr.zr_gallery.model.Homography
import com.zr.zr_gallery.model.Mask
import com.zr.zr_gallery.model.Stroke as PenStroke
import com.zr.zr_gallery.model.TextItem
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.adjustments
import com.zr.zr_gallery.model.filterPresets
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.sticker.Segmenter
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PREVIEW_PX = 1800

/** Undo and redo over whole copies of the edit. */
class EditHistory(start: EditDoc) {
    private val docs = mutableStateListOf(start)
    var index by mutableIntStateOf(0)
        private set
    val doc: EditDoc get() = docs[index]
    val canUndo: Boolean get() = index > 0
    val canRedo: Boolean get() = index < docs.lastIndex

    fun commit(d: EditDoc) {
        if (d == doc) return
        while (docs.lastIndex > index) docs.removeAt(docs.lastIndex)
        docs.add(d)
        if (docs.size > 80) docs.removeAt(0)
        index = docs.lastIndex
    }

    fun undo() { if (canUndo) index-- }
    fun redo() { if (canRedo) index++ }
}

private val photoTools = listOf(
    ToolDef("tune", "Tune", Icons.Rounded.Tune),
    ToolDef("filters", "Looks", Icons.Rounded.AutoAwesome),
    ToolDef("erase", "Erase", Icons.Rounded.AutoFixNormal),
    ToolDef("focus", "Focus", Icons.Rounded.CenterFocusStrong),
    ToolDef("curves", "Curves", Icons.Rounded.ShowChart),
    ToolDef("mixer", "Colours", Icons.Rounded.Palette),
    ToolDef("crop", "Crop", Icons.Rounded.Crop),
    ToolDef("perspective", "Perspective", Icons.Rounded.Transform),
    ToolDef("draw", "Draw", Icons.Rounded.Brush),
    ToolDef("text", "Text", Icons.Rounded.TextFields),
)

private val aspects = listOf(
    "Free" to 0f, "Original" to -1f, "Square" to 1f, "4:5" to 0.8f, "3:4" to 0.75f, "2:3" to 2f / 3f,
    "9:16" to 9f / 16f, "16:9" to 16f / 9f, "3:2" to 1.5f, "4:3" to 4f / 3f, "5:4" to 1.25f,
)

/**
 * The photo editor: Tune, Looks, Erase, Focus, Curves, Colours, Crop,
 * Perspective (Tilt, Rotate, Scale, Free, Automatic and Fill, like
 * Snapseed), Draw and Text. Saves as a copy
 * unless you choose to replace the original.
 */
@Composable
fun PhotoEditorScreen(item: MediaItem) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val history = remember { EditHistory(EditDoc()) }
    var live by remember { mutableStateOf<EditDoc?>(null) }
    val doc = live ?: history.doc

    var proxy by remember { mutableStateOf<Bitmap?>(null) }
    var proxyPx by remember { mutableStateOf<IntArray?>(null) }
    var toned by remember { mutableStateOf<Bitmap?>(null) }
    var blur by remember { mutableStateOf<Bitmap?>(null) }
    var tonedVersion by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>("Opening the photo…") }
    var comparing by remember { mutableStateOf(false) }

    var tool by remember { mutableStateOf("tune") }
    var tuneKey by remember { mutableStateOf("exposure") }
    var perspMode by remember { mutableStateOf("tilt") }
    var showGrid by remember { mutableStateOf(true) }
    var penColor by remember { mutableIntStateOf(penColors[2]) }
    var penSize by remember { mutableStateOf(0.012f) }
    var penAlpha by remember { mutableStateOf(1f) }
    var highlighter by remember { mutableStateOf(false) }
    var selectedText by remember { mutableStateOf<Long?>(null) }
    var filterThumbs by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var spread by remember { mutableStateOf<FloatArray?>(null) }
    var subject by remember { mutableStateOf<Mask?>(null) }
    var erasing by remember { mutableStateOf(false) }
    var eraseSize by remember { mutableStateOf(0.03f) }
    // The erase stroke under the finger, in canvas pixels.
    var draft by remember { mutableStateOf<List<Offset>>(emptyList()) }

    fun edit(d: EditDoc) { live = d }
    fun done() { live?.let { history.commit(it) }; live = null }
    fun set(d: EditDoc) { live = null; history.commit(d) }

    // Open a screen-sized copy of the photo to edit on.
    LaunchedEffect(item.key) {
        try {
            val b = EditRender.decode(ctx, item.uri, maxLong = PREVIEW_PX)
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            proxy = b
            proxyPx = px
            spread = withContext(Dispatchers.Default) { histogram(px) }
            busy = null
        } catch (_: Exception) {
            failed = true
            busy = null
            overlays.toast("Could not open this photo")
            nav.pop()
        }
    }

    // Redraw the photo in the background whenever something that changes its pixels does.
    LaunchedEffect(proxy) {
        val b = proxy ?: return@LaunchedEffect
        val buffers = arrayOf(b.copy(Bitmap.Config.ARGB_8888, true), b.copy(Bitmap.Config.ARGB_8888, true))
        var next = 0
        // The photo with things erased, kept so other changes don't erase them again.
        var clean = b
        var cleaned = emptyList<Heal>()
        snapshotFlow { val d = live ?: history.doc; Work(d.heals, d.tone, d.focus, subject) }.distinctUntilChanged().collectLatest { w ->
            val target = buffers[next]
            if (w.heals != cleaned) {
                erasing = true
                try {
                    withContext(Dispatchers.Default) {
                        val more = cleaned.isNotEmpty() && w.heals.size > cleaned.size && w.heals.subList(0, cleaned.size) == cleaned
                        val from = if (more) clean else b
                        val fresh = if (w.heals.isEmpty()) b else from.copy(Bitmap.Config.ARGB_8888, true)
                        if (w.heals.isNotEmpty()) EditRender.heal(fresh, if (more) w.heals.drop(cleaned.size) else w.heals)
                        if (clean !== b) clean.recycle()
                        clean = fresh
                        cleaned = w.heals
                    }
                } finally {
                    erasing = false
                }
            }
            val seed = withContext(Dispatchers.Default) {
                android.graphics.Canvas(target).drawBitmap(clean, 0f, 0f, android.graphics.Paint().apply { blendMode = android.graphics.BlendMode.SRC })
                EditRender.develop(target, w.tone, w.focus, w.subject)
                EditRender.blurSeed(target)
            }
            toned = target
            blur = seed
            next = 1 - next
            tonedVersion++
        }
    }

    /** Has the phone find the main subject once, then uses it for the Focus tool. */
    fun focusSubject() {
        val b = proxy ?: return
        if (subject != null) { set(history.doc.copy(focus = history.doc.focus.copy(shape = "subject"))); return }
        scope.launch {
            busy = "Finding the subject…"
            val found = try {
                val k = min(1f, 1024f / max(b.width, b.height))
                val small = withContext(Dispatchers.Default) { Bitmap.createScaledBitmap(b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true) }
                Segmenter.foreground(ctx, small) { busy = it }?.let { Mask(small.width, small.height, it) }
            } finally {
                busy = null
            }
            if (found == null) overlays.toast("Could not find the subject on this phone. Circle and Line still work.")
            else if (found.v.none { it > 0.5f }) overlays.toast("No clear subject in this photo. Try Circle or Line.")
            else { subject = found; set(history.doc.copy(focus = history.doc.focus.copy(shape = "subject"))) }
        }
    }

    // Small pictures of each look.
    LaunchedEffect(proxy, tool) {
        val b = proxy ?: return@LaunchedEffect
        if (tool != "filters" || filterThumbs.isNotEmpty()) return@LaunchedEffect
        filterThumbs = withContext(Dispatchers.Default) {
            val k = 150f / max(b.width, b.height)
            val small = Bitmap.createScaledBitmap(b, max(1, (b.width * k).roundToInt()), max(1, (b.height * k).roundToInt()), true)
            val base = IntArray(small.width * small.height)
            small.getPixels(base, 0, small.width, 0, 0, small.width, small.height)
            (listOf("none") + filterPresets.map { it.id }).map { id ->
                val px = base.copyOf()
                ColorMath.apply(px, small.width, small.height, Tone(filter = id))
                Bitmap.createBitmap(px, small.width, small.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
        }
    }

    androidx.activity.compose.BackHandler(enabled = true) {
        scope.launch { if (history.doc.isUnchanged || overlays.confirm("Leave without saving?", "Your changes to this photo will be lost.", "Leave")) nav.pop() }
    }

    fun save() {
        if (proxy == null) return
        scope.launch {
            val choice = askSaveChoice(
                overlays, item, canReplacePhoto(item),
                replaceNote = if (canReplacePhoto(item)) null else "Not for this file type. A JPEG copy is saved instead.",
            ) ?: return@launch
            busy = "Saving…"
            try {
                val fmt = photoFormatFor(item)
                val out = EditRender.export(ctx, item.uri, history.doc, subject)
                val file = encodePhoto(ctx, item, out, fmt)
                out.recycle()
                val ok = when (choice) {
                    SaveChoice.Copy -> app.files.saveEditedCopy(file, editedName(item, fmt.ext), fmt.mime, copyFolder(item), item.takenMs, video = false) != null
                    SaveChoice.Replace -> app.files.replaceWith(item, file)
                }
                file.delete()
                if (ok) {
                    overlays.toast(if (choice == SaveChoice.Copy) "Saved a copy in ${folderLabel(item)}" else "Original replaced")
                    nav.pop()
                } else {
                    overlays.toast(if (choice == SaveChoice.Replace) "The original was not changed" else "Could not save the photo")
                }
            } catch (_: OutOfMemoryError) {
                overlays.toast("This photo is too big to save on this phone")
            } catch (_: Exception) {
                overlays.toast("Could not save the photo")
            } finally {
                busy = null
            }
        }
    }

    fun runAuto(mode: AutoMode) {
        val b = proxy ?: return
        scope.launch {
            busy = "Finding straight lines…"
            val g0 = history.doc.geometry
            val result = withContext(Dispatchers.Default) {
                // Look at the photo turned the way it is shown, at a small size.
                val (cwI, chI) = g0.canvasSize(b.width, b.height)
                val k = 640f / max(cwI, chI)
                val w = max(16, (cwI * k).roundToInt()); val h = max(16, (chI * k).roundToInt())
                val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(small)
                c.scale(w / cwI.toFloat(), h / chI.toFloat())
                EditRender.drawGeometry(c, b, g0.withoutPerspective(), null)
                val px = IntArray(w * h)
                small.getPixels(px, 0, w, 0, 0, w, h)
                small.recycle()
                val segs = AutoStraighten.findSegments(px, w, h)
                AutoStraighten.solve(segs, w.toFloat(), h.toFloat(), g0, mode)
            }
            busy = null
            if (result == null) {
                overlays.toast("No clear straight lines to line up in this photo")
            } else {
                set(history.doc.copy(geometry = result))
                overlays.toast("Straightened. Fine-tune with Tilt or Rotate.")
            }
        }
    }

    val g = doc.geometry
    val b = proxy
    val (cwI, chI) = if (b != null) g.canvasSize(b.width, b.height) else (1 to 1)
    val cw = cwI.toFloat(); val ch = chI.toFloat()
    val effCrop = EditMath.effectiveCrop(g, cw, ch)
    val framing = tool == "crop" || tool == "perspective"
    val pad = with(density) { (if (framing) 22.dp else 6.dp).toPx() }
    val vmap = if (comparing && b != null) ViewMap(b.width.toFloat(), b.height.toFloat(), Crop(), box.width.toFloat(), box.height.toFloat(), pad)
    else ViewMap(cw, ch, if (framing) Crop() else effCrop, box.width.toFloat(), box.height.toFloat(), pad)

    // From the canvas back to the photo as shot, where Erase and Focus keep their places.
    val toSource = if (b == null) null else Homography.invert(EditMath.full(g, b.width.toFloat(), b.height.toFloat()))
    val sourceNow by rememberUpdatedState(toSource)

    val docNow by rememberUpdatedState(doc)
    val mapNow by rememberUpdatedState(vmap)

    EditorScaffold(
        title = "Edit photo",
        canUndo = history.canUndo && live == null,
        canRedo = history.canRedo && live == null,
        onUndo = { history.undo(); selectedText = null },
        onRedo = { history.redo() },
        canReset = !doc.isUnchanged && live == null,
        onResetAll = { set(EditDoc()); selectedText = null },
        onBack = { scope.launch { if (history.doc.isUnchanged || overlays.confirm("Leave without saving?", "Your changes to this photo will be lost.", "Leave")) nav.pop() } },
        onCompare = { comparing = it },
        onSave = { save() },
        canSave = proxy != null && !history.doc.isUnchanged && busy == null && !erasing,
        busy = busy ?: if (erasing) "Erasing…" else null,
        tools = photoTools,
        tool = tool,
        onTool = { tool = it; if (it != "text") selectedText = null },
        preview = {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).onSizeChanged { box = it }
                    .pointerInput(tool, perspMode, tuneKey, penColor, penSize, penAlpha, highlighter, eraseSize, proxy) {
                        if (proxy == null) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val start = docNow
                            val m = mapNow
                            val startCanvas = m.toCanvas(down.position)
                            // What the drag changes.
                            var cropHandle = -1
                            var freeCorner = -1
                            var textId: Long? = null
                            when (tool) {
                                "crop" -> cropHandle = pickCropHandle(start.geometry.crop, m, down.position, 28.dp.toPx())
                                "perspective" -> if (perspMode == "free") {
                                    val q = EditMath.quad(start.geometry, m.cw, m.ch)
                                    var best = Float.MAX_VALUE
                                    for (i in 0 until 4) {
                                        val v = m.toView(q[2 * i], q[2 * i + 1])
                                        val d = (v - down.position).getDistance()
                                        if (d < best) { best = d; freeCorner = i }
                                    }
                                }
                                "text" -> {
                                    textId = start.texts.lastOrNull { hitText(it, startCanvas, m.cw, m.ch) }?.id
                                    selectedText = textId
                                }
                            }
                            val pts = ArrayList<Float>()
                            /** A spot of the preview as a part (0..1) of the photo as shot. */
                            fun source(p: Offset): Offset? {
                                val b0 = proxy ?: return null
                                val inv = sourceNow ?: return null
                                val c = m.toCanvas(p)
                                val (x, y) = Homography.map(inv, c.x, c.y) ?: return null
                                return Offset(x / b0.width, y / b0.height)
                            }
                            if (tool == "erase") draft = listOf(startCanvas)
                            if (tool == "draw") { pts += startCanvas.x / m.cw; pts += startCanvas.y / m.ch }
                            var total = Offset.Zero
                            var moved = false
                            var multi = false
                            while (true) {
                                val e = awaitPointerEvent()
                                val pressed = e.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2 && tool == "text" && textId != null) {
                                    multi = true
                                    val z = e.calculateZoom(); val r = e.calculateRotation(); val p = e.calculatePan()
                                    val cur = live ?: start
                                    edit(cur.copy(texts = cur.texts.map {
                                        if (it.id != textId) it else it.copy(
                                            size = (it.size * z).coerceIn(0.015f, 0.4f),
                                            rotation = it.rotation + r,
                                            x = it.x + p.x / m.s / m.cw, y = it.y + p.y / m.s / m.ch,
                                        )
                                    }))
                                    e.changes.forEach { it.consume() }
                                    continue
                                }
                                if (pressed.size >= 2 && tool == "focus" && start.focus.shape != "none") {
                                    multi = true
                                    val z = e.calculateZoom(); val turn = e.calculateRotation()
                                    val f = (live ?: start).focus
                                    val mirrored = start.geometry.flipH != start.geometry.flipV
                                    edit(start.copy(focus = f.copy(size = (f.size * z).coerceIn(0.03f, 0.6f), angle = f.angle + if (mirrored) -turn else turn)))
                                    e.changes.forEach { it.consume() }
                                    continue
                                }
                                if (pressed.size >= 2 && tool == "erase") { multi = true; draft = emptyList() }
                                if (multi) continue
                                val ch0 = pressed.first()
                                val delta = ch0.positionChange()
                                total += delta
                                if (total.getDistance() > viewConfiguration.touchSlop) moved = true
                                if (!moved) continue
                                ch0.consume()
                                val bw = size.width.toFloat(); val bh = size.height.toFloat()
                                when (tool) {
                                    "tune" -> {
                                        val adj = adjustments.first { it.key == tuneKey }
                                        val lo = if (adj.twoWay) -1f else 0f
                                        val v = (start.tone.get(tuneKey) + total.x / bw * 1.4f).coerceIn(lo, 1f)
                                        edit(start.copy(tone = start.tone.with(tuneKey, v)))
                                    }
                                    "crop" -> if (cropHandle >= 0) {
                                        val nc = dragCrop(start.geometry, cropHandle, total.x / (m.s * m.cw), total.y / (m.s * m.ch), m.cw, m.ch)
                                        edit(start.copy(geometry = start.geometry.copy(crop = nc)))
                                    }
                                    "perspective" -> {
                                        val sg = start.geometry
                                        val ng = when (perspMode) {
                                            "tilt" -> sg.copy(
                                                tiltX = (sg.tiltX + total.x / bw * 60f).coerceIn(-Geometry.MAX_TILT, Geometry.MAX_TILT),
                                                tiltY = (sg.tiltY - total.y / bh * 60f).coerceIn(-Geometry.MAX_TILT, Geometry.MAX_TILT),
                                            )
                                            "rotate" -> sg.copy(rotate = (sg.rotate + total.x / bw * 40f).coerceIn(-Geometry.MAX_ROTATE, Geometry.MAX_ROTATE))
                                            "scale" -> sg.copy(
                                                stretchX = (sg.stretchX + total.x / bw * 0.8f).coerceIn(-Geometry.MAX_STRETCH, Geometry.MAX_STRETCH),
                                                stretchY = (sg.stretchY - total.y / bh * 0.8f).coerceIn(-Geometry.MAX_STRETCH, Geometry.MAX_STRETCH),
                                            )
                                            else -> if (freeCorner >= 0) {
                                                val c = sg.corners.toMutableList()
                                                c[2 * freeCorner] = (sg.corners[2 * freeCorner] + total.x / (m.s * m.cw)).coerceIn(-0.5f, 0.5f)
                                                c[2 * freeCorner + 1] = (sg.corners[2 * freeCorner + 1] + total.y / (m.s * m.ch)).coerceIn(-0.5f, 0.5f)
                                                sg.copy(corners = c)
                                            } else sg
                                        }
                                        edit(start.copy(geometry = ng))
                                    }
                                    "draw" -> {
                                        val p = m.toCanvas(ch0.position)
                                        pts += p.x / m.cw; pts += p.y / m.ch
                                        val s = PenStroke(pts.toList(), penColor, penSize, penAlpha, highlighter)
                                        edit(start.copy(strokes = start.strokes + s))
                                    }
                                    "erase" -> {
                                        val p = m.toCanvas(ch0.position)
                                        if ((p - draft.last()).getDistance() * m.s > 3f) draft = draft + p
                                    }
                                    "focus" -> if (start.focus.shape == "circle" || start.focus.shape == "line") {
                                        val from = source(down.position); val to = source(ch0.position)
                                        if (from != null && to != null) edit(start.copy(focus = start.focus.copy(
                                            x = (start.focus.x + to.x - from.x).coerceIn(0f, 1f), y = (start.focus.y + to.y - from.y).coerceIn(0f, 1f),
                                        )))
                                    }
                                    "text" -> if (textId != null) {
                                        edit(start.copy(texts = start.texts.map {
                                            if (it.id != textId) it else it.copy(x = it.x + total.x / (m.s * m.cw), y = it.y + total.y / (m.s * m.ch))
                                        }))
                                    }
                                }
                            }
                            if (tool == "erase") {
                                val b0 = proxy; val inv = sourceNow
                                if (!multi && b0 != null && inv != null && draft.isNotEmpty()) {
                                    val out = ArrayList<Float>()
                                    for (p in draft) {
                                        val (x, y) = Homography.map(inv, p.x, p.y) ?: continue
                                        out += x / b0.width; out += y / b0.height
                                    }
                                    if (out.size >= 2) set(start.copy(heals = start.heals + Heal(out, eraseSize)))
                                }
                                draft = emptyList()
                            } else if (tool == "focus" && !moved && !multi && (start.focus.shape == "circle" || start.focus.shape == "line")) {
                                // A tap moves the focus there.
                                source(down.position)?.let { set(start.copy(focus = start.focus.copy(x = it.x.coerceIn(0f, 1f), y = it.y.coerceIn(0f, 1f)))) }
                            } else if (tool == "draw" && !moved && !multi) {
                                // A tap leaves a dot.
                                set(start.copy(strokes = start.strokes + PenStroke(pts.toList(), penColor, penSize, penAlpha, highlighter)))
                            } else done()
                        }
                    },
            ) {
                val bmp = if (comparing) proxy else toned
                val accent = Ink.accent
                Canvas(Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION") tonedVersion
                    val src = bmp ?: return@Canvas
                    val m = vmap
                    drawIntoCanvas { cc ->
                        val nc = cc.nativeCanvas
                        nc.save()
                        nc.translate(m.ox, m.oy)
                        nc.scale(m.s, m.s)
                        nc.translate(-m.region.l * m.cw, -m.region.t * m.ch)
                        nc.clipRect(m.region.l * m.cw, m.region.t * m.ch, m.region.r * m.cw, m.region.b * m.ch)
                        if (comparing) nc.drawBitmap(src, 0f, 0f, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        else {
                            EditRender.drawGeometry(nc, src, g, blur)
                            EditRender.drawOverlays(nc, doc, m.cw, m.ch, effCrop)
                        }
                        nc.restore()
                    }
                    if (comparing) return@Canvas
                    if (draft.isNotEmpty()) {
                        val red = Color(0xFFFF5A5F).copy(alpha = 0.55f)
                        val width = eraseSize * max(m.cw, m.ch) * m.s
                        if (draft.size == 1) m.toView(draft[0].x, draft[0].y).let { drawCircle(red, width / 2, it) }
                        else {
                            val path = Path()
                            draft.forEachIndexed { i, p -> val v = m.toView(p.x, p.y); if (i == 0) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y) }
                            drawPath(path, red, style = Stroke(width, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        }
                    }
                    if (tool == "focus" && (doc.focus.shape == "circle" || doc.focus.shape == "line")) {
                        val f = doc.focus
                        val full = EditMath.full(g, src.width.toFloat(), src.height.toFloat())
                        val long = max(src.width, src.height).toFloat()
                        val fx = f.x * src.width; val fy = f.y * src.height
                        fun view(x: Float, y: Float) = Homography.map(full, x, y)?.let { m.toView(it.first, it.second) }
                        val dash = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f)))
                        if (f.shape == "circle") {
                            val path = Path()
                            for (i in 0..48) {
                                val a = i / 48f * 2f * Math.PI.toFloat()
                                val v = view(fx + cos(a) * f.size * long, fy + sin(a) * f.size * long) ?: continue
                                if (path.isEmpty) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y)
                            }
                            drawPath(path, Color.White.copy(alpha = 0.85f), style = dash)
                        } else {
                            val a = Math.toRadians(f.angle.toDouble())
                            val dx = cos(a).toFloat() * long; val dy = sin(a).toFloat() * long
                            for (side in listOf(-1f, 1f)) {
                                val ox = -sin(a).toFloat() * f.size / 1.6f * long * side; val oy = cos(a).toFloat() * f.size / 1.6f * long * side
                                val p0 = view(fx + ox - dx, fy + oy - dy); val p1 = view(fx + ox + dx, fy + oy + dy)
                                if (p0 != null && p1 != null) drawLine(Color.White.copy(alpha = 0.85f), p0, p1, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f)))
                            }
                        }
                        view(fx, fy)?.let { drawCircle(Color.White, 5.dp.toPx(), it) }
                    }
                    if (framing) {
                        // Shade what the crop leaves out.
                        val tl = m.toView(effCrop.l * cw, effCrop.t * ch)
                        val br = m.toView(effCrop.r * cw, effCrop.b * ch)
                        val all0 = m.toView(0f, 0f); val all1 = m.toView(cw, ch)
                        val shade = Color.Black.copy(alpha = 0.55f)
                        drawRect(shade, all0, Size(all1.x - all0.x, tl.y - all0.y))
                        drawRect(shade, Offset(all0.x, br.y), Size(all1.x - all0.x, all1.y - br.y))
                        drawRect(shade, Offset(all0.x, tl.y), Size(tl.x - all0.x, br.y - tl.y))
                        drawRect(shade, Offset(br.x, tl.y), Size(all1.x - br.x, br.y - tl.y))
                        val wv = br.x - tl.x; val hv = br.y - tl.y
                        drawRect(Color.White.copy(alpha = 0.9f), tl, Size(wv, hv), style = Stroke(1.5.dp.toPx()))
                        val lines = if (tool == "crop") 3 else if (showGrid) 8 else 0
                        for (i in 1 until lines) {
                            val fx = tl.x + wv * i / lines; val fy = tl.y + hv * i / lines
                            drawLine(Color.White.copy(alpha = 0.45f), Offset(fx, tl.y), Offset(fx, br.y), 1.dp.toPx())
                            drawLine(Color.White.copy(alpha = 0.45f), Offset(tl.x, fy), Offset(br.x, fy), 1.dp.toPx())
                        }
                        if (tool == "crop") {
                            val l = 18.dp.toPx(); val sw = 4.dp.toPx(); val c = Color.White
                            drawLine(c, tl, tl + Offset(l, 0f), sw); drawLine(c, tl, tl + Offset(0f, l), sw)
                            drawLine(c, Offset(br.x, tl.y), Offset(br.x - l, tl.y), sw); drawLine(c, Offset(br.x, tl.y), Offset(br.x, tl.y + l), sw)
                            drawLine(c, Offset(tl.x, br.y), Offset(tl.x + l, br.y), sw); drawLine(c, Offset(tl.x, br.y), Offset(tl.x, br.y - l), sw)
                            drawLine(c, br, br - Offset(l, 0f), sw); drawLine(c, br, br - Offset(0f, l), sw)
                        }
                        if (tool == "perspective" && perspMode == "free") {
                            val q = EditMath.quad(g, cw, ch)
                            val path = Path()
                            for (i in 0 until 4) {
                                val v = m.toView(q[2 * i], q[2 * i + 1])
                                if (i == 0) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y)
                            }
                            path.close()
                            drawPath(path, accent, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
                            for (i in 0 until 4) {
                                val v = m.toView(q[2 * i], q[2 * i + 1])
                                drawCircle(Color.White, 11.dp.toPx(), v)
                                drawCircle(accent, 7.dp.toPx(), v)
                            }
                        }
                    }
                    // The chosen text gets a dashed frame.
                    if (tool == "text") {
                        val t = doc.texts.firstOrNull { it.id == selectedText }
                        if (t != null) {
                            val r = EditRender.textBox(t, m.cw, m.ch)
                            val c = m.toView(t.x * m.cw, t.y * m.ch)
                            withTransform({ translate(c.x, c.y); rotate(t.rotation, Offset.Zero) }) {
                                drawRect(
                                    Color.White, Offset(r.left * m.s, r.top * m.s), Size(r.width() * m.s, r.height() * m.s),
                                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))),
                                )
                            }
                        }
                    }
                }
                if (tool == "tune" && !comparing && proxy != null) {
                    val adj = adjustments.first { it.key == tuneKey }
                    Text(
                        "${adj.label} ${signed(doc.tone.get(tuneKey) * 100)}",
                        color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                            .clip(RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        },
    ) {
        if (proxy == null) {
            Hint(if (failed) "Could not open this photo" else "Opening…")
            return@EditorScaffold
        }
        when (tool) {
            "tune" -> {
                TileRow {
                    IconTile(Icons.Rounded.AutoFixHigh, "Auto", false) {
                        val px = proxyPx ?: return@IconTile
                        val auto = ColorMath.autoTone(px)
                        set(doc.copy(tone = auto.copy(filter = doc.tone.filter, filterAmount = doc.tone.filterAmount, vignette = doc.tone.vignette, grain = doc.tone.grain, sharpen = doc.tone.sharpen,
                            clarity = doc.tone.clarity, dehaze = doc.tone.dehaze, curve = doc.tone.curve, mixer = doc.tone.mixer)))
                    }
                    TileGap()
                    for (a in adjustments) {
                        IconTile(adjustIcon(a.key), a.label, tuneKey == a.key, changed = doc.tone.get(a.key) != 0f) { tuneKey = a.key }
                    }
                }
                val adj = adjustments.first { it.key == tuneKey }
                val v = doc.tone.get(tuneKey)
                EditSlider(
                    adj.label, signed(v * 100), v, if (adj.twoWay) -1f..1f else 0f..1f,
                    onChange = { edit(doc.copy(tone = doc.tone.with(tuneKey, it))) },
                    onDone = { done() },
                    onReset = { set(doc.copy(tone = doc.tone.with(tuneKey, 0f))) },
                    icon = adjustIcon(tuneKey),
                )
            }
            "filters" -> {
                val ids = listOf("none") + filterPresets.map { it.id }
                val names = listOf("Original") + filterPresets.map { it.name }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(112.dp)) {
                    itemsIndexed(ids) { i, id ->
                        val on = doc.tone.filter == id
                        Column(
                            Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable {
                                set(doc.copy(tone = doc.tone.copy(filter = id, filterAmount = if (on) doc.tone.filterAmount else 1f)))
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val thumb = filterThumbs.getOrNull(i)
                            Box(
                                Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))
                                    .border(if (on) 2.5.dp else 0.dp, if (on) Ink.accent else Color.Transparent, RoundedCornerShape(16.dp)),
                            ) {
                                if (thumb != null) Image(thumb, names[i], Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(names[i], color = if (on) Ink.accent else Ink.muted, fontSize = 10.5.sp, maxLines = 1)
                        }
                    }
                }
                if (doc.tone.filter != "none") {
                    EditSlider(
                        "Strength", "${(doc.tone.filterAmount * 100).roundToInt()}%", doc.tone.filterAmount, 0f..1f,
                        onChange = { edit(doc.copy(tone = doc.tone.copy(filterAmount = it))) }, onDone = { done() },
                        icon = Icons.Rounded.Opacity,
                    )
                }
            }
            "erase" -> ErasePanel(
                doc.heals.size, eraseSize, { eraseSize = it },
                onUndo = { set(doc.copy(heals = doc.heals.dropLast(1))) }, onClear = { set(doc.copy(heals = emptyList())) },
            )
            "focus" -> FocusPanel(doc.focus, { edit(doc.copy(focus = it)) }, { done() }, { set(doc.copy(focus = it)) }, onSubject = { focusSubject() })
            "curves" -> CurvePanel(doc.tone, spread, { edit(doc.copy(tone = it)) }, { done() }, { set(doc.copy(tone = it)) })
            "mixer" -> MixerPanel(doc.tone, { edit(doc.copy(tone = it)) }, { done() }, { set(doc.copy(tone = it)) })
            "crop" -> {
                TileRow {
                    for ((label, a) in aspects) {
                        val ratio = if (a < 0f) cw / ch else a
                        GraphicTile(label, g.aspect == a, onClick = {
                            val crop = if (a == 0f) g.crop else EditMath.cropForAspect(ratio, cw, ch, g.crop)
                            set(doc.copy(geometry = g.copy(aspect = a, crop = crop)))
                        }) { AspectShape(ratio, g.aspect == a) }
                    }
                }
                TileRow {
                    IconTile(Icons.Rounded.Rotate90DegreesCw, "Turn", false) { set(doc.copy(geometry = EditMath.turnClockwise(g))) }
                    IconTile(Icons.Rounded.Flip, "Mirror", g.flipH) { set(doc.copy(geometry = g.copy(flipH = !g.flipH))) }
                    IconTile(Icons.Rounded.Flip, "Upside", g.flipV, iconRotation = 90f) { set(doc.copy(geometry = g.copy(flipV = !g.flipV))) }
                    IconTile(Icons.Rounded.RestartAlt, "Reset", false, enabled = g.crop != Crop() || g.rot90 != 0 || g.flipH || g.flipV || g.rotate != 0f) {
                        set(doc.copy(geometry = g.copy(crop = Crop(), aspect = 0f, rot90 = 0, flipH = false, flipV = false, rotate = 0f)))
                    }
                }
                EditSlider(
                    "Straighten", "${"%.1f".format(g.rotate)}°", g.rotate, -Geometry.MAX_ROTATE..Geometry.MAX_ROTATE,
                    onChange = { edit(doc.copy(geometry = g.copy(rotate = (it * 10).roundToInt() / 10f))) }, onDone = { done() },
                    onReset = { set(doc.copy(geometry = g.copy(rotate = 0f))) }, icon = Icons.Rounded.Straighten,
                )
            }
            "perspective" -> {
                TileRow {
                    IconTile(Icons.Rounded.ViewInAr, "Tilt", perspMode == "tilt", changed = g.tiltX != 0f || g.tiltY != 0f) { perspMode = "tilt" }
                    IconTile(Icons.Rounded.RotateRight, "Rotate", perspMode == "rotate", changed = g.rotate != 0f) { perspMode = "rotate" }
                    IconTile(Icons.Rounded.OpenWith, "Scale", perspMode == "scale", changed = g.stretchX != 0f || g.stretchY != 0f) { perspMode = "scale" }
                    IconTile(Icons.Rounded.CropFree, "Free", perspMode == "free", changed = g.corners.any { it != 0f }) { perspMode = "free" }
                    TileGap()
                    IconTile(Icons.Rounded.AutoFixHigh, "Automatic", perspMode == "auto") { perspMode = "auto" }
                    IconTile(Icons.Rounded.FormatColorFill, "Fill", perspMode == "fill", changed = g.fill != Fill.Mirror) { perspMode = "fill" }
                    IconTile(Icons.Rounded.GridOn, "Grid", showGrid) { showGrid = !showGrid }
                    IconTile(Icons.Rounded.RestartAlt, "Reset", false, enabled = g.hasPerspective) { set(doc.copy(geometry = g.withoutPerspective())) }
                }
                when (perspMode) {
                    "tilt" -> {
                        EditSlider("Tilt up and down", "${"%.1f".format(g.tiltY)}°", g.tiltY, -Geometry.MAX_TILT..Geometry.MAX_TILT,
                            { edit(doc.copy(geometry = g.copy(tiltY = it))) }, { done() }, { set(doc.copy(geometry = g.copy(tiltY = 0f))) }, Icons.Rounded.SwapVert)
                        EditSlider("Tilt left and right", "${"%.1f".format(g.tiltX)}°", g.tiltX, -Geometry.MAX_TILT..Geometry.MAX_TILT,
                            { edit(doc.copy(geometry = g.copy(tiltX = it))) }, { done() }, { set(doc.copy(geometry = g.copy(tiltX = 0f))) }, Icons.Rounded.SwapHoriz)
                    }
                    "rotate" -> EditSlider("Rotate", "${"%.1f".format(g.rotate)}°", g.rotate, -Geometry.MAX_ROTATE..Geometry.MAX_ROTATE,
                        { edit(doc.copy(geometry = g.copy(rotate = it))) }, { done() }, { set(doc.copy(geometry = g.copy(rotate = 0f))) }, Icons.Rounded.RotateRight)
                    "scale" -> {
                        EditSlider("Stretch wide", "${signed(g.stretchX * 100)}%", g.stretchX, -Geometry.MAX_STRETCH..Geometry.MAX_STRETCH,
                            { edit(doc.copy(geometry = g.copy(stretchX = it))) }, { done() }, { set(doc.copy(geometry = g.copy(stretchX = 0f))) }, Icons.Rounded.UnfoldMore)
                        EditSlider("Stretch tall", "${signed(g.stretchY * 100)}%", g.stretchY, -Geometry.MAX_STRETCH..Geometry.MAX_STRETCH,
                            { edit(doc.copy(geometry = g.copy(stretchY = it))) }, { done() }, { set(doc.copy(geometry = g.copy(stretchY = 0f))) }, Icons.Rounded.Height)
                    }
                    "free" -> TileRow {
                        IconTile(Icons.Rounded.RestartAlt, "Corners", false, enabled = g.corners.any { it != 0f }) { set(doc.copy(geometry = g.copy(corners = Geometry.NO_CORNERS))) }
                    }
                    "auto" -> TileRow {
                        IconTile(Icons.Rounded.Straighten, "Level", false) { runAuto(AutoMode.Level) }
                        IconTile(Icons.Rounded.Apartment, "Upright", false) { runAuto(AutoMode.Upright) }
                        IconTile(Icons.Rounded.Transform, "Full", false) { runAuto(AutoMode.Full) }
                    }
                    else -> TileRow {
                        for (f in Fill.entries) {
                            val name = when (f) { Fill.Crop -> "Crop"; Fill.Stretch -> "Stretch"; else -> f.label }
                            GraphicTile(name, g.fill == f, onClick = { set(doc.copy(geometry = g.copy(fill = f))) }) { FillSample(f, g.fill == f) }
                        }
                    }
                }
            }
            "draw" -> {
                TileRow {
                    IconTile(Icons.Rounded.Edit, "Pen", !highlighter) { highlighter = false }
                    IconTile(Icons.Rounded.Highlight, "Marker", highlighter) { highlighter = true }
                    TileGap()
                    for (s in listOf(0.005f, 0.012f, 0.024f, 0.045f)) {
                        GraphicTile("", abs(penSize - s) < 0.001f, onClick = { penSize = s }) {
                            Box(Modifier.size((6 + s * 500).dp.coerceAtMost(30.dp)).clip(CircleShape).background(Color(penColor)))
                        }
                    }
                    TileGap()
                    IconTile(Icons.Rounded.Delete, "Clear", false, enabled = doc.strokes.isNotEmpty()) { set(doc.copy(strokes = emptyList())) }
                }
                Swatches(penColors, penColor) { penColor = it }
                EditSlider("Size", "${(penSize * 1000).roundToInt()}", penSize, 0.002f..0.06f, { penSize = it }, {}, icon = Icons.Rounded.LineWeight)
                EditSlider("Opacity", "${(penAlpha * 100).roundToInt()}%", penAlpha, 0.1f..1f, { penAlpha = it }, {}, icon = Icons.Rounded.Opacity)
            }
            else -> {
                val t = doc.texts.firstOrNull { it.id == selectedText }
                TileRow {
                    IconTile(Icons.Rounded.Add, "Add", false) {
                        scope.launch {
                            val text = overlays.askName("Add text", action = "Add", hint = "Your text") ?: return@launch
                            val item2 = TextItem(System.nanoTime(), text)
                            set(history.doc.copy(texts = history.doc.texts + item2))
                            selectedText = item2.id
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
                            GraphicTile(label, t.style == i, onClick = { set(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(style = i) else it })) }) {
                                TextStyleSample(i, Color(t.color))
                            }
                        }
                    }
                }
                if (t != null) {
                    Swatches(penColors, t.color) { c -> set(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(color = c) else it })) }
                    EditSlider("Size", "${(t.size * 1000).roundToInt()}", t.size, 0.015f..0.3f,
                        { v -> edit(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(size = v) else it })) }, { done() }, icon = Icons.Rounded.FormatSize)
                    EditSlider("Turn", "${t.rotation.roundToInt()}°", t.rotation, -180f..180f,
                        { v -> edit(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(rotation = v) else it })) }, { done() },
                        { set(doc.copy(texts = doc.texts.map { if (it.id == t.id) it.copy(rotation = 0f) else it })) }, Icons.Rounded.RotateRight)
                }
            }
        }
    }
}

/** What the photo's pixels depend on; the rest is drawn on top. */
private data class Work(val heals: List<Heal>, val tone: Tone, val focus: Focus, val subject: Mask?)

/** The icon for each adjustment. */
fun adjustIcon(key: String): ImageVector = when (key) {
    "exposure" -> Icons.Rounded.Exposure
    "brightness" -> Icons.Rounded.LightMode
    "contrast" -> Icons.Rounded.Contrast
    "highlights" -> Icons.Rounded.WbSunny
    "shadows" -> Icons.Rounded.DarkMode
    "saturation" -> Icons.Rounded.Palette
    "vibrance" -> Icons.Rounded.ColorLens
    "warmth" -> Icons.Rounded.Thermostat
    "tint" -> Icons.Rounded.Gradient
    "fade" -> Icons.Rounded.Opacity
    "sharpen" -> Icons.Rounded.Details
    "vignette" -> Icons.Rounded.Vignette
    "grain" -> Icons.Rounded.Grain
    "clarity" -> Icons.Rounded.Texture
    "dehaze" -> Icons.Rounded.Dehaze
    else -> Icons.Rounded.Tune
}

/** A small picture of what each fill does to the empty corners. */
@Composable
private fun FillSample(f: Fill, on: Boolean) {
    val accent = Ink.accent
    val edge = Ink.muted.copy(alpha = 0.5f)
    Canvas(Modifier.size(32.dp)) {
        val w = size.width; val h = size.height
        val photo = if (on) accent else Color(0xFF8FA6C8)
        val bg = when (f) {
            Fill.Black -> Color.Black
            Fill.White -> Color.White
            Fill.Blur -> photo.copy(alpha = 0.35f)
            Fill.Mirror, Fill.Stretch -> photo.copy(alpha = 0.6f)
            Fill.Crop -> Color.Transparent
        }
        drawRect(bg, Offset.Zero, Size(w, h))
        // A tilted photo in the middle.
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.12f); lineTo(w * 0.78f, h * 0.12f); lineTo(w * 0.92f, h * 0.88f); lineTo(w * 0.08f, h * 0.88f); close()
        }
        drawPath(path, photo)
        if (f == Fill.Crop) drawRect(Color.White, Offset(w * 0.24f, h * 0.2f), Size(w * 0.52f, h * 0.6f), style = Stroke(1.5.dp.toPx()))
        if (f == Fill.Stretch) for (k in 0..2) drawLine(Color.White.copy(alpha = 0.7f), Offset(w * (0.05f + k * 0.04f), h * 0.2f), Offset(w * (0.05f + k * 0.04f), h * 0.8f), 1.dp.toPx())
        drawRect(edge, Offset.Zero, Size(w, h), style = Stroke(1.dp.toPx()))
    }
}

/** "Aa" drawn in one of the text styles. */
@Composable
private fun TextStyleSample(style: Int, color: Color) {
    val light = (color.red * 0.3f + color.green * 0.59f + color.blue * 0.11f) > 0.5f
    val box = if (style == 2) Modifier.clip(RoundedCornerShape(6.dp)).background(if (light) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.85f)).padding(horizontal = 4.dp)
    else Modifier
    Text(
        "Aa", color = color, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, modifier = box,
        style = androidx.compose.ui.text.TextStyle(
            shadow = when (style) {
                1 -> androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 6f)
                3 -> androidx.compose.ui.graphics.Shadow(if (light) Color.Black else Color.White, Offset.Zero, 3f)
                else -> null
            },
        ),
    )
}

/** True when canvas point [p] lands on text [t]. */
private fun hitText(t: TextItem, p: Offset, cw: Float, ch: Float): Boolean {
    val r = EditRender.textBox(t, cw, ch)
    val dx = p.x - t.x * cw; val dy = p.y - t.y * ch
    val a = Math.toRadians(-t.rotation.toDouble())
    val x = (dx * cos(a) - dy * sin(a)).toFloat()
    val y = (dx * sin(a) + dy * cos(a)).toFloat()
    val slack = max(cw, ch) * 0.015f
    return x >= r.left - slack && x <= r.right + slack && y >= r.top - slack && y <= r.bottom + slack
}

@Suppress("unused")
private fun dist(a: Offset, b: Offset) = hypot(a.x - b.x, a.y - b.y)
