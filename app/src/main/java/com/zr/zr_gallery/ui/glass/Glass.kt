package com.zr.zr_gallery.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.haze

/**
 * The screen area that glass panels blur. Each screen wraps its content in
 * Modifier.haze(state) and provides the state here; panels drawn beside
 * that content (never inside it) blur it with Android's own GPU blur.
 */
val LocalHaze = compositionLocalOf<HazeState?> { null }

/** The blur source of each screen on the stack, by its nav entry key. */
object ScreenHaze {
    val states = androidx.compose.runtime.mutableStateMapOf<String, HazeState>()
}

/**
 * A blur source for one screen, registered so menus and sheets opened
 * over that screen blur it too.
 */
@Composable
fun rememberScreenHaze(): HazeState {
    val state = remember { HazeState() }
    val entry = com.zr.zr_gallery.ui.nav.LocalEntry.current
    androidx.compose.runtime.DisposableEffect(entry, state) {
        val key = entry?.key
        // A screen shown inside another (an album beside the list on a
        // tablet) keeps the outer screen's source. Taking it over would leave
        // the outer screen with no blur for its menus once the inner one goes.
        val mine = key != null && ScreenHaze.states[key] == null
        if (mine) ScreenHaze.states[key!!] = state
        onDispose { if (mine && ScreenHaze.states[key] === state) ScreenHaze.states.remove(key) }
    }
    return state
}

/**
 * Draws [content] as the blur source for [state]. Glass inside it must not
 * blur that same source (it would draw itself), so inside it blurs [inner]
 * instead: a backdrop-only source, or none for the tinted look.
 */
@Composable
fun HazeSource(state: HazeState, modifier: Modifier = Modifier, inner: HazeState? = null, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.haze(state)) {
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides inner) { content() }
    }
}

/**
 * Opacity of the blur for glass in an opening or closing menu, sheet or
 * dialog. A fading parent doesn't fade the blur itself, so it's passed here.
 */
val LocalGlassAlpha = compositionLocalOf<() -> Float> { { 1f } }

/**
 * How much of the live blur to show, 0 to 1. The viewer eases it to 0 while a
 * video plays (Settings > Videos) and back to 1 on pause. At 0 the blur is
 * dropped altogether, so it costs nothing.
 */
val LocalBlurLevel = compositionLocalOf<androidx.compose.runtime.State<Float>?> { null }

/** Settings > Glass blur. Off draws plain tinted panels, lighter on the GPU. */
val LocalBlurOn = staticCompositionLocalOf { true }

/**
 * A frosted-glass panel: blurs what is behind it, adds a soft tint and a
 * thin bright edge.
 *
 * [live] false keeps the glass look without a live blur, for small parts
 * like round buttons that would otherwise each blur the screen every frame.
 */
@Composable
fun Glass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    live: Boolean = true,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = LocalDark.current
    val blurOn = LocalBlurOn.current
    val haze = LocalHaze.current
    val level = LocalBlurLevel.current?.value ?: 1f
    val isLive = blurOn && live && haze != null && level > 0f
    val glassAlpha = LocalGlassAlpha.current
    // A darker shade over the blur keeps text readable on bright photos.
    // With Glass blur off, panels are fully opaque.
    val (top, bottom) = when {
        isLive -> {
            val live2 = if (dark) {
                Color(0xFF1B1A24).copy(alpha = if (strong) 0.66f else 0.56f) to Color(0xFF111018).copy(alpha = if (strong) 0.74f else 0.64f)
            } else {
                Color.White.copy(alpha = if (strong) 0.86f else 0.72f) to Color(0xFFF6F5FA).copy(alpha = if (strong) 0.76f else 0.58f)
            }
            // While the blur eases away, the tint thickens to the no-blur look.
            val plain = if (dark) Color(0xBF24232E) to Color(0xCC17161F) else Color(0xE6FFFFFF) to Color(0xD1F4F3F8)
            if (level >= 1f) live2
            else androidx.compose.ui.graphics.lerp(plain.first, live2.first, level) to androidx.compose.ui.graphics.lerp(plain.second, live2.second, level)
        }
        blurOn -> if (dark) Color(0xBF24232E) to Color(0xCC17161F) else Color(0xE6FFFFFF) to Color(0xD1F4F3F8)
        else -> if (dark) Color(0xFF25242F) to Color(0xFF1A1922) else Color(0xFFFFFFFF) to Color(0xFFF1F1F6)
    }
    val edge = when {
        !blurOn -> if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
        dark -> Color.White.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val style = remember(dark, strong) {
        HazeStyle(
            backgroundColor = if (dark) Color(0xFF07070C) else Color(0xFFF3F2FA),
            tints = emptyList(),
            blurRadius = 24.dp,
            noiseFactor = 0.06f,
            fallbackTint = HazeTint(if (dark) Color(0xE61C1C24) else Color(0xF2F6F5FA)),
        )
    }
    Box(
        modifier
            .then(
                if (isLive) Modifier else Modifier.shadow(
                    elevation = if (live) 10.dp else 4.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.5f else 0.15f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.5f else 0.15f),
                ),
            )
            .clip(shape)
            .then(if (isLive) Modifier.hazeChild(haze!!, style) { alpha = (glassAlpha() * level).coerceIn(0f, 1f) } else Modifier)
            .background(Brush.linearGradient(listOf(top, bottom)))
            .border(1.dp, edge, shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** Round glass button with an icon. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    active: Boolean = false,
    tint: Color? = null,
) {
    Glass(
        modifier
            .size(size)
            .semantics { contentDescription = label }
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            ),
        shape = CircleShape,
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = null,
            modifier = Modifier.size(size * 0.5f),
            tint = tint ?: if (active) Ink.accent else Ink.onGlass,
        )
    }
}
