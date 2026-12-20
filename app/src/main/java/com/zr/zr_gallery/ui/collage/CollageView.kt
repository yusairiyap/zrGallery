package com.zr.zr_gallery.ui.collage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Size as AndroidSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.Axis
import com.zr.zr_gallery.model.CollageNode
import com.zr.zr_gallery.model.CollageStyle
import com.zr.zr_gallery.model.NodePath
import com.zr.zr_gallery.model.at
import com.zr.zr_gallery.model.swap
import com.zr.zr_gallery.model.withRatio
import com.zr.zr_gallery.ui.common.FullImage
import com.zr.zr_gallery.ui.common.ThumbImage
import com.zr.zr_gallery.ui.common.VideoSurface
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.model.TileCrop
import com.zr.zr_gallery.model.swapSides
import com.zr.zr_gallery.model.turnSplit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.ScreenRotationAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** One tile's place on the canvas. */
class LeafBox(val path: NodePath, val id: String, val rect: Rect, val slot: String)

/** One split's draggable line. */
class LineBox(val path: NodePath, val axis: Axis, val area: Rect, val firstSize: Float, val available: Float, val gap: Float)

/** Works out where every tile and line goes inside [area]. */
fun layoutCollage(node: CollageNode, area: Rect, gap: Float): Pair<List<LeafBox>, List<LineBox>> {
    val leaves = mutableListOf<LeafBox>()
    val lines = mutableListOf<LineBox>()
    val seen = HashMap<String, Int>()
    fun walk(n: CollageNode, r: Rect, path: NodePath) {
        when (n) {
            is CollageNode.Leaf -> {
                val count = seen.getOrDefault(n.assetId, 0)
                seen[n.assetId] = count + 1
                leaves += LeafBox(path, n.assetId, r, "${n.assetId}#$count")
            }
            is CollageNode.Split -> {
                val horizontal = n.axis == Axis.Horizontal
                val total = if (horizontal) r.width else r.height
                val available = (total - gap).coerceAtLeast(1f)
                val first = available * n.ratio
                if (horizontal) {
                    walk(n.first, Rect(r.left, r.top, r.left + first, r.bottom), path + false)
                    walk(n.second, Rect(r.left + first + gap, r.top, r.right, r.bottom), path + true)
                } else {
                    walk(n.first, Rect(r.left, r.top, r.right, r.top + first), path + false)
                    walk(n.second, Rect(r.left, r.top + first + gap, r.right, r.bottom), path + true)
                }
                lines += LineBox(path, n.axis, r, first, available, gap)
            }
        }
    }
    walk(node, area, emptyList())
    return leaves to lines
}

/**
 * Draws a collage. With [interactive] the lines drag, tiles pinch-zoom,
 * a long press lifts a tile to drop it on another and swap them, and
 * videos play. Without it, a small still preview.
 */
@Composable
fun CollageCanvas(
    node: CollageNode,
    style: CollageStyle,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    editing: Boolean = false,
    crops: SnapshotStateMap<String, CropState>? = null,
    /** Saved crops for a still preview, when [crops] isn't given. */
    previewCrops: Map<String, TileCrop>? = null,
    unmuted: String? = null,
    controlsFor: String? = null,
    onChange: (CollageNode) -> Unit = {},
    onRemove: (NodePath) -> Unit = {},
    onTap: (leaf: LeafBox?, isVideo: Boolean) -> Unit = { _, _ -> },
    onMuteTap: (String) -> Unit = {},
    /** A line between tiles was tapped: the split's path and the line's middle, in window pixels. */
    onLineTap: (NodePath, Offset) -> Unit = { _, _ -> },
) {
    val lib = rememberLibrary()
    val d = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val gap = with(d) { style.gap.dp.toPx() }
        val (leaves, lines) = remember(node, w, h, gap) { layoutCollage(node, Rect(0f, 0f, w, h), gap) }
        val radius = style.radius.dp
        var lifted by remember { mutableStateOf<Pair<LeafBox, Offset>?>(null) }
        var origin by remember { mutableStateOf(Offset.Zero) }
        val current by rememberUpdatedState(node)
        val currentLeaves by rememberUpdatedState(leaves)
        val tap by rememberUpdatedState(onTap)
        val change by rememberUpdatedState(onChange)
        // While a line is being dragged, tiles follow at once; any other
        // change (swap, turn, even, rotate, a new layout) glides into place.
        val resizingUntil = remember { LongArray(1) }
        val snapPx = with(d) { 24.dp.toPx() }
        fun hit(p: Offset) = currentLeaves.firstOrNull { it.rect.contains(p) }

        val gestures = if (!interactive) Modifier else Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val leaf = hit(down.position)
                var outcome = "move"
                val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val e = awaitPointerEvent()
                        // A tap the line already took (its swap menu) is not a tile tap.
                        if (e.changes.none { it.pressed }) { outcome = if (e.changes.any { it.isConsumed }) "taken" else "up"; break }
                        if (e.changes.count { it.pressed } > 1) { outcome = "multi"; break }
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) { outcome = "move"; break }
                    }
                    true
                } == null
                when {
                    timedOut && leaf != null && crops != null -> {
                        // Lifted: follow the finger, drop on another tile to swap.
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        lifted = leaf to down.position
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) break
                            c.consume()
                            lifted = leaf to c.position
                        }
                        val target = lifted?.second?.let { hit(it) }
                        lifted = null
                        if (target != null && target.path != leaf.path) {
                            change(current.swap(leaf.path, target.path))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                    timedOut -> Unit
                    outcome == "up" -> {
                        val item = leaf?.let { lib.item(it.id) }
                        tap(leaf, item?.isVideo == true)
                    }
                    leaf != null && crops != null -> {
                        // The photo at its real proportions: drag to move it
                        // around inside the tile, pinch to zoom in or out to the
                        // whole picture.
                        val c = crops.getOrPut(leaf.slot) { CropState() }
                        val tile = leaf.rect.size
                        val cover = CropState.cover(tile, CropState.ratioOf(lib.item(leaf.id)))
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.changes.none { it.pressed }) break
                            val zoom = e.calculateZoom()
                            val pan = e.calculatePan()
                            val centroid = e.calculateCentroid().let { if (it == Offset.Unspecified) leaf.rect.center else it } - leaf.rect.center
                            if (zoom != 1f || pan != Offset.Zero) {
                                c.transform(tile, cover, centroid, zoom, pan)
                                e.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    }
                }
            }
        }

        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }.then(gestures)) {
            for (leaf in leaves) {
                key(leaf.slot) {
                    val item = lib.item(leaf.id)
                    val anim = remember { Animatable(leaf.rect, Rect.VectorConverter) }
                    LaunchedEffect(leaf.rect) {
                        val from = anim.targetValue
                        val t = leaf.rect
                        val jump = kotlin.math.abs(from.left - t.left) + kotlin.math.abs(from.top - t.top) +
                            kotlin.math.abs(from.right - t.right) + kotlin.math.abs(from.bottom - t.bottom)
                        if (jump < snapPx || System.currentTimeMillis() < resizingUntil[0]) anim.snapTo(t)
                        else anim.animateTo(t, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
                    }
                    val box = anim.value
                    val moving = anim.isRunning
                    val isLifted = lifted?.first?.slot == leaf.slot
                    val isTarget = lifted != null && !isLifted && lifted?.second?.let { leaf.rect.contains(it) } == true
                    Box(
                        Modifier
                            .zIndex(if (moving) 1f else 0f)
                            .offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }
                            .size(with(d) { box.width.toDp() }, with(d) { box.height.toDp() })
                            .graphicsLayer { alpha = if (isLifted) 0.35f else 1f }
                            .clip(RoundedCornerShape(radius)),
                    ) {
                        val saved = previewCrops?.get(leaf.slot)
                        val crop = crops?.get(leaf.slot) ?: saved?.let { remember(it) { CropState(it) } }
                        val ratio = CropState.ratioOf(item)
                        when {
                            item == null -> Box(Modifier.fillMaxSize().background(Color.Gray.copy(alpha = 0.25f)))
                            item.isVideo && interactive -> CollageVideo(
                                item, box.size, ratio, crop,
                                muted = unmuted != leaf.slot, showControls = controlsFor == leaf.slot, onMuteTap = { onMuteTap(leaf.slot) },
                            )
                            interactive && !item.isVideo && !item.isGif -> CroppedBox(box.size, ratio, crop) {
                                ThumbImage(item, 512, Modifier.fillMaxSize(), ContentScale.Crop)
                                FullImage(item, Modifier.fillMaxSize(), maxPx = 2048, contentScale = ContentScale.Crop)
                            }
                            else -> CroppedBox(box.size, ratio, crop) {
                                ThumbImage(item, if (interactive) 1024 else 384, Modifier.fillMaxSize(), ContentScale.Crop)
                            }
                        }
                        if (isTarget) Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.2f)).border(3.dp, accent, RoundedCornerShape(radius)))
                        if (interactive && editing) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp).clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    .clickable { onRemove(leaf.path) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Close, "Remove", tint = Color.White, modifier = Modifier.size(18.dp)) }
                            Icon(
                                Icons.Rounded.OpenWith, null, tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(18.dp),
                            )
                            if (crop != null && !crop.crop.isDefault) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(6.dp).size(28.dp).clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .clickable { crop.reset() },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.CropFree, "Reset zoom", tint = Color.White, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
            if (interactive) for (line in lines) {
                key("line", line.path) {
                    DividerHandle(line, editing, onTap = {
                        val horizontal = line.axis == Axis.Horizontal
                        val cx = if (horizontal) line.area.left + line.firstSize + line.gap / 2 else line.area.center.x
                        val cy = if (horizontal) line.area.center.y else line.area.top + line.firstSize + line.gap / 2
                        onLineTap(line.path, origin + Offset(cx, cy))
                    }) { r ->
                        resizingUntil[0] = System.currentTimeMillis() + 300
                        change(current.withRatio(line.path, r))
                    }
                }
            }
            lifted?.let { (leaf, at) ->
                val item = lib.item(leaf.id)
                if (item != null) {
                    val size = 120.dp
                    val px = with(d) { size.toPx() }
                    ThumbImage(
                        item, 384,
                        Modifier.offset { IntOffset((at.x - px / 2).roundToInt(), (at.y - px / 2).roundToInt()) }
                            .size(size).graphicsLayer { alpha = 0.85f }.shadow(12.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)),
                        ContentScale.Crop,
                    )
                }
            }
        }
    }
}

/** The photo at its own proportions, covering the tile, then zoomed and moved by [crop]. */
@Composable
private fun CroppedBox(tile: Size, ratio: Float, crop: CropState?, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val cover = CropState.cover(tile, ratio)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.requiredSize(with(d) { cover.width.toDp() }, with(d) { cover.height.toDp() })
                .graphicsLayer {
                    if (crop != null) {
                        val z = crop.zoomIn(tile, cover)
                        val o = crop.offset(tile, cover)
                        scaleX = z; scaleY = z
                        translationX = o.x; translationY = o.y
                    }
                },
        ) { content() }
    }
}

/** First photo on one side of a split, for the swap menu. */
private fun firstLeaf(n: CollageNode): String = when (n) {
    is CollageNode.Leaf -> n.assetId
    is CollageNode.Split -> firstLeaf(n.first)
}

/**
 * The small frosted menu that opens when a line between tiles is tapped:
 * both sides with a swap button between them, plus an even split and a
 * turn. Tapping a side that is one photo replaces that photo. [at] is the
 * line's middle in the parent's (window) pixels.
 */
@Composable
fun DividerMenu(
    path: NodePath,
    root: CollageNode,
    at: Offset,
    onDismiss: () -> Unit,
    onSwap: () -> Unit,
    onEven: () -> Unit,
    onTurn: () -> Unit,
    onReplace: (side: Boolean) -> Unit,
    panelModifier: Modifier = Modifier,
) {
    val split = root.at(path) as? CollageNode.Split ?: return
    var swaps by remember { mutableStateOf(0) }
    val spin by animateFloatAsState(swaps * 180f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "spin")
    val swap = { swaps++; onSwap() }
    val lib = rememberLibrary()
    val horizontal = split.axis == Axis.Horizontal
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        androidx.compose.ui.layout.Layout(
            content = {
                com.zr.zr_gallery.ui.glass.Glass(
                    panelModifier.pointerInput(Unit) { detectTapGestures { } },
                    RoundedCornerShape(26.dp), strong = true,
                ) {
                    Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SwitchingThumb(split.first, horizontal, true) { SideThumb(it, lib, if (horizontal) "Left" else "Top") { onReplace(false) } }
                            Spacer(Modifier.width(12.dp))
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClick = swap),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (horizontal) Icons.Rounded.SwapHoriz else Icons.Rounded.SwapVert, "Swap sides", tint = Color.White,
                                    modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = spin },
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            SwitchingThumb(split.second, horizontal, false) { SideThumb(it, lib, if (horizontal) "Right" else "Bottom") { onReplace(true) } }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MenuChip(if (horizontal) Icons.Rounded.SwapHoriz else Icons.Rounded.SwapVert, "Swap", swap)
                            MenuChip(Icons.Rounded.VerticalSplit, "Even", onEven)
                            MenuChip(Icons.Rounded.ScreenRotationAlt, "Turn", onTurn)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Tap a photo to replace it", color = com.zr.zr_gallery.ui.theme.Ink.muted, fontSize = 12.sp)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { ms, c ->
            val p = ms[0].measure(c.copy(minWidth = 0, minHeight = 0))
            layout(c.maxWidth, c.maxHeight) {
                val x = (at.x.roundToInt() - p.width / 2).coerceIn(margin, (c.maxWidth - p.width - margin).coerceAtLeast(margin))
                val y = (at.y.roundToInt() - p.height / 2).coerceIn(margin * 6, (c.maxHeight - p.height - margin * 6).coerceAtLeast(margin * 6))
                p.place(x, y)
            }
        }
    }
}

/** A side of the swap menu that slides across when the two sides trade places. */
@Composable
private fun SwitchingThumb(n: CollageNode, horizontal: Boolean, leading: Boolean, content: @Composable (CollageNode) -> Unit) {
    AnimatedContent(
        n, contentKey = { firstLeaf(it) + "/" + it.leafCount },
        transitionSpec = {
            // The new picture comes in from the other side, the old one leaves towards it.
            val dir = if (leading) 1 else -1
            val enter = if (horizontal) slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it * dir } else slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it * dir }
            val exit = if (horizontal) slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it * dir } else slideOutVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it * dir }
            (enter + fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith (exit + fadeOut() + scaleOut(targetScale = 0.85f))
        },
        label = "side",
    ) { content(it) }
}

@Composable
private fun SideThumb(n: CollageNode, lib: com.zr.zr_gallery.data.Library, label: String, onReplace: () -> Unit) {
    val single = n is CollageNode.Leaf
    val item = lib.item(firstLeaf(n))
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(80.dp).clip(RoundedCornerShape(18.dp)).background(com.zr.zr_gallery.ui.theme.Ink.onGlass.copy(alpha = 0.08f))
                .border(1.5.dp, com.zr.zr_gallery.ui.theme.Ink.muted.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .clickable(enabled = single, onClick = onReplace),
        ) {
            if (item != null) ThumbImage(item, 192, Modifier.fillMaxSize(), ContentScale.Crop)
            if (!single) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 1.dp),
                ) { Text("${n.leafCount}", color = Color.White, fontSize = 11.sp) }
            } else {
                Icon(
                    Icons.Rounded.Autorenew, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(16.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = com.zr.zr_gallery.ui.theme.Ink.muted, fontSize = 12.sp)
    }
}

@Composable
private fun MenuChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(com.zr.zr_gallery.ui.theme.Ink.accent.copy(alpha = 0.14f)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = com.zr.zr_gallery.ui.theme.Ink.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = com.zr.zr_gallery.ui.theme.Ink.onGlass, fontSize = 13.sp)
    }
}

@Composable
private fun DividerHandle(line: LineBox, editing: Boolean, onTap: () -> Unit, onRatio: (Float) -> Unit) {
    val d = LocalDensity.current
    val touch = with(d) { 28.dp.toPx() }
    val horizontal = line.axis == Axis.Horizontal
    var first by remember { mutableFloatStateOf(line.firstSize) }
    first = line.firstSize
    val current by rememberUpdatedState(line)
    val x = if (horizontal) line.area.left + line.firstSize + line.gap / 2 - touch / 2 else line.area.left
    val y = if (horizontal) line.area.top else line.area.top + line.firstSize + line.gap / 2 - touch / 2
    val w = if (horizontal) touch else line.area.width
    val h = if (horizontal) line.area.height else touch
    Box(
        Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) }
            .pointerInput(horizontal) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val l = current
                    val delta = if (horizontal) drag.x else drag.y
                    first += delta
                    onRatio((first / l.available).coerceIn(0.12f, 0.88f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer { alpha = if (editing) 1f else 0f }
                .size(if (horizontal) 6.dp else 44.dp, if (horizontal) 44.dp else 6.dp)
                .shadow(8.dp, RoundedCornerShape(6.dp)).background(Color.White, RoundedCornerShape(6.dp)),
        )
    }
}

/** A collage video: plays on a loop, muted unless picked, with a small seek bar when asked. */
@Composable
private fun CollageVideo(item: MediaItem, tile: Size, ratio: Float, crop: CropState?, muted: Boolean, showControls: Boolean, onMuteTap: () -> Unit) {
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
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    var position by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    LaunchedEffect(showControls) {
        while (showControls) { position = player.currentPosition; playing = player.isPlaying; delay(200) }
    }
    Box(Modifier.fillMaxSize()) {
        CroppedBox(tile, ratio, crop) { VideoSurface(player, Modifier.fillMaxSize(), crop = true, fallback = item) }
        Box(
            Modifier.align(Alignment.TopStart).padding(6.dp).size(30.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onMuteTap),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (muted) "Sound on" else "Mute",
                tint = Color.White, modifier = Modifier.size(17.dp))
        }
        if (showControls) {
            val duration = player.duration.takeIf { it > 0 } ?: item.durationMs.coerceAtLeast(1)
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.5f))
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White,
                    modifier = Modifier.size(28.dp).clip(CircleShape).clickable {
                        if (player.isPlaying) player.pause() else player.play(); playing = player.isPlaying
                    }.padding(3.dp),
                )
                Spacer(Modifier.width(6.dp))
                SeekLine(position.toFloat() / duration, Modifier.weight(1f).height(28.dp)) { f ->
                    val to = (f * duration).toLong(); player.seekTo(to); position = to
                }
            }
        }
    }
}

@Composable
private fun SeekLine(fraction: Float, modifier: Modifier, onSeek: (Float) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                onSeek((down.position.x / size.width).coerceIn(0f, 1f))
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    c.consume()
                    onSeek((c.position.x / size.width).coerceIn(0f, 1f))
                }
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)))
        Box(Modifier.width(maxWidth * fraction.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(accent))
    }
}

/** Small layout preview: one rounded block per tile. */
@Composable
fun LayoutThumb(node: CollageNode, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier) {
        val d = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val gap = with(d) { 3.dp.toPx() }
        val leaves = remember(node, w, h) { layoutCollage(node, Rect(0f, 0f, w, h), gap).first }
        for (leaf in leaves) {
            Box(
                Modifier.offset { IntOffset(leaf.rect.left.roundToInt(), leaf.rect.top.roundToInt()) }
                    .size(with(d) { leaf.rect.width.toDp() }, with(d) { leaf.rect.height.toDp() })
                    .background(accent.copy(alpha = 0.6f), RoundedCornerShape(5.dp)),
            )
        }
    }
}

/**
 * Draws the collage into a PNG at three times the on-screen size. Videos
 * show their cover frame, and tiles keep the zoom they had on screen.
 */
suspend fun renderCollage(
    context: Context,
    node: CollageNode,
    style: CollageStyle,
    widthDp: Float,
    heightDp: Float,
    background: Int,
    crops: Map<String, CropState>,
    screenDensity: Float,
): ByteArray = withContext(Dispatchers.IO) {
    val scale = 3f
    val w = (widthDp * scale).roundToInt().coerceAtLeast(1)
    val h = (heightDp * scale).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(background)
    val gap = style.gap * scale
    val (leaves, _) = layoutCollage(node, Rect(gap, gap, w - gap, h - gap), gap)
    val lib = app.repo.library.value
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    for (leaf in leaves) {
        val item = lib.item(leaf.id) ?: continue
        val r = RectF(leaf.rect.left, leaf.rect.top, leaf.rect.right, leaf.rect.bottom)
        val need = max(r.width(), r.height()).roundToInt().coerceIn(64, 2400)
        val src = try {
            context.contentResolver.loadThumbnail(item.uri, AndroidSize(need, need), null)
        } catch (_: Exception) { null } ?: continue
        canvas.save()
        val clip = Path().apply { addRoundRect(r, style.radius * scale, style.radius * scale, Path.Direction.CW) }
        canvas.clipPath(clip)
        // Cover the tile like on screen, then the tile's own zoom and move.
        // The crop is kept as shares of the picture, so it fits any size.
        val tile = Size(r.width(), r.height())
        val cover = CropState.cover(tile, src.width.toFloat() / src.height)
        val crop = crops[leaf.slot]
        val z = crop?.zoomIn(tile, cover) ?: 1f
        val o = crop?.offset(tile, cover) ?: Offset.Zero
        val k = cover.width * z / src.width
        val m = Matrix()
        m.postScale(k, k)
        m.postTranslate(r.centerX() - src.width * k / 2 + o.x, r.centerY() - src.height * k / 2 + o.y)
        canvas.drawBitmap(src, m, paint)
        canvas.restore()
        src.recycle()
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    @Suppress("UNUSED_EXPRESSION") screenDensity
    out.toByteArray()
}
