package com.zr.zr_gallery.ui.vault

import com.zr.zr_gallery.ui.common.softScrollEdges
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zr.zr_gallery.data.ActivityBridge
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.ui.common.AlbumCard
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.albumColumnsFor

/** Opens the vault after the fingerprint or screen lock check. */
suspend fun openVault(nav: Nav, overlays: Overlays) {
    if (!ActivityBridge.canUnlock()) { overlays.toast("Set a screen lock on your phone to use the vault"); return }
    if (ActivityBridge.unlock("Unlock your zrGallery vault")) nav.push(Route.Vault) else overlays.toast("Vault stayed locked")
}

/**
 * Folders and items you hid. It locks again as soon as the app goes to the
 * background. Hidden means hidden inside zrGallery only.
 */
@Composable
fun VaultScreen() {
    val settings = app.settings
    val nav = LocalNav.current
    val lib = rememberLibrary()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            // Lock: close the vault and anything opened from it.
            if (e == Lifecycle.Event.ON_STOP) nav.popTo { it == Route.Home }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val sources = remember(lib, settings.hiddenAlbums) {
        listOf(AlbumSource.hiddenItems()) + lib.folders.filter { it.id in settings.hiddenAlbums }.map { AlbumSource.folder(it) }
    }
    val top = statusTop()
    GlassScreen(
        bars = {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(12.dp))
                Icon(Icons.Rounded.LockOpen, null, tint = Ink.accent)
                Spacer(Modifier.width(8.dp))
                Text("Vault", color = Ink.onGlass, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = albumColumnsFor(maxWidth.value, false)
            val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Fixed(columns),
                Modifier.fillMaxSize().softScrollEdges(gridState, com.zr.zr_gallery.ui.common.statusTop() + 64.dp, 48.dp),
                gridState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy((app.settings.albumGap + 4).dp), horizontalArrangement = Arrangement.spacedBy((app.settings.albumGap + 4).dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(top = top + 70.dp, start = 4.dp, end = 4.dp, bottom = 2.dp)) {
                        Text("Hidden here means hidden inside zrGallery. Other apps can still see these files.", color = Ink.muted)
                    }
                }
                items(sources, key = { it.id }) { s ->
                    AlbumCard(s, Modifier.aspectRatio(0.82f), onClick = { nav.push(Route.Album(s, inVault = true)) }, inVault = true)
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
