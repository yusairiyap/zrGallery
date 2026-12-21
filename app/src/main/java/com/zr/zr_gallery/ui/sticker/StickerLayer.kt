package com.zr.zr_gallery.ui.sticker

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.StickerBitmaps
import com.zr.zr_gallery.data.StickerPlacement
import com.zr.zr_gallery.data.defaultStickerSize
import com.zr.zr_gallery.data.stickerGroupOf
import com.zr.zr_gallery.ui.common.FitLabel
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Danger
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.ScreenHaze
import com.zr.zr_gallery.ui.glass.SheetAction
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Sticker edit mode, shared by the whole app. While it is on, every placed
 * sticker can be dragged, pinched to resize and turned, and a tap opens its
 * floating panel. [target] is where the Add button in the edit bar puts a
 * new sticker.
 */
object StickerEdit {
    var editing by mutableStateOf(false); private set
    var selected by mutableStateOf<String?>(null)
    var target by mutableStateOf<String?>(null); private set
    var targetName by mutableStateOf<String?>(null); private set
    /** Where the selected sticker is on screen, for its floating panel. */
    var anchor by mutableStateOf(Rect.Zero)
    /** A finger is moving a sticker: the panel steps aside. */
    var dragging by mutableStateOf(false)
    /** The home tab showing now; stickers live on the Albums tab (0). */
    var homeTab by mutableStateOf(0)

    fun start(surface: String? = target, name: String? = targetName) {
        editing = true
        if (surface != null) setTarget(surface, name)
    }

    fun setTarget(surface: String, name: String?) {
        target = surface
        targetName = name
    }

    fun stop() {
        editing = false
        selected = null
        dragging = false
    }
}

/**
 * Where stickers can be dropped while editing: each page (album page,
 * Albums tab) and the photos or cards on it, by their place on screen.
 * Filled only in edit mode.
 */
object StickerAnchors {
    val pages = HashMap<String, Rect>()
    val targets = HashMap<String, HashMap<String, Rect>>()

    /** The photo or card under [center] on [group]'s page, else the page itself. */
    fun drop(group: String, center: Offset): Pair<String, Rect>? {
        val hit = targets[group]?.entries?.filter { it.value.contains(center) }?.minByOrNull { it.value.width * it.value.height }
        if (hit != null) return hit.key to hit.value
        return pages[group]?.let { group to it }
    }
}

/**
 * Marks a photo or card as a place stickers can be dropped on, while edit
 * mode is on. [surface] is its own sticker surface, [group] its page.
 */
@Composable
fun rememberStickerTarget(surface: String, group: String): Modifier {
    if (!StickerEdit.editing) return Modifier
    DisposableEffect(surface, group) {
        onDispose { StickerAnchors.targets[group]?.remove(surface) }
    }
    return Modifier.onGloballyPositioned {
        StickerAnchors.targets.getOrPut(group) { HashMap() }[surface] = Rect(it.positionInWindow(), it.size.toSize())
    }
}

/** Sticker library choice: make a new sticker instead of using one. */
const val NEW_STICKER = "__new__"

/**
 * Every sticker placed on [surface], drawn over whatever is under it. It
 * takes no touches outside edit mode, so the screen below works as usual.
 * Stickers may sit partly outside this box ("hang over the edge") when
 * that setting is on; put the layer where nothing clips it.
 */
@Composable
fun StickerLayer(surface: String, modifier: Modifier = Modifier, name: String? = null) {
    val store = app.stickers
    val editing = StickerEdit.editing
    if (!store.show && !editing) return
    val placed = store.placements.filter { it.surface == surface }.sortedBy { it.z }
    val isPage = stickerGroupOf(surface) == surface
    // An empty page still has to say where it is, so stickers can be dropped on it.
    if (placed.isEmpty() && !(editing && isPage)) return
    var origin by remember { mutableStateOf(Offset.Zero) }
    if (isPage) DisposableEffect(surface) { onDispose { StickerAnchors.pages.remove(surface) } }
    BoxWithConstraints(
        modifier.onGloballyPositioned {
            origin = it.positionInWindow()
            if (isPage && editing) StickerAnchors.pages[surface] = Rect(origin, it.size.toSize())
        },
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        for (p in placed) {
            androidx.compose.runtime.key(p.id) { PlacedSticker(p, w, h, editing, name) { origin } }
        }
    }
}

@Composable
private fun PlacedSticker(p: StickerPlacement, w: Float, h: Float, editing: Boolean, surfaceName: String?, origin: () -> Offset) {
    val store = app.stickers
    val sticker = store.sticker(p.stickerId) ?: return
    val d = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val bmp by produceState(StickerBitmaps.cached(p.stickerId), p.stickerId, store.version) {
        value = StickerBitmaps.load(store, p.stickerId)
    }
    // While a finger is on it the sticker follows a draft; it is saved on release.
    var draft by remember { mutableStateOf<StickerPlacement?>(null) }
    val live = draft ?: p
    val current by rememberUpdatedState(p)
    val selected = editing && StickerEdit.selected == p.id
    val sw = (live.size * w).coerceAtLeast(8f)
    val sh = sw * sticker.aspect

    Box(
        Modifier
            .offset { IntOffset((live.x * w - sw / 2).roundToInt(), (live.y * h - sh / 2).roundToInt()) }
            .size(with(d) { sw.toDp() }, with(d) { sh.toDp() })
            .then(if (selected) Modifier.onGloballyPositioned { StickerEdit.anchor = it.boundsInWindow() } else Modifier)
            .then(
                if (!editing) Modifier else Modifier.pointerInput(p.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (StickerEdit.selected != current.id) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        StickerEdit.selected = current.id
                        StickerEdit.setTarget(stickerGroupOf(current.surface) ?: current.surface, surfaceName)
                        var work = current
                        var moved = false
                        fun range(v: Float) = v.coerceIn(-6f, 7f)
                        while (true) {
                            val e = awaitPointerEvent()
                            val pressed = e.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val zoom = e.calculateZoom()
                                val rot = e.calculateRotation()
                                val pan = e.calculatePan()
                                work = work.copy(
                                    size = (work.size * zoom).coerceIn(StickerPlacement.MIN_SIZE, StickerPlacement.MAX_SIZE),
                                    rotation = work.rotation + rot,
                                    x = range(work.x + pan.x / w),
                                    y = range(work.y + pan.y / h),
                                )
                                moved = true
                            } else {
                                val delta = pressed.first().positionChange()
                                if (delta != Offset.Zero) {
                                    work = work.copy(x = range(work.x + delta.x / w), y = range(work.y + delta.y / h))
                                    moved = true
                                }
                            }
                            e.changes.forEach { it.consume() }
                            if (moved) StickerEdit.dragging = true
                            draft = work
                        }
                        StickerEdit.dragging = false
                        if (moved) {
                            var result = work.copy(rotation = snapAngle(work.rotation))
                            // Dropped on a photo or card of this page, it sticks to that;
                            // dropped elsewhere on the page, it stays put on the page.
                            val group = stickerGroupOf(result.surface)
                            val center = origin() + Offset(result.x * w, result.y * h)
                            val drop = group?.let { StickerAnchors.drop(it, center) }
                            if (drop != null && drop.first != result.surface && drop.second.width > 0f && drop.second.height > 0f) {
                                val (surface, r) = drop
                                val top = store.placements.filter { it.surface == surface }.maxOfOrNull { it.z } ?: 0
                                result = result.copy(
                                    surface = surface,
                                    x = (center.x - r.left) / r.width,
                                    y = (center.y - r.top) / r.height,
                                    size = (result.size * w / r.width).coerceIn(StickerPlacement.MIN_SIZE, StickerPlacement.MAX_SIZE),
                                    z = top + 1,
                                )
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else if (!store.overEdges) {
                                result = result.copy(x = result.x.coerceIn(0f, 1f), y = result.y.coerceIn(0f, 1f))
                            }
                            store.update(result)
                        }
                        draft = null
                    }
                },
            )
            .graphicsLayer {
                rotationZ = live.rotation
                scaleX = if (live.flip) -1f else 1f
                alpha = store.opacity
            },
    ) {
        val image = bmp
        if (image != null) {
            if (store.shadow) {
                Image(
                    image, null, Modifier.fillMaxSize().offset(y = 3.dp)
                        .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(6.dp) else Modifier)
                        .graphicsLayer { alpha = if (Build.VERSION.SDK_INT >= 31) 0.45f else 0.22f },
                    contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(Color.Black),
                )
            }
            Image(image, sticker.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (editing) {
            val color = if (selected) Ink.accent else Color.White.copy(alpha = 0.55f)
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    color, style = Stroke((if (selected) 2 else 1).dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                )
            }
        }
    }
}

/** Turns that land within 4 degrees of a quarter turn snap onto it. */
private fun snapAngle(deg: Float): Float {
    val n = ((deg % 360f) + 360f) % 360f
    val q = (n / 90f).roundToInt() * 90f
    return if (kotlin.math.abs(n - q) < 4f) q % 360f else n
}

/**
 * The sticker edit bar and the selected sticker's floating panel, drawn
 * over every screen with the same frosted glass as menus and sheets.
 */
@Composable
fun StickerOverlay() {
    val nav = LocalNav.current
    val haze = ScreenHaze.states[nav.top.key]
    // Only over the screens stickers live on: an album page, or the Albums
    // tab. The sticker maker, the viewer and other tabs hide the bar and panel.
    val route = nav.top.route
    val onStickerScreen = route is Route.Album || (route is Route.Home && StickerEdit.homeTab == 0)
    CompositionLocalProvider(LocalHaze provides haze) {
        Box(Modifier.fillMaxSize()) {
            StickerEditBar(Modifier.align(Alignment.TopCenter), visible = onStickerScreen)
            val store = app.stickers
            val p = StickerEdit.selected?.let { id -> store.placements.firstOrNull { it.id == id } }
            if (onStickerScreen && StickerEdit.editing && p != null && !StickerEdit.dragging && StickerEdit.anchor != Rect.Zero) {
                StickerPanel(p, StickerEdit.anchor)
            }
        }
    }
}

/**
 * The quick floating panel over a selected sticker: the everyday actions in
 * one row of big buttons, the rest behind More, which grows the panel
 * upward like the photo selection bar.
 */
@Composable
private fun StickerPanel(p: StickerPlacement, anchor: Rect) {
    val store = app.stickers
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    var more by remember { mutableStateOf(false) }
    val gap = with(d) { 12.dp.roundToPx() }
    val minTop = with(d) { 64.dp.roundToPx() }
    Layout(
        content = {
            Glass(Modifier.widthIn(max = 380.dp), RoundedCornerShape(28.dp), strong = true) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedVisibility(
                        more,
                        enter = expandVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow), expandFrom = Alignment.Bottom) +
                            fadeIn(tween(220, delayMillis = 60)),
                        exit = shrinkVertically(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), shrinkTowards = Alignment.Bottom) +
                            fadeOut(tween(140)),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row {
                                PanelButton(Icons.Rounded.FlipToFront, "Front") { store.toFront(p.id) }
                                PanelButton(Icons.Rounded.FlipToBack, "Back") { store.toBack(p.id) }
                                PanelButton(Icons.Rounded.RestartAlt, "Reset") { store.update(p.reset(defaultStickerSize(p.surface))) }
                                PanelButton(Icons.Rounded.Check, "Done") { StickerEdit.selected = null }
                            }
                            PanelSlider("Size", p.size, StickerPlacement.MIN_SIZE..1.6f, p.id) { store.update(p.copy(size = it)) }
                            PanelSlider("Turn", ((p.rotation % 360f) + 360f) % 360f, 0f..360f, p.id) { store.update(p.copy(rotation = snapAngle(it))) }
                            Text(
                                if (p.surface.startsWith("tile:")) "Stuck to a photo · drag it off to move it" else "Drop it on a photo to stick it there",
                                color = Ink.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    Row {
                        PanelButton(Icons.Rounded.SwapHoriz, "Replace") {
                            scope.launch {
                                val pick = chooseSticker(overlays, nav, scope, "Replace with") ?: return@launch
                                if (pick == NEW_STICKER) makeSticker(nav, scope) { id -> store.update(p.copy(stickerId = id)) }
                                else store.update(p.copy(stickerId = pick))
                            }
                        }
                        PanelButton(Icons.Rounded.Flip, "Flip") { store.update(p.copy(flip = !p.flip)) }
                        PanelButton(Icons.Rounded.Edit, "Edit") { editSticker(nav, p.stickerId) }
                        PanelButton(Icons.Rounded.Delete, "Delete", danger = true) {
                            store.remove(p.id)
                            StickerEdit.selected = null
                        }
                        val turn by animateFloatAsState(if (more) 180f else 0f, tween(260), label = "more")
                        PanelButton(Icons.Rounded.KeyboardArrowUp, if (more) "Less" else "More", iconModifier = Modifier.rotate(turn)) { more = !more }
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, c ->
        val pl = measurables[0].measure(c.copy(minWidth = 0, minHeight = 0))
        layout(c.maxWidth, c.maxHeight) {
            val x = (anchor.center.x.roundToInt() - pl.width / 2).coerceIn(8, (c.maxWidth - pl.width - 8).coerceAtLeast(8))
            val above = anchor.top.roundToInt() - pl.height - gap
            val below = anchor.bottom.roundToInt() + gap
            val y = when {
                above >= minTop -> above
                below + pl.height <= c.maxHeight - 8 -> below
                else -> (c.maxHeight - pl.height - 24).coerceAtLeast(minTop)
            }
            pl.place(x, y)
        }
    }
}

@Composable
private fun PanelButton(icon: ImageVector, label: String, danger: Boolean = false, iconModifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        Modifier.width(68.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (danger) Danger else Ink.accent, modifier = Modifier.size(24.dp).then(iconModifier))
        Spacer(Modifier.height(2.dp))
        FitLabel(label, if (danger) Danger else Ink.onGlass)
    }
}

@Composable
private fun PanelSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, key: String, onDone: (Float) -> Unit) {
    var v by remember(key, value) { mutableStateOf(value) }
    Row(Modifier.width(320.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink.muted, fontSize = 12.5.sp, modifier = Modifier.width(40.dp))
        Slider(v, { v = it }, Modifier.weight(1f).height(36.dp), valueRange = range, onValueChangeFinished = { onDone(v) })
    }
}

/** A grey and white checkerboard, the usual "this part is see-through" pattern. */
@Composable
fun Checkerboard(modifier: Modifier = Modifier, cell: Float = 10f, dark: Boolean = false) {
    val a = if (dark) Color(0xFF2A2833) else Color(0xFFE9E9EE)
    val b = if (dark) Color(0xFF1E1C25) else Color(0xFFFFFFFF)
    Canvas(modifier) {
        val c = cell * density
        drawRect(b)
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else c
            while (x < size.width) {
                drawRect(a, Offset(x, y), Size(c, c))
                x += c * 2
            }
            y += c; row++
        }
    }
}

/** One sticker from the library on a small checkerboard tile. */
@Composable
fun StickerThumb(id: String, modifier: Modifier = Modifier, checker: Boolean = true) {
    val store = app.stickers
    val bmp by produceState<ImageBitmap?>(StickerBitmaps.cached(id), id, store.version) { value = StickerBitmaps.load(store, id) }
    Box(modifier.clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        if (checker) Checkerboard(Modifier.fillMaxSize(), cell = 6f, dark = com.zr.zr_gallery.ui.theme.LocalDark.current)
        if (store.sticker(id)?.animated == true) coil.compose.AsyncImage(
            store.animatedFile(id), null, Modifier.fillMaxSize().padding(6.dp),
            placeholder = bmp?.let { androidx.compose.ui.graphics.painter.BitmapPainter(it) }, contentScale = ContentScale.Fit,
        ) else bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) }
    }
}

/** Edit, rename or delete one sticker from the library. */
fun stickerActions(id: String, overlays: Overlays, nav: Nav, scope: CoroutineScope) {
    val store = app.stickers
    val s = store.sticker(id) ?: return
    val uses = store.placements.count { it.stickerId == id }
    overlays.actions(s.name, listOf(
        // An animation is finished once made; only stills keep their cut-out to work on.
        if (s.animated) SheetAction(Icons.Rounded.AutoAwesomeMotion, "Save to Pictures", "As an animated WebP") {
            scope.launch {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.animatedFile(id).takeIf { it.exists() }?.readBytes() }
                val ok = bytes != null && app.files.saveImage(bytes, "zrGallery_sticker_${System.currentTimeMillis()}.webp", "image/webp", "Pictures/zrGallery/Stickers") != null
                overlays.toast(if (ok) "Saved to Pictures/zrGallery/Stickers" else "Couldn't save it")
            }
        } else SheetAction(Icons.Rounded.Edit, "Edit sticker", "Change the cut-out, brush, edge or outline") { editSticker(nav, id) },
        SheetAction(Icons.Rounded.Tune, "Rename") {
            scope.launch { overlays.askName("Rename sticker", s.name)?.let { store.rename(id, it) } }
        },
        SheetAction(Icons.Rounded.Delete, "Delete sticker", if (uses > 0) "Also takes it off $uses place${if (uses == 1) "" else "s"}" else null, danger = true) {
            scope.launch { if (overlays.confirm("Delete \"${s.name}\"?")) store.delete(id) }
        },
    ))
}

/**
 * The sticker library as a sheet. Returns a sticker id, [NEW_STICKER] to make
 * one, or null. Hold a sticker to edit, rename or delete it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
suspend fun chooseSticker(overlays: Overlays, nav: Nav, scope: CoroutineScope, title: String = "Add a sticker"): String? = overlays.sheet { done ->
    val store = app.stickers
    SheetPanel {
        SheetTitle(title, if (store.library.isEmpty()) "Make your first sticker from any photo" else "Hold a sticker to edit or delete it")
        SheetRow(Icons.Rounded.AddPhotoAlternate, "Make a new sticker", "Cuts the subject out of one or more photos") { done(NEW_STICKER) }
        if (store.library.isNotEmpty()) {
            FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (s in store.library) {
                    androidx.compose.runtime.key(s.id) {
                        StickerThumb(
                            s.id,
                            Modifier.size(76.dp).combinedClickable(
                                onClick = { done(s.id) },
                                onLongClick = { stickerActions(s.id, overlays, nav, scope) },
                            ),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** At most this many photos go into one sticker. */
const val MAX_STICKER_PHOTOS = 4

/** Opens the sticker maker on [items] (photos only), as a new sticker. False when none are photos. */
fun openStickerMaker(nav: Nav, items: List<MediaItem>, onSaved: ((String) -> Unit)? = null): Boolean {
    val photos = items.filter { !it.isVideo }.take(MAX_STICKER_PHOTOS)
    if (photos.isEmpty()) return false
    nav.push(Route.StickerMaker(photos, onSaved = onSaved))
    return true
}

/** Opens the photo picker (one or more photos), then the sticker maker. [onSaved] gets the new sticker's id. */
fun makeSticker(nav: Nav, scope: CoroutineScope, onSaved: ((String) -> Unit)? = null) {
    nav.push(Route.Picker("Pick photos for your sticker", listOf(AlbumSource.photos(), AlbumSource.recent(), AlbumSource.favorites()), multiple = true) { picked ->
        // The picker closes itself right after this; open the maker once it has.
        scope.launch { openStickerMaker(nav, picked, onSaved) }
    })
}

/** Opens a saved sticker in the maker again. */
fun editSticker(nav: Nav, id: String) {
    nav.push(Route.StickerMaker(emptyList(), editId = id))
}

/** Picks or makes a sticker and sticks it on [surface], then turns edit mode on with it selected. */
fun addSticker(surface: String, name: String?, scope: CoroutineScope, overlays: Overlays, nav: Nav) {
    scope.launch {
        val pick = chooseSticker(overlays, nav, scope) ?: return@launch
        val place: (String) -> Unit = { id ->
            val p = app.stickers.place(id, surface)
            StickerEdit.start(stickerGroupOf(surface) ?: surface, name)
            StickerEdit.selected = p.id
            if (!app.stickers.show) app.stickers.setShow(true)
        }
        if (pick == NEW_STICKER) makeSticker(nav, scope, place) else place(pick)
    }
}

/**
 * The bar at the top while sticker edit mode is on: where stickers go, and
 * Add, Reset, Remove and Done for that page or card.
 */
@Composable
fun StickerEditBar(modifier: Modifier = Modifier, visible: Boolean = true) {
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val store = app.stickers
    AnimatedVisibility(
        StickerEdit.editing && visible, modifier,
        enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
    ) {
        Glass(Modifier.statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp).widthIn(max = 520.dp), RoundedCornerShape(28.dp), strong = true) {
            Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val target = StickerEdit.target
                val album = target?.startsWith("album:") == true
                val n = when {
                    target == null -> 0
                    album -> store.countInGroup(target)
                    else -> store.count(target)
                }
                Icon(Icons.Rounded.EmojiEmotions, null, tint = Ink.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Stickers", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        StickerEdit.targetName?.let { "$it · $n here" } ?: "Tap a sticker to change it",
                        color = Ink.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                BarButton(Icons.Rounded.Add, "Add") {
                    if (target != null) addSticker(target, StickerEdit.targetName, scope, overlays, nav)
                    else overlays.toast("Open an album, or hold an album card, to choose where")
                }
                BarButton(Icons.Rounded.RestartAlt, "Reset", enabled = n > 0) {
                    if (target != null) {
                        if (album) store.resetGroup(target) else store.resetSurface(target)
                        StickerEdit.selected = null
                    }
                }
                BarButton(Icons.Rounded.Delete, "Remove", enabled = n > 0, danger = true) {
                    if (target != null) scope.launch {
                        if (overlays.confirm("Remove the stickers here?", "They stay in your sticker library.", "Remove")) {
                            if (album) store.clearGroup(target) else store.clearSurface(target)
                            StickerEdit.selected = null
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier.clip(CircleShape).background(Ink.accent)
                        .clickable { StickerEdit.stop() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val tint = when {
        !enabled -> Ink.muted.copy(alpha = 0.5f)
        danger -> Danger
        else -> Ink.accent
    }
    Column(
        Modifier.width(56.dp).clip(RoundedCornerShape(20.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        FitLabel(label, if (enabled) Ink.onGlass else Ink.muted)
    }
}

/** Sends the library to WhatsApp as one sticker pack, after a confirm. */
suspend fun addStickersToWhatsApp(context: android.content.Context, overlays: Overlays, animated: Boolean? = null) {
    val store = app.stickers
    val wa = com.zr.zr_gallery.data.WhatsAppStickers
    val pkg = wa.installedPackage(context)
    if (pkg == null) { overlays.toast("WhatsApp isn't installed on this phone"); return }
    // Still and animated stickers go in separate packs: that's WhatsApp's rule.
    val moving = store.library.count { it.animated }
    val still = store.library.size - moving
    val kind = animated ?: when {
        moving == 0 -> false
        still == 0 -> true
        else -> overlays.sheet<Boolean> { done ->
            SheetPanel {
                SheetTitle("Send to WhatsApp", "WhatsApp keeps still and animated stickers in separate packs")
                SheetRow(Icons.Rounded.Edit, "Still stickers", "$still in the pack") { done(false) }
                SheetRow(Icons.Rounded.AutoAwesomeMotion, "Animated stickers", "$moving in the pack") { done(true) }
                Spacer(Modifier.height(8.dp))
            }
        } ?: return
    }
    val pack = wa.pack(kind)
    val n = if (kind) moving else still
    if (n < wa.MIN) {
        overlays.inform("Make a few more stickers", "WhatsApp needs at least ${wa.MIN} ${if (kind) "animated" else "still"} stickers in a pack. You have $n.")
        return
    }
    val sent = minOf(n, wa.MAX)
    val ok = overlays.confirm(
        "Add to WhatsApp?",
        "Sends your $sent newest stickers as the \"${pack.name}\" pack. WhatsApp asks you to confirm, and sending again updates the pack.",
        "Continue", danger = false,
    )
    if (!ok) return
    val count = try { wa.prepare(context, store, pack, store.library.filter { it.animated == kind }.map { it.id }) } catch (_: Exception) { 0 }
    if (count < wa.MIN) { overlays.toast("Could not prepare the stickers"); return }
    val result = com.zr.zr_gallery.data.ActivityBridge.startForResult(wa.addIntent(context, pkg, pack))
    val error = result?.data?.getStringExtra("validation_error")
    when {
        result == null -> overlays.toast("WhatsApp couldn't be opened")
        error != null -> overlays.inform("WhatsApp didn't take the pack", error)
    }
}

/** Subtitle for a "Stickers…" menu item: how many are there, or what stickers are. */
fun stickerMenuSubtitle(surface: String): String {
    val store = app.stickers
    val n = if (surface.startsWith("album:")) store.countInGroup(surface) else store.count(surface)
    return if (n == 0) "Add cut-out stickers here" else "$n here · move, add or change them"
}
