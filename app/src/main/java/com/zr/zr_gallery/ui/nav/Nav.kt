package com.zr.zr_gallery.ui.nav

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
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

    /**
     * Cut the subjects out of [items] into one sticker, or edit the saved
     * sticker [editId] again. [onSaved] gets the sticker's id.
     */
    data class StickerMaker(val items: List<MediaItem>, val editId: String? = null, val onSaved: ((String) -> Unit)? = null) : Route()

    /** The sticker library, from "Made in zrGallery". */
    data object Stickers : Route()

    /** Search everything, starting with [query]. */
    data class Search(val query: String = "") : Route()

    /** The map of where photos were taken, opened at [focus] if given. */
    data class PhotoMap(val focus: MediaItem? = null) : Route()

    /** Similar shots, blurry photos and other things that only take up room. */
    data object Cleanup : Route()

    /** A plain grid of [items], like "More like this". */
    data class Results(val title: String, val items: List<MediaItem>) : Route()

    /** Makes an animated sticker or GIF from one video or GIF, or several photos. */
    data class Animate(val items: List<MediaItem>) : Route()

    /** The photo or video editor for [item]. */
    data class Editor(val item: MediaItem) : Route()
}

class Entry(val route: Route, val key: String) {
    val anim = Animatable(0f)
    var leaving by mutableStateOf(false)
    /** How far a back swipe had pulled this screen when it was let go, so it leaves from there. */
    var backAtLeave by mutableStateOf(0f)
    /** 1 when swiped from the left edge (moves right), -1 from the right edge. */
    var backDir by mutableStateOf(1f)
    var backDy by mutableStateOf(0f)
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
    val scope = rememberCoroutineScope()
    // Predictive back: while swiping, the top screen shrinks into a rounded
    // card that follows the finger, and the screen below grows into place
    // from behind a soft shade. Letting go slides the card away; cancelling
    // springs it back.
    val back = remember { Animatable(0f) }
    var dir by remember { mutableStateOf(1f) }
    var startY by remember { mutableStateOf(0f) }
    var dy by remember { mutableStateOf(0f) }
    val knownKeys = remember { mutableSetOf<String>() }
    PredictiveBackHandler(enabled = nav.canPop) { events ->
        val e = nav.top
        var first = true
        try {
            events.collect {
                if (first) {
                    dir = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                    startY = it.touchY
                    first = false
                }
                dy = it.touchY - startY
                back.snapTo(it.progress)
            }
            e.backAtLeave = back.value
            e.backDir = dir
            e.backDy = dy
            back.snapTo(0f)
            dy = 0f
            nav.pop()
        } catch (c: CancellationException) {
            e.leaving = false
            scope.launch {
                back.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                dy = 0f
            }
            throw c
        }
    }
    val backValue = back.value
    val list = nav.entries.toList()
    // Lowest entry that has to be drawn: everything above the top-most
    // opaque screen that has fully arrived.
    val topIndex = list.indexOfLast { !it.leaving }
    var first = list.lastIndex
    while (first > 0) {
        val e = list[first]
        // While swiping back, keep the screen under the top one too.
        if (e.route.opaque && !e.leaving && e.anim.value >= 1f && (backValue == 0f || first < topIndex)) break
        first--
    }
    // The screen a back swipe or a leaving screen reveals.
    val leavingTop = list.lastOrNull()?.takeIf { it.leaving && it.route.opaque && it.backAtLeave > 0f }
    Box(Modifier.fillMaxSize()) {
        for (i in first..list.lastIndex) {
            val e = list[i]
            key(e.key) {
                val isTop = i == topIndex
                val isUnder = (backValue > 0f && i == topIndex - 1 && list[topIndex].route.opaque) ||
                    (leavingTop != null && i == topIndex && e !== leavingTop)
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isUnder) {
                                // Grows from just behind into place.
                                val behind = if (leavingTop != null) (1f - leavingTop.backAtLeave) * leavingTop.anim.value else 1f - backValue
                                val s = 1f - 0.05f * behind.coerceIn(0f, 1f)
                                scaleX = s; scaleY = s
                                return@graphicsLayer
                            }
                            if (e.route is Route.Home) return@graphicsLayer
                            val p = e.anim.value
                            val pull = if (isTop) backValue else e.backAtLeave
                            if (e.route.opaque) {
                                val d = if (isTop) dir else e.backDir
                                if (pull > 0f) {
                                    // A rounded card that follows the finger, then slides away.
                                    val gone = if (e.leaving) 1f - p else 0f
                                    val s = (1f - 0.12f * pull) * (1f - 0.06f * gone)
                                    scaleX = s; scaleY = s
                                    translationX = d * (pull * size.width * 0.06f + gone * size.width * 0.35f)
                                    translationY = ((if (isTop) dy else e.backDy) * 0.12f).coerceIn(-size.height * 0.05f, size.height * 0.05f)
                                    alpha = if (e.leaving) p else 1f
                                    shape = RoundedCornerShape((36f * pull.coerceAtLeast(gone)).coerceAtMost(36f).dp)
                                    clip = true
                                } else {
                                    alpha = p
                                    val s = 0.94f + 0.06f * p
                                    scaleX = s; scaleY = s
                                }
                            } else {
                                alpha = (p * (1f - pull * 0.6f)).coerceIn(0f, 1f)
                            }
                        },
                ) {
                    CompositionLocalProvider(LocalEntry provides e) {
                        holder.SaveableStateProvider(e.key) { screen(e.route) }
                    }
                }
                // A soft shade over the revealed screen, fading as it comes forward.
                if (isUnder) {
                    val shade = if (leavingTop != null) 0.28f * (1f - leavingTop.backAtLeave) * leavingTop.anim.value else 0.28f * (1f - backValue)
                    if (shade > 0.001f) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = shade.coerceIn(0f, 0.28f))))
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
