package com.zr.zr_gallery.ui.nav

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Every screen the app can open. */
sealed class Route {
    /** False lets the screen below show through (the viewer while it is swiped away). */
    open val opaque: Boolean get() = true

    data object Home : Route()
    data class Album(val source: AlbumSource, val inVault: Boolean = false) : Route()
    data class Viewer(
        val items: List<MediaItem>,
        val start: Int,
        /** The album it was opened from, for "Use as background" and menus. */
        val source: AlbumSource? = null,
        /** Inside the vault: hidden items show and can be taken out. */
        val inVault: Boolean = false,
    ) : Route() {
        override val opaque: Boolean get() = false
    }

    data class Collage(val presetId: String? = null, val ids: List<String> = emptyList()) : Route()
    data class Slideshow(val items: List<MediaItem>, val start: Int = 0) : Route()
    data object Vault : Route()
    /** Pick photos from [sources]; [multiple] false returns on the first tap. */
    data class Picker(
        val title: String,
        val sources: List<AlbumSource>,
        val multiple: Boolean = false,
        val onPicked: (List<MediaItem>) -> Unit,
    ) : Route() {
        /** Keeps the screen below alive so it can take the picked items. */
        override val opaque: Boolean get() = false
    }

    data class SettingsPage(val category: String) : Route()
}

class Entry(val route: Route, val key: String) {
    val anim = Animatable(0f)
    var leaving by mutableStateOf(false)
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No navigator") }

/**
 * A plain back stack. The top screen is drawn, plus the ones below while
 * it slides in or out or lets them show through, so leaving a screen never
 * has to rebuild the one underneath from nothing.
 */
class Nav(private val scope: CoroutineScope) {
    private var counter = 0
    val entries = mutableStateListOf(Entry(Route.Home, "home").also { scope.launch { it.anim.snapTo(1f) } })

    val top: Entry get() = entries.last { !it.leaving }
    val canPop: Boolean get() = entries.count { !it.leaving } > 1

    fun push(route: Route) {
        val e = Entry(route, "e${counter++}")
        entries += e
        scope.launch { e.anim.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    }

    /** Replaces the top screen without an animation back to the one below. */
    fun replace(route: Route) {
        val old = top
        push(route)
        entries.remove(old)
    }

    fun pop() {
        if (!canPop) return
        val e = top
        e.leaving = true
        scope.launch {
            e.anim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
            entries.remove(e)
        }
    }

    /** Pops until [route] matches, or to Home. */
    fun popTo(test: (Route) -> Boolean) {
        while (canPop && !test(top.route)) pop()
    }
}

/** Draws the stack. [screen] draws one route. */
@Composable
fun NavHost(nav: Nav, screen: @Composable (Route) -> Unit) {
    val holder = rememberSaveableStateHolder()
    // Predictive back: the top screen shrinks a little with the gesture and
    // the one below shows behind it.
    var backProgress by remember { mutableStateOf(0f) }
    val knownKeys = remember { mutableSetOf<String>() }
    PredictiveBackHandler(enabled = nav.canPop) { events ->
        val e = nav.top
        try {
            events.collect { backProgress = it.progress }
            backProgress = 0f
            nav.pop()
        } catch (_: CancellationException) {
            backProgress = 0f
            e.leaving = false
        }
    }
    val list = nav.entries.toList()
    // Lowest entry that has to be drawn: everything above the top-most
    // opaque screen that has fully arrived.
    var first = list.lastIndex
    while (first > 0) {
        val e = list[first]
        if (e.route.opaque && !e.leaving && e.anim.value >= 1f && backProgress == 0f) break
        first--
    }
    Box(Modifier.fillMaxSize()) {
        for (i in first..list.lastIndex) {
            val e = list[i]
            key(e.key) {
                val isTop = i == list.lastIndex
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (e.route is Route.Home) return@graphicsLayer
                            val p = e.anim.value
                            val back = if (isTop) backProgress else 0f
                            if (e.route.opaque) {
                                alpha = p
                                val s = 0.94f + 0.06f * p - back * 0.08f
                                scaleX = s
                                scaleY = s
                                translationX = back * size.width * 0.06f
                            } else {
                                alpha = (p * (1f - back * 0.6f)).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    CompositionLocalProvider(LocalEntry provides e) {
                        holder.SaveableStateProvider(e.key) { screen(e.route) }
                    }
                }
            }
        }
    }
    // Free saved state of screens that are gone.
    val live = list.map { it.key }.toSet()
    androidx.compose.runtime.SideEffect {
        knownKeys.filterNot { it in live }.forEach { holder.removeState(it) }
        knownKeys.clear()
        knownKeys.addAll(live)
    }
}

/** The entry being drawn, so a screen can tell whether it is on top. */
val LocalEntry = staticCompositionLocalOf<Entry?> { null }
