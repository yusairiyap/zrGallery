package com.zr.zr_gallery.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.model.ColorMath
import com.zr.zr_gallery.model.Focus
import com.zr.zr_gallery.model.Tone
import com.zr.zr_gallery.model.mixerColours
import com.zr.zr_gallery.ui.theme.Ink
import kotlin.math.abs
import kotlin.math.roundToInt

/** Ready-made curves. */
private val curves = listOf(
    "Contrast" to listOf(0f, 0.18f, 0.5f, 0.82f, 1f), "Strong" to listOf(0f, 0.11f, 0.5f, 0.89f, 1f),
    "Soft" to listOf(0.07f, 0.31f, 0.52f, 0.72f, 0.94f), "Matte" to listOf(0.14f, 0.24f, 0.5f, 0.78f, 0.95f),
    "Lift" to listOf(0f, 0.34f, 0.62f, 0.83f, 1f), "Moody" to listOf(0f, 0.15f, 0.36f, 0.64f, 0.93f),
    "Negative" to listOf(1f, 0.75f, 0.5f, 0.25f, 0f),
)

/** How the photo's brightness is spread, 64 steps, the tallest 1. */
fun histogram(px: IntArray): FloatArray {
    val n = IntArray(64)
    var i = 0
    while (i < px.size) {
        val c = px[i]
        n[(((c shr 16) and 255) * 54 + ((c shr 8) and 255) * 183 + (c and 255) * 19 shr 8).coerceIn(0, 255) / 4]++
        i += 7
    }
    // The two ends often tower over the rest (a white wall, a black frame), so they don't set the scale.
    val top = (1 until 63).maxOf { n[it] }.coerceAtLeast(1)
    return FloatArray(64) { (n[it].toFloat() / top).coerceAtMost(1f) }
}

/** The Curves tool: drag five points to change how dark and light parts come out. */
@Composable
fun CurvePanel(tone: Tone, spread: FloatArray?, onEdit: (Tone) -> Unit, onDone: () -> Unit, onSet: (Tone) -> Unit) {
    val now by rememberUpdatedState(tone)
    val edit by rememberUpdatedState(onEdit)
    val done by rememberUpdatedState(onDone)
    val accent = Ink.accent
    val ink = Ink.onGlass
    Canvas(
        Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.28f))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val pad = 14.dp.toPx()
                    val w = size.width - 2 * pad; val h = size.height - 2 * pad
                    val i = ((down.position.x - pad) / w * 4).roundToInt().coerceIn(0, 4)
                    val start = now.curve[i]
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                        c.consume()
                        val v = (start - (c.position.y - down.position.y) / h).coerceIn(0f, 1f)
                        edit(now.copy(curve = now.curve.toMutableList().also { it[i] = v }))
                    }
                    done()
                }
            },
    ) {
        val pad = 14.dp.toPx()
        val w = size.width - 2 * pad; val h = size.height - 2 * pad
        if (spread != null) for (k in spread.indices) {
            val bw = w / spread.size
            drawRect(ink.copy(alpha = 0.13f), Offset(pad + k * bw, pad + h * (1 - spread[k])), Size(bw, h * spread[k]))
        }
        for (k in 0..4) {
            drawLine(ink.copy(alpha = 0.12f), Offset(pad + w * k / 4, pad), Offset(pad + w * k / 4, pad + h), 1.dp.toPx())
            drawLine(ink.copy(alpha = 0.12f), Offset(pad, pad + h * k / 4), Offset(pad + w, pad + h * k / 4), 1.dp.toPx())
        }
        drawLine(ink.copy(alpha = 0.25f), Offset(pad, pad + h), Offset(pad + w, pad), 1.dp.toPx())
        val table = ColorMath.curveTable(tone.curve)
        val path = Path()
        for (k in 0..255 step 3) {
            val x = pad + w * k / 255f; val y = pad + h * (1 - table[k])
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, accent, style = Stroke(2.5.dp.toPx()))
        for (k in 0..4) {
            val c = Offset(pad + w * k / 4, pad + h * (1 - tone.curve[k]))
            drawCircle(Color.White, 7.dp.toPx(), c)
            drawCircle(accent, 4.5.dp.toPx(), c)
        }
    }
    PillRow {
        Pill("Reset", false, Icons.Rounded.RestartAlt, enabled = tone.hasCurve) { onSet(tone.copy(curve = Tone.FLAT_CURVE)) }
        for ((name, c) in curves) Pill(name, tone.curve == c) { onSet(tone.copy(curve = if (tone.curve == c) Tone.FLAT_CURVE else c)) }
    }
}

/** The Colours tool: change one colour of the photo and leave the others alone. */
@Composable
fun MixerPanel(tone: Tone, onEdit: (Tone) -> Unit, onDone: () -> Unit, onSet: (Tone) -> Unit) {
    var which by remember { mutableIntStateOf(5) }
    fun with(o: Int, v: Float) = tone.copy(mixer = tone.mixer.toMutableList().also { it[which * 3 + o] = v })
    TileRow {
        for ((i, c) in mixerColours.withIndex()) {
            val changed = (0..2).any { tone.mixer[i * 3 + it] != 0f }
            GraphicTile(if (changed) "${c.name} •" else c.name, which == i, onClick = { which = i }) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(c.argb)))
            }
        }
        TileGap()
        IconTile(Icons.Rounded.RestartAlt, "Reset", false, enabled = tone.hasMix) { onSet(tone.copy(mixer = Tone.NO_MIX)) }
    }
    val icons = listOf(Icons.Rounded.Palette, Icons.Rounded.Opacity, Icons.Rounded.LightMode)
    for ((o, name) in listOf("Shade", "Strength", "Lightness").withIndex()) {
        val v = tone.mixer[which * 3 + o]
        EditSlider("${mixerColours[which].name} $name", signed(v * 100), v, -1f..1f, { onEdit(with(o, it)) }, onDone, { onSet(with(o, 0f)) }, icons[o])
    }
}

/** The Focus tool: keep one part and blur, darken or drain the colour from the rest. */
@Composable
fun FocusPanel(focus: Focus, onEdit: (Focus) -> Unit, onDone: () -> Unit, onSet: (Focus) -> Unit, onSubject: () -> Unit) {
    TileRow {
        IconTile(Icons.Rounded.Block, "Off", focus.shape == "none") { onSet(focus.copy(shape = "none")) }
        IconTile(Icons.Rounded.PersonOutline, "Subject", focus.shape == "subject") { onSubject() }
        IconTile(Icons.Rounded.RadioButtonUnchecked, "Circle", focus.shape == "circle") { onSet(focus.copy(shape = "circle")) }
        IconTile(Icons.Rounded.HorizontalRule, "Line", focus.shape == "line") { onSet(focus.copy(shape = "line")) }
        if (focus.shape != "none") {
            TileGap()
            IconTile(Icons.Rounded.BlurOn, "Blur", focus.effect == "blur") { onSet(focus.copy(effect = "blur")) }
            IconTile(Icons.Rounded.FilterBAndW, "Grey", focus.effect == "mono") { onSet(focus.copy(effect = "mono")) }
            IconTile(Icons.Rounded.DarkMode, "Dark", focus.effect == "dark") { onSet(focus.copy(effect = "dark")) }
            IconTile(Icons.Rounded.LightMode, "White", focus.effect == "white") { onSet(focus.copy(effect = "white")) }
        }
    }
    if (focus.shape == "none") {
        Hint("Keep one part sharp and in colour, and change everything around it.")
        return
    }
    EditSlider("Strength", "${(focus.amount * 100).roundToInt()}%", focus.amount, 0.05f..1f, { onEdit(focus.copy(amount = it)) }, onDone, icon = Icons.Rounded.Opacity)
    if (focus.shape != "subject") {
        EditSlider("Size", "${(focus.size * 200).roundToInt()}", focus.size, 0.03f..0.6f, { onEdit(focus.copy(size = it)) }, onDone, icon = Icons.Rounded.RadioButtonUnchecked)
        EditSlider("Soft edge", "${(focus.soft * 100).roundToInt()}%", focus.soft, 0f..1f, { onEdit(focus.copy(soft = it)) }, onDone, icon = Icons.Rounded.BlurOn)
        Hint(if (focus.shape == "line") "Drag it on the photo. Pinch and turn with two fingers." else "Drag it on the photo. Pinch to change its size.")
    }
}

/** The Erase tool's brush size and undo. */
@Composable
fun ErasePanel(count: Int, size: Float, onSize: (Float) -> Unit, onUndo: () -> Unit, onClear: () -> Unit) {
    TileRow {
        for (s in listOf(0.015f, 0.03f, 0.055f, 0.09f)) {
            GraphicTile("", abs(size - s) < 0.002f, onClick = { onSize(s) }) {
                Box(Modifier.size((8 + s * 260).dp).clip(CircleShape).background(Color(0xFFFF5A5F)))
            }
        }
        TileGap()
        IconTile(Icons.Rounded.RestartAlt, "Undo last", false, enabled = count > 0) { onUndo() }
        IconTile(Icons.Rounded.Block, "Undo all", false, enabled = count > 0) { onClear() }
    }
    EditSlider("Brush", "${(size * 1000).roundToInt()}", size, 0.008f..0.12f, onSize, {}, icon = Icons.Rounded.RadioButtonUnchecked)
    Hint("Paint over something to make it disappear. Cover all of it, shadow too. It works best on small things.")
}
