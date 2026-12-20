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
        val panelHeight = if (maxHeight < 640.dp) 150.dp else 186.dp
        HazeSource(haze, Modifier.fillMaxSize()) {
            AppBackdrop(Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
        CompositionLocalProvider(LocalHaze provides haze) {
            if (wide) {
                Column(Modifier.fillMaxSize()) {
                    EditorTopBar(title, canUndo, canRedo, onUndo, onRedo, onBack, onCompare, onSave, canSave)
                    Row(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
                        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 12.dp), content = preview)
                        Glass(
                            Modifier.width(panelWidth).fillMaxHeight().padding(end = 12.dp, bottom = 12.dp, top = 6.dp),
                            RoundedCornerShape(28.dp), strong = true,
                        ) {
                            Column(Modifier.fillMaxSize().padding(10.dp)) {
                                ToolTabs(tools, tool, onTool, wrap = true)
                                Spacer(Modifier.height(6.dp))
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp), content = panel)
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    EditorTopBar(title, canUndo, canRedo, onUndo, onRedo, onBack, onCompare, onSave, canSave)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), content = preview)
                    Glass(
                        Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                            .widthIn(max = 640.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
                        RoundedCornerShape(26.dp), strong = true,
                    ) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                            Column(Modifier.fillMaxWidth().height(panelHeight).verticalScroll(rememberScrollState()).padding(horizontal = 6.dp), content = panel)
                            Spacer(Modifier.height(4.dp))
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
    onBack: () -> Unit,
    onCompare: ((Boolean) -> Unit)?,
    onSave: () -> Unit,
    canSave: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp)) {
        val small = maxWidth < 380.dp
        val b: Dp = if (small) 38.dp else 44.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, size = b)
            Spacer(Modifier.width(10.dp))
            Text(title, color = Ink.onGlass, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            GlassIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", { if (canUndo) onUndo() }, size = b, tint = if (canUndo) null else Ink.muted.copy(alpha = 0.5f))
            Spacer(Modifier.width(6.dp))
            GlassIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", { if (canRedo) onRedo() }, size = b, tint = if (canRedo) null else Ink.muted.copy(alpha = 0.5f))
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
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in rows) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (t in r) ToolTab(t.icon, t.label, t.id == tool, Modifier.weight(1f)) { onTool(t.id) }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (t in tools) ToolTab(t.icon, t.label, t.id == tool, Modifier.width(66.dp)) { onTool(t.id) }
        }
    }
}

@Composable
fun ToolTab(icon: ImageVector, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Ink.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (on) Ink.accent else Ink.onGlass, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) Ink.accent else Ink.onGlass, fontSize = 11.5.sp, maxLines = 1, textAlign = TextAlign.Center)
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

/** A titled slider with its value and an optional reset. */
@Composable
fun EditSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onReset: (() -> Unit)? = null,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Ink.onGlass, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = Ink.muted, fontSize = 13.sp)
            if (onReset != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.RestartAlt, "Reset $title", tint = Ink.muted,
                    modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onReset).padding(2.dp),
                )
            }
        }
        Box(Modifier.height(38.dp)) { Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, onValueChangeFinished = onDone) }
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
