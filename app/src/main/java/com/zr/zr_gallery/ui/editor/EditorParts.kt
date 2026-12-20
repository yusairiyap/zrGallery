package com.zr.zr_gallery.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.HazeSource
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.glass.rememberScreenHaze
import com.zr.zr_gallery.ui.theme.Ink

/** One tool of an editor, shown as a tab. */
data class ToolDef(val id: String, val label: String, val icon: ImageVector)

/**
 * The frame both editors share: a top bar with back, undo, redo, compare
 * and save; the picture; and a frosted tool panel. On a wide screen
 * (tablet held sideways) the panel sits on the right, like Snapseed; on a
 * phone it sits under the picture.
 */
@Composable
fun EditorScaffold(
    title: String,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    canReset: Boolean,
    onResetAll: () -> Unit,
    onBack: () -> Unit,
    onCompare: ((Boolean) -> Unit)?,
    onSave: () -> Unit,
    canSave: Boolean,
    busy: String?,
    tools: List<ToolDef>,
    tool: String,
    onTool: (String) -> Unit,
    preview: @Composable BoxScope.() -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
) {
    val haze = rememberScreenHaze()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 700.dp
        val panelWidth = if (maxWidth >= 1000.dp) 380.dp else 330.dp
        val panelHeight = if (maxHeight < 640.dp) 168.dp else 214.dp
        HazeSource(haze, Modifier.fillMaxSize()) {
            AppBackdrop(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
        CompositionLocalProvider(LocalHaze provides haze) {
            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    EditorTopBar(title, canUndo, canRedo, onUndo, onRedo, canReset, onResetAll, onBack, onCompare, onSave, canSave)
                    Row(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
                        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 12.dp), content = preview)
                        Glass(
                            Modifier.width(panelWidth).fillMaxHeight().padding(end = 12.dp, bottom = 12.dp, top = 6.dp),
                            RoundedCornerShape(28.dp), strong = true,
                        ) {
                            Column(Modifier.fillMaxSize().padding(14.dp)) {
                                ToolTabs(tools, tool, onTool, wrap = true)
                                Spacer(Modifier.height(14.dp))
                                Column(
                                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp), content = panel,
                                )
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    EditorTopBar(title, canUndo, canRedo, onUndo, onRedo, canReset, onResetAll, onBack, onCompare, onSave, canSave)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), content = preview)
                    Glass(
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                            .widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                        RoundedCornerShape(26.dp), strong = true,
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
                            Column(
                                Modifier.fillMaxWidth().height(panelHeight).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp), content = panel,
                            )
                            Spacer(Modifier.height(8.dp))
                            ToolTabs(tools, tool, onTool, wrap = false)
                        }
                    }
                }
            }
            if (busy != null) {
                Glass(Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 360.dp), RoundedCornerShape(22.dp), strong = true) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(busy, color = Ink.onGlass)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTopBar(
    title: String,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    canReset: Boolean,
    onResetAll: () -> Unit,
    onBack: () -> Unit,
    onCompare: ((Boolean) -> Unit)?,
    onSave: () -> Unit,
    canSave: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) {
        val small = maxWidth < 400.dp
        val b: Dp = if (small) 38.dp else 44.dp
        val showTitle = maxWidth >= 460.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, size = b)
            Spacer(Modifier.width(10.dp))
            // On narrow phones the buttons get the room; the title only shows where it fits.
            if (showTitle) {
                Text(title, color = Ink.onGlass, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            } else Spacer(Modifier.weight(1f))
            GlassIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", { if (canUndo) onUndo() }, size = b, tint = if (canUndo) null else Ink.muted.copy(alpha = 0.5f))
            Spacer(Modifier.width(6.dp))
            GlassIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", { if (canRedo) onRedo() }, size = b, tint = if (canRedo) null else Ink.muted.copy(alpha = 0.5f))
            Spacer(Modifier.width(6.dp))
            GlassIconButton(Icons.Rounded.RestartAlt, "Reset all", { if (canReset) onResetAll() }, size = b, tint = if (canReset) null else Ink.muted.copy(alpha = 0.5f))
            if (onCompare != null) {
                Spacer(Modifier.width(6.dp))
                val cb by rememberUpdatedState(onCompare)
                Glass(
                    Modifier.size(b).pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            cb(true)
                            do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                            cb(false)
                        }
                    },
                    CircleShape, contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Compare, "Hold to see the original", tint = Ink.onGlass, modifier = Modifier.size(b * 0.5f)) }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(CircleShape).background(if (canSave) accent else accent.copy(alpha = 0.4f))
                    .clickable(enabled = canSave, onClick = onSave)
                    .padding(horizontal = if (small) 12.dp else 16.dp, vertical = 11.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, "Save", tint = Color.White, modifier = Modifier.size(18.dp))
                    if (!small) {
                        Spacer(Modifier.width(6.dp))
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTabs(tools: List<ToolDef>, tool: String, onTool: (String) -> Unit, wrap: Boolean) {
    if (wrap) {
        // Tablet panel: two rows of tools.
        val rows = tools.chunked((tools.size + 1) / 2)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in rows) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (t in r) ToolTab(t.icon, t.label, t.id == tool, Modifier.weight(1f)) { onTool(t.id) }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (t in tools) ToolTab(t.icon, t.label, t.id == tool, Modifier.width(70.dp)) { onTool(t.id) }
        }
    }
}

@Composable
fun ToolTab(icon: ImageVector, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Ink.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (on) Ink.accent else Ink.onGlass, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (on) Ink.accent else Ink.muted, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** A rounded choice chip with an optional icon. */
@Composable
fun Pill(label: String, on: Boolean, icon: ImageVector? = null, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.clip(CircleShape).background(if (on) Ink.accent.copy(alpha = 0.22f) else Ink.onGlass.copy(alpha = 0.07f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (on) Ink.accent else Ink.muted, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = if (!enabled) Ink.muted else if (on) Ink.accent else Ink.onGlass, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

/** A row of chips that scrolls sideways when it doesn't fit. */
@Composable
fun PillRow(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        content()
    }
}

/**
 * A slider with its value in a bubble and an optional reset. With an
 * [icon] the icon stands in for the title.
 */
@Composable
fun EditSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onReset: (() -> Unit)? = null,
    icon: ImageVector? = null,
) {
    Column {
        if (icon == null) Text(title, color = Ink.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, title, tint = Ink.muted, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
            }
            Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, onValueChangeFinished = onDone)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                valueText, color = Ink.onGlass, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(Ink.onGlass.copy(alpha = 0.08f)).padding(horizontal = 9.dp, vertical = 4.dp),
            )
            if (onReset != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.RestartAlt, "Reset $title", tint = Ink.muted,
                    modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onReset).padding(4.dp),
                )
            }
        }
    }
}

/** Colour dots to pick from. */
@Composable
fun Swatches(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (c in colors) {
            val on = c == selected
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                    .border(if (on) 3.dp else 1.dp, if (on) Ink.accent else Ink.muted.copy(alpha = 0.5f), CircleShape)
                    .clickable { onPick(c) },
            )
        }
    }
}

/** Small grey help text. */
@Composable
fun Hint(text: String) {
    Text(text, color = Ink.muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp))
}

/** "+12", "-5", "0". */
fun signed(v: Float): String {
    val n = Math.round(v)
    return if (n > 0) "+$n" else "$n"
}

val penColors: List<Int> = listOf(
    0xFFFFFFFF, 0xFF111111, 0xFFFF4D4F, 0xFFFF9F1C, 0xFFFFE14D, 0xFF3DDC84,
    0xFF2EC4F1, 0xFF3D7BFF, 0xFF9B5CFF, 0xFFFF5CA8, 0xFF8B5A2B, 0xFF9AA0A6,
).map { it.toInt() }

/** A frame of corner ticks, for showing where a crop is. */
@Composable
fun CornerTicks(modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier) {
        val l = 18.dp.toPx(); val sw = 3.dp.toPx()
        val w = size.width; val h = size.height
        drawLine(color, Offset(0f, 0f), Offset(l, 0f), sw); drawLine(color, Offset(0f, 0f), Offset(0f, l), sw)
        drawLine(color, Offset(w, 0f), Offset(w - l, 0f), sw); drawLine(color, Offset(w, 0f), Offset(w, l), sw)
        drawLine(color, Offset(0f, h), Offset(l, h), sw); drawLine(color, Offset(0f, h), Offset(0f, h - l), sw)
        drawLine(color, Offset(w, h), Offset(w - l, h), sw); drawLine(color, Offset(w, h), Offset(w, h - l), sw)
    }
}

/**
 * A square icon button with a small name under it, the main control of
 * every tool. [changed] puts a dot on it when its value isn't the default.
 */
@Composable
fun IconTile(
    icon: ImageVector,
    label: String,
    on: Boolean,
    modifier: Modifier = Modifier,
    changed: Boolean = false,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    onClick: () -> Unit,
) {
    Column(modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(17.dp))
                .background(if (on) Ink.accent.copy(alpha = 0.24f) else Ink.onGlass.copy(alpha = 0.07f))
                .border(if (on) 1.5.dp else 0.dp, if (on) Ink.accent.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(17.dp))
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon, label, tint = if (!enabled) Ink.muted.copy(alpha = 0.4f) else if (on) Ink.accent else Ink.onGlass,
                modifier = Modifier.size(25.dp).graphicsLayer { rotationZ = iconRotation },
            )
            if (changed) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(7.dp).clip(CircleShape).background(Ink.accent))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = if (on) Ink.accent else Ink.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A tile that shows a picture of its own (a shape, a colour, a sample) in place of an icon. */
@Composable
fun GraphicTile(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit, graphic: @Composable BoxScope.() -> Unit) {
    Column(modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(17.dp))
                .background(if (on) Ink.accent.copy(alpha = 0.24f) else Ink.onGlass.copy(alpha = 0.07f))
                .border(if (on) 1.5.dp else 0.dp, if (on) Ink.accent.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(17.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center, content = graphic,
        )
        Spacer(Modifier.height(4.dp))
        Text(label, color = if (on) Ink.accent else Ink.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A frame the shape of [ratio] (width / height); 0 draws a dashed square for "free". */
@Composable
fun AspectShape(ratio: Float, on: Boolean) {
    val c = if (on) Ink.accent else Ink.onGlass
    Canvas(Modifier.size(30.dp)) {
        val maxS = size.minDimension
        val (w, h) = when {
            ratio <= 0f -> maxS * 0.8f to maxS * 0.8f
            ratio >= 1f -> maxS to maxS / ratio
            else -> maxS * ratio to maxS
        }
        val tl = Offset((size.width - w) / 2f, (size.height - h) / 2f)
        drawRoundRect(
            c, tl, androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                2.dp.toPx(),
                pathEffect = if (ratio <= 0f) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 5f)) else null,
            ),
        )
    }
}

/** A row of tiles that scrolls sideways. */
@Composable
fun TileRow(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top,
    ) { content() }
}

/** A thin divider line between groups of tiles. */
@Composable
fun TileGap() {
    Box(Modifier.padding(horizontal = 2.dp, vertical = 10.dp).width(1.dp).height(36.dp).background(Ink.onGlass.copy(alpha = 0.15f)))
}
