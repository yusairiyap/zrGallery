package com.zr.zr_gallery.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/** One line of a glass menu. */
sealed class MenuEntry {
    data class Item(
        val icon: ImageVector,
        val label: String,
        val subtitle: String? = null,
        val checked: Boolean = false,
        val danger: Boolean = false,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : MenuEntry()

    data object Divider : MenuEntry()
    data class Header(val label: String) : MenuEntry()

    /** A row of pill choices, like playback speed. Picking keeps the menu open. */
    data class Choices(
        val icon: ImageVector,
        val label: String,
        val options: List<String>,
        val selected: Int,
        val onSelect: (Int) -> Unit,
    ) : MenuEntry()
}

/** One row of a glass action sheet. */
data class SheetAction(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

private class Layer(
    val kind: Kind,
    val content: @Composable (close: () -> Unit) -> Unit,
    val onClosed: () -> Unit,
) {
    enum class Kind { Menu, Sheet, Dialog }

    val shown = MutableTransitionState(false).apply { targetState = true }
}

val LocalOverlays = staticCompositionLocalOf<Overlays> { error("No overlay host") }

/**
 * Menus, sheets, dialogs and toasts, drawn inside the app's own window so
 * their glass blurs the screen below. One host sits at the root.
 */
class Overlays {
    private val layers = mutableStateListOf<Layer>()
    private var toastText by mutableStateOf<String?>(null)
    private var toastId by mutableIntStateOf(0)

    val isOpen: Boolean get() = layers.any { it.shown.targetState }

    private fun push(kind: Layer.Kind, onClosed: () -> Unit = {}, content: @Composable (close: () -> Unit) -> Unit) {
        layers += Layer(kind, content, onClosed)
    }

    fun closeAll() = layers.forEach { it.shown.targetState = false }

    /** Opens a menu growing out of [anchor] (window pixels). */
    fun menu(anchor: Rect, entries: List<MenuEntry>) = push(Layer.Kind.Menu) { close ->
        MenuPanel(anchor, entries, close)
    }

    /** A glass bottom sheet with a title and actions. */
    fun actions(title: String, actions: List<SheetAction>) = push(Layer.Kind.Sheet) { close ->
        SheetPanel {
            SheetTitle(title)
            for (a in actions) {
                SheetRow(a.icon, a.label, a.subtitle, danger = a.danger) {
                    close()
                    a.onClick()
                }
            }
        }
    }

    /** Any sheet content. [done] closes it and returns the value. */
    suspend fun <T> sheet(content: @Composable (done: (T?) -> Unit) -> Unit): T? {
        val result = CompletableDeferred<T?>()
        push(Layer.Kind.Sheet, onClosed = { result.complete(null) }) { close ->
            content { v ->
                result.complete(v)
                close()
            }
        }
        return result.await()
    }

    /** A yes / no question. True when confirmed. */
    suspend fun confirm(title: String, message: String? = null, action: String = "Delete", danger: Boolean = true): Boolean {
        val result = CompletableDeferred<Boolean>()
        push(Layer.Kind.Dialog, onClosed = { result.complete(false) }) { close ->
            DialogPanel(title, message) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = close) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { result.complete(true); close() },
                        colors = if (danger) ButtonDefaults.buttonColors(containerColor = Danger, contentColor = Color.White)
                        else ButtonDefaults.buttonColors(),
                    ) { Text(action) }
                }
            }
        }
        return result.await()
    }

    /** Just a message with an OK button. */
    suspend fun inform(title: String, message: String) {
        val result = CompletableDeferred<Unit>()
        push(Layer.Kind.Dialog, onClosed = { result.complete(Unit) }) { close ->
            DialogPanel(title, message) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(onClick = close) { Text("OK") }
                }
            }
        }
        result.await()
    }

    /** Asks for a short name. Null when cancelled or left empty. */
    suspend fun askName(title: String, initial: String = "", action: String = "Save", hint: String = "Name"): String? {
        val result = CompletableDeferred<String?>()
        push(Layer.Kind.Dialog, onClosed = { result.complete(null) }) { close ->
            var text by remember { mutableStateOf(initial) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            val submit = {
                result.complete(text.trim().ifEmpty { null })
                close()
            }
            DialogPanel(title, null) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(hint) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Spacer(Modifier.size(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = close) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = submit) { Text(action) }
                }
            }
        }
        return result.await()
    }

    /** A short glass message at the bottom of the screen. */
    fun toast(text: String) {
        toastText = text
        toastId++
    }

    @Composable
    fun Host() {
        val dark = LocalDark.current
        // Blur the screen that is on top of the stack.
        val nav = com.zr.zr_gallery.ui.nav.LocalNav.current
        val haze = ScreenHaze.states[nav.top.key]
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
            Box(Modifier.fillMaxSize()) {
                for (layer in layers.toList()) {
                    key(layer) { Layer(layer, dark) }
                }
                Toast()
            }
        }
    }

    @Composable
    private fun Layer(layer: Layer, dark: Boolean) {
        val close = { layer.shown.targetState = false }
        LaunchedEffect(layer.shown.currentState, layer.shown.isIdle) {
            if (layer.shown.isIdle && !layer.shown.currentState && !layer.shown.targetState) {
                layers.remove(layer)
                layer.onClosed()
            }
        }
        BackHandler(enabled = layer.shown.targetState) { close() }
        val scrim = when (layer.kind) {
            Layer.Kind.Menu -> Color.Black.copy(alpha = 0.08f)
            else -> Color.Black.copy(alpha = if (dark) 0.45f else 0.25f)
        }
        // One transition drives opening and closing, so the panel, its blur
        // and the scrim all animate out together before the layer goes.
        val t = androidx.compose.animation.core.rememberTransition(layer.shown, label = "layer")
        val progress = t.animateFloat(
            transitionSpec = {
                if (targetState) tween(if (layer.kind == Layer.Kind.Menu) 220 else 260, easing = FastOutSlowInEasing)
                else tween(if (layer.kind == Layer.Kind.Menu) 160 else 190, easing = FastOutLinearInEasing)
            },
            label = "progress",
        ) { if (it) 1f else 0f }
        Box(Modifier.fillMaxSize()) {
            t.AnimatedVisibility({ it }, enter = fadeIn(tween(180)), exit = fadeOut(tween(170))) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(scrim)
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = close),
                )
            }
            CompositionLocalProvider(LocalGlassAlpha provides { progress.value }) {
                when (layer.kind) {
                    // Menus scale and fade out of their anchor, and back into it.
                    Layer.Kind.Menu -> CompositionLocalProvider(LocalMenuProgress provides { progress.value }) {
                        layer.content(close)
                    }

                    Layer.Kind.Sheet -> t.AnimatedVisibility(
                        { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                        enter = slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(120)),
                        exit = slideOutVertically(tween(190)) { it / 2 } + fadeOut(tween(170)),
                    ) { layer.content(close) }

                    Layer.Kind.Dialog -> t.AnimatedVisibility(
                        { it },
                        modifier = Modifier.align(Alignment.Center),
                        enter = scaleIn(tween(220), initialScale = 0.9f) + fadeIn(tween(120)),
                        exit = scaleOut(tween(170), targetScale = 0.94f) + fadeOut(tween(170)),
                    ) { layer.content(close) }
                }
            }
        }
    }

    @Composable
    private fun Toast() {
        val text = toastText
        val shown = remember { MutableTransitionState(false) }
        LaunchedEffect(toastId) {
            if (text == null) return@LaunchedEffect
            shown.targetState = true
            delay(2600)
            shown.targetState = false
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(
                shown,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Glass(Modifier.padding(horizontal = 24.dp).widthIn(max = 520.dp), shape = RoundedCornerShape(18.dp), strong = true) {
                    Text(text ?: "", color = Ink.onGlass, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                }
            }
        }
    }
}

val Danger = Color(0xFFFF5A5F)

@Composable
fun SheetPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().systemBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
        Glass(
            modifier.padding(12.dp).widthIn(max = 560.dp).fillMaxWidth()
                .heightIn(max = maxHeight * 0.78f)
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
            shape = RoundedCornerShape(28.dp),
            strong = true,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) { content() }
        }
    }
}

@Composable
fun SheetTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink.onGlass, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Ink.muted)
    }
}

@Composable
fun SheetRow(
    icon: ImageVector?,
    label: String,
    subtitle: String? = null,
    danger: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val color = if (danger) Danger else Ink.accent
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> leading()
            icon != null -> IconTile(icon, color)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = if (danger) Danger else Ink.onGlass, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Ink.muted, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

@Composable
fun IconTile(icon: ImageVector, color: Color, size: Int = 34) {
    Box(
        Modifier.size(size.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = color, modifier = Modifier.size((size * 0.55f).dp)) }
}

@Composable
private fun DialogPanel(title: String, message: String?, buttons: @Composable () -> Unit) {
    Glass(
        Modifier.systemBarsPadding().imePadding().padding(24.dp).widthIn(max = 420.dp).fillMaxWidth()
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        shape = RoundedCornerShape(28.dp),
        strong = true,
    ) {
        Column(Modifier.padding(22.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Ink.onGlass)
            if (message != null) {
                Spacer(Modifier.size(10.dp))
                Text(message, color = Ink.muted, fontSize = 14.5.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.size(18.dp))
            buttons()
        }
    }
}

/** How far the menu on screen has opened, 0 to 1, while it opens and closes. */
private val LocalMenuProgress = androidx.compose.runtime.compositionLocalOf<() -> Float> { { 1f } }

@Composable
private fun MenuPanel(anchor: Rect, entries: List<MenuEntry>, close: () -> Unit) {
    val density = LocalDensity.current
    val width = with(density) { 268.dp.roundToPx() }
    val margin = with(density) { 8.dp.roundToPx() }
    val dark = LocalDark.current
    val insetTop = WindowInsets.systemBars.getTop(density)
    val insetBottom = WindowInsets.systemBars.getBottom(density)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth
        val screenH = constraints.maxHeight
        val right = anchor.center.x > screenW / 2f
        val below = anchor.center.y < screenH * 0.55f
        val origin = TransformOrigin(if (right) 1f else 0f, if (below) 0f else 1f)
        val maxH = (if (below) screenH - insetBottom - anchor.bottom - margin * 2 else anchor.top - insetTop - margin * 2)
            .toInt().coerceIn(with(density) { 160.dp.roundToPx() }, screenH)
        Layout(
            content = {
                val progress = LocalMenuProgress.current
                Glass(
                    Modifier
                        .graphicsLayer {
                            val p = progress()
                            val sc = 0.6f + 0.4f * p
                            scaleX = sc
                            scaleY = sc
                            alpha = (p * 1.6f).coerceIn(0f, 1f)
                            transformOrigin = origin
                        }
                        .clickable(remember { MutableInteractionSource() }, indication = null) {},
                    shape = RoundedCornerShape(22.dp),
                    strong = true,
                ) {
                    Column(
                        Modifier
                            .background(if (dark) Color(0x8C16151E) else Color(0x4DFFFFFF))
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp)
                            .graphicsLayer { alpha = ((progress() - 0.25f) / 0.75f).coerceIn(0f, 1f) },
                    ) {
                        for (e in entries) MenuRow(e, close)
                    }
                }
            },
        ) { measurables, _ ->
            val p = measurables.first().measure(Constraints(minWidth = width, maxWidth = width, maxHeight = maxH))
            layout(screenW, screenH) {
                val x = (if (right) anchor.right.toInt() - width else anchor.left.toInt())
                    .coerceIn(margin, (screenW - width - margin).coerceAtLeast(margin))
                val y = if (below) anchor.bottom.toInt() + margin else anchor.top.toInt() - margin - p.height
                p.place(x, y.coerceIn(insetTop, (screenH - insetBottom - p.height).coerceAtLeast(insetTop)))
            }
        }
    }
}

@Composable
private fun MenuRow(e: MenuEntry, close: () -> Unit) {
    when (e) {
        MenuEntry.Divider -> HorizontalDivider(
            Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
            thickness = 1.dp,
            color = Ink.muted.copy(alpha = 0.18f),
        )

        is MenuEntry.Header -> Text(
            e.label.uppercase(),
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold, color = Ink.muted,
        )

        is MenuEntry.Item -> {
            val color = if (e.danger) Danger else Ink.accent
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (e.enabled) 1f else 0.4f)
                    .clickable(enabled = e.enabled) {
                        close()
                        e.onClick()
                    }
                    .padding(start = 12.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(e.icon, color, 32)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        e.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (e.danger) color else Ink.onGlass, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp,
                    )
                    if (e.subtitle != null) {
                        Text(e.subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Ink.muted, fontSize = 12.sp)
                    }
                }
                Icon(Icons.Rounded.Check, null, tint = Ink.accent, modifier = Modifier.size(20.dp).alpha(if (e.checked) 1f else 0f))
            }
        }

        is MenuEntry.Choices -> {
            var picked by remember { mutableIntStateOf(e.selected) }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(e.icon, Ink.accent, 32)
                    Spacer(Modifier.width(12.dp))
                    Text(e.label, color = Ink.onGlass, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                }
                Spacer(Modifier.size(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.options.forEachIndexed { i, label ->
                        val on = i == picked
                        Box(
                            Modifier
                                .weight(1f)
                                .background(
                                    if (on) Ink.accent else Ink.muted.copy(alpha = 0.14f),
                                    RoundedCornerShape(50),
                                )
                                .clickable {
                                    picked = i
                                    e.onSelect(i)
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else Ink.onGlass,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
