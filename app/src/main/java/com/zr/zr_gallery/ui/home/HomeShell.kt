package com.zr.zr_gallery.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.ui.collage.CollagesTab
import com.zr.zr_gallery.ui.common.GlassNav
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.NavItem
import com.zr.zr_gallery.ui.common.isTablet
import com.zr.zr_gallery.ui.settings.SettingsTab
import com.zr.zr_gallery.ui.smart.SmartTab
import kotlinx.coroutines.launch

private val tabs = listOf(
    NavItem(Icons.Outlined.PhotoLibrary, Icons.Rounded.PhotoLibrary, "Albums"),
    NavItem(Icons.Outlined.AutoAwesome, Icons.Rounded.AutoAwesome, "Smart"),
    NavItem(Icons.Outlined.DashboardCustomize, Icons.Rounded.DashboardCustomize, "Collages"),
    NavItem(Icons.Outlined.Tune, Icons.Rounded.Tune, "Settings"),
)

private val easeOut = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

/** Four tabs kept alive, a cross-fade with a small slide between them, and the glass nav bar. */
@Composable
fun HomeShell() {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var previous by remember { mutableIntStateOf(0) }
    val anim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val tablet = isTablet
    val holder = rememberSaveableStateHolder()
    // Tabs opened at least once stay composed, so switching back is instant.
    val opened = remember { mutableSetOf(0) }
    opened += index

    GlassScreen(
        bars = {
            val nav = @Composable { m: Modifier ->
                GlassNav(tabs, index, vertical = tablet, modifier = m, onChange = { i ->
                    if (i != index) {
                        previous = index; index = i
                        scope.launch { anim.snapTo(0f); anim.animateTo(1f, tween(380, easing = easeOut)) }
                    }
                })
            }
            if (tablet) nav(Modifier.align(Alignment.CenterStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 14.dp))
            else nav(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 14.dp))
        },
    ) {
        Box(Modifier.fillMaxSize().padding(start = if (tablet) 108.dp else 0.dp)) {
            val t = anim.value
            val dir = if (index >= previous) 1f else -1f
            for (i in tabs.indices) {
                if (i !in opened) continue
                val current = i == index
                val leaving = t < 1f && i == previous && previous != index
                val shown = current || leaving
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        if (!shown) { alpha = 0f; return@graphicsLayer }
                        val shift = 0.05f * dir
                        val off = if (current) shift * (1 - t) else -shift * t * 0.6f
                        alpha = if (current) t else 1 - t
                        if (tablet) translationY = off * size.height else translationX = off * size.width
                    },
                ) {
                    if (shown) holder.SaveableStateProvider(i) {
                        when (i) {
                            0 -> AlbumsTab()
                            1 -> SmartTab()
                            2 -> CollagesTab()
                            else -> SettingsTab()
                        }
                    }
                }
            }
        }
    }
}
