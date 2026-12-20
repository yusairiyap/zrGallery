package com.zr.zr_gallery.ui.sticker

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.StickerBitmaps
import com.zr.zr_gallery.data.StickerPlacement
import com.zr.zr_gallery.data.defaultStickerSize
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.glass.LocalOverlays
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
    if (placed.isEmpty()) return
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        if (w <= 0f || h <= 0f) return@BoxWithConstraints
        for (p in placed) {
            androidx.compose.runtime.key(p.id) { PlacedSticker(p, w, h, editing, name) }
        }
    }
}

@Composable
private fun PlacedSticker(p: StickerPlacement, w: Float, h: Float, editing: Boolean, surfaceName: String?) {
    val store = app.stickers
    val sticker = store.sticker(p.stickerId) ?: return
    val d = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val bmp by produceState(StickerBitmaps.cached(p.stickerId), p.stickerId) {
        value = StickerBitmaps.load(store, p.stickerId)
    }
    // While a finger is on it the sticker follows a draft; it is saved on release.
    var draft by remember { mutableStateOf<StickerPlacement?>(null) }
    val live = draft ?: p
    val current by rememberUpdatedState(p)
    val selected = editing && StickerEdit.selected == p.id
    val sw = (live.size * w).coerceAtLeast(8f)
    val sh = sw * sticker.aspect
    var bounds by remember { mutableStateOf(Rect.Zero) }

    fun clampPos(v: Float) = if (store.overEdges) v.coerceIn(-0.4f, 1.4f) else v.coerceIn(0f, 1f)

    Box(
        Modifier
            .offset { IntOffset((live.x * w - sw / 2).roundToInt(), (live.y * h - sh / 2).roundToInt()) }
            .size(with(d) { sw.toDp() }, with(d) { sh.toDp() })
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .then(
                if (!editing) Modifier else Modifier.pointerInput(p.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (StickerEdit.selected != current.id) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        StickerEdit.selected = current.id
                        StickerEdit.setTarget(current.surface, surfaceName)
                        var work = current
                        var moved = false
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
                                    x = clampPos(work.x + pan.x / w),
                                    y = clampPos(work.y + pan.y / h),
                                )
                                moved = true
                            } else {
                                val delta = pressed.first().positionChange()
                                if (delta != Offset.Zero) {
                                    work = work.copy(x = clampPos(work.x + delta.x / w), y = clampPos(work.y + delta.y / h))
                                    moved = true
                                }
                            }
                            e.changes.forEach { it.consume() }
                            draft = work
                        }
                        if (moved) store.update(work.copy(rotation = snapAngle(work.rotation)))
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
        if (selected) {
            val accent = Ink.accent
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    accent, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                )
            }
        } else if (editing) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                )
            }
        }
    }
    if (selected && draft == null) StickerPanel(p, bounds, surfaceName)
}

/** Turns that land within 4 degrees of a quarter turn snap onto it. */
private fun snapAngle(deg: Float): Float {
    val n = ((deg % 360f) + 360f) % 360f
    val q = (n / 90f).roundToInt() * 90f
    return if (kotlin.math.abs(n - q) < 4f) q % 360f else n
}

/** The quick floating panel over a selected sticker. */
@Composable
private fun StickerPanel(p: StickerPlacement, anchor: Rect, surfaceName: String?) {
    val store = app.stickers
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    val gap = with(d) { 12.dp.roundToPx() }
    val top = with(d) { 56.dp.roundToPx() }
    val provider = remember(anchor) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val cx = anchor.center.x.roundToInt()
                val x = (cx - popupContentSize.width / 2).coerceIn(8, (windowSize.width - popupContentSize.width - 8).coerceAtLeast(8))
                val above = anchor.top.roundToInt() - popupContentSize.height - gap
                val below = anchor.bottom.roundToInt() + gap
                val y = when {
                    above >= top -> above
                    below + popupContentSize.height <= windowSize.height - 8 -> below
                    else -> (windowSize.height - popupContentSize.height - 24).coerceAtLeast(top)
                }
                return IntOffset(x, y)
            }
        }
    }
    Popup(popupPositionProvider = provider, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        // A popup is its own window, so it can't blur the screen behind it; it uses the tinted glass.
        androidx.compose.runtime.CompositionLocalProvider(com.zr.zr_gallery.ui.glass.LocalHaze provides null) {
        Glass(Modifier.widthIn(max = 420.dp).padding(horizontal = 4.dp), RoundedCornerShape(22.dp), strong = true) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                // Scrolls sideways on narrow phones.
                Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    PanelButton(Icons.Rounded.SwapHoriz, "Replace") {
                        scope.launch {
                            val pick = chooseSticker(overlays, "Replace with") ?: return@launch
                            if (pick == NEW_STICKER) makeSticker(nav, scope) { id -> store.update(p.copy(stickerId = id)) }
                            else store.update(p.copy(stickerId = pick))
                        }
                    }
                    PanelButton(Icons.Rounded.Flip, "Flip") { store.update(p.copy(flip = !p.flip)) }
                    PanelButton(Icons.Rounded.Remove, "Smaller") { store.update(p.copy(size = (p.size / 1.15f).coerceAtLeast(StickerPlacement.MIN_SIZE))) }
                    PanelButton(Icons.Rounded.Add, "Bigger") { store.update(p.copy(size = (p.size * 1.15f).coerceAtMost(StickerPlacement.MAX_SIZE))) }
                    PanelButton(Icons.Rounded.FlipToFront, "Front") { store.toFront(p.id) }
                    PanelButton(Icons.Rounded.FlipToBack, "Back") { store.toBack(p.id) }
                    PanelButton(Icons.Rounded.RestartAlt, "Reset") { store.update(p.reset(defaultStickerSize(p.surface))) }
                    PanelButton(Icons.Rounded.Delete, "Delete", danger = true) {
                        store.remove(p.id)
                        StickerEdit.selected = null
                    }
                    PanelButton(Icons.Rounded.Check, "Close") { StickerEdit.selected = null }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Text("Size", color = Ink.muted, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    var size by remember(p.id, p.size) { mutableStateOf(p.size) }
                    Slider(
                        size, { size = it }, Modifier.weight(1f).height(30.dp),
                        valueRange = StickerPlacement.MIN_SIZE..1.6f,
                        onValueChangeFinished = { store.update(p.copy(size = size)) },
                    )
                    Spacer(Modifier.width(6.dp))
                    var turn by remember(p.id, p.rotation) { mutableStateOf(((p.rotation % 360f) + 360f) % 360f) }
                    Text("Turn", color = Ink.muted, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        turn, { turn = it }, Modifier.weight(1f).height(30.dp),
                        valueRange = 0f..360f,
                        onValueChangeFinished = { store.update(p.copy(rotation = snapAngle(turn))) },
                    )
                }
                Text(
                    "Drag to move, pinch to resize and turn" + (surfaceName?.let { " · $it" } ?: ""),
                    color = Ink.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun PanelButton(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (danger) com.zr.zr_gallery.ui.glass.Danger else Ink.accent, modifier = Modifier.size(21.dp))
        Text(label, color = Ink.onGlass, fontSize = 9.5.sp, maxLines = 1)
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
fun StickerThumb(id: String, modifier: Modifier = Modifier) {
    val store = app.stickers
    val bmp by produceState<ImageBitmap?>(StickerBitmaps.cached(id), id) { value = StickerBitmaps.load(store, id) }
    Box(modifier.clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Checkerboard(Modifier.fillMaxSize(), cell = 6f, dark = com.zr.zr_gallery.ui.theme.LocalDark.current)
        bmp?.let { Image(it, null, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) }
    }
}

/**
 * The sticker library as a sheet. Returns a sticker id, [NEW_STICKER] to make
 * one, or null. Hold a sticker to delete it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
suspend fun chooseSticker(overlays: Overlays, title: String = "Add a sticker"): String? = overlays.sheet { done ->
    val store = app.stickers
    val scope = rememberCoroutineScope()
    SheetPanel {
        SheetTitle(title, if (store.library.isEmpty()) "Make your first sticker from any photo" else "Hold a sticker to delete it")
        SheetRow(Icons.Rounded.AddPhotoAlternate, "Make a new sticker", "Cuts the subject out of a photo") { done(NEW_STICKER) }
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
                                onLongClick = {
                                    scope.launch {
                                        val uses = store.placements.count { it.stickerId == s.id }
                                        val msg = if (uses > 0) "It is also taken off the $uses place${if (uses == 1) "" else "s"} it is stuck on." else null
                                        if (overlays.confirm("Delete \"${s.name}\"?", msg)) store.delete(s.id)
                                    }
                                },
                            ),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Opens the photo picker, then the sticker maker. [onSaved] gets the new sticker's id. */
fun makeSticker(nav: Nav, scope: CoroutineScope, onSaved: ((String) -> Unit)? = null) {
    nav.push(Route.Picker("Pick a photo for your sticker", listOf(AlbumSource.photos(), AlbumSource.recent(), AlbumSource.favorites())) { picked ->
        val item = picked.firstOrNull { !it.isVideo } ?: return@Picker
        // The picker closes itself right after this; open the maker once it has.
        scope.launch { nav.push(Route.StickerMaker(item, onSaved)) }
    })
}

/** Picks or makes a sticker and sticks it on [surface], then turns edit mode on with it selected. */
fun addSticker(surface: String, name: String?, scope: CoroutineScope, overlays: Overlays, nav: Nav) {
    scope.launch {
        val pick = chooseSticker(overlays) ?: return@launch
        val place: (String) -> Unit = { id ->
            val p = app.stickers.place(id, surface)
            StickerEdit.start(surface, name)
            StickerEdit.selected = p.id
            if (!app.stickers.show) app.stickers.setShow(true)
        }
        if (pick == NEW_STICKER) makeSticker(nav, scope, place) else place(pick)
    }
}

/**
 * The bar at the top while sticker edit mode is on: where new stickers go,
 * Add, and Done.
 */
@Composable
fun StickerEditBar(modifier: Modifier = Modifier) {
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        StickerEdit.editing, modifier,
        enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
    ) {
        Glass(Modifier.statusBarsPadding().padding(top = 64.dp, start = 16.dp, end = 16.dp).widthIn(max = 460.dp), RoundedCornerShape(26.dp), strong = true) {
            Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEmotions, null, tint = Ink.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Editing stickers", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        StickerEdit.targetName?.let { "Adding to $it" } ?: "Tap a sticker to change it",
                        color = Ink.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val target = StickerEdit.target
                Box(
                    Modifier.clip(CircleShape).background(Ink.accent.copy(alpha = 0.16f))
                        .clickable {
                            if (target != null) addSticker(target, StickerEdit.targetName, scope, overlays, nav)
                            else overlays.toast("Open an album's menu, or hold an album card, to choose where")
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, null, tint = Ink.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", color = Ink.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                } }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.clip(CircleShape).background(Ink.accent)
                        .clickable { StickerEdit.stop() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) { Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                } }
            }
        }
    }
}

/** Menu label and action for a surface's stickers, used by album menus. */
fun stickerMenuSubtitle(surface: String): String {
    val n = app.stickers.count(surface)
    return if (n == 0) "Cut-out stickers you can place anywhere" else "$n here · drag, resize, flip"
}
