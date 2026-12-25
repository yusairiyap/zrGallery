package com.zr.zr_gallery

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import com.zr.zr_gallery.data.ActivityBridge
import com.zr.zr_gallery.ui.album.AlbumScreen
import com.zr.zr_gallery.ui.collage.CollageScreen
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.common.LocalWidthDp
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.LocalBlurOn
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.home.HomeShell
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.NavHost
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.picker.PickerScreen
import com.zr.zr_gallery.ui.settings.SettingsPageScreen
import com.zr.zr_gallery.ui.slideshow.SlideshowScreen
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.ZrTheme
import com.zr.zr_gallery.ui.theme.isDark
import com.zr.zr_gallery.ui.theme.ThemeSwitchOverlay
import com.zr.zr_gallery.ui.theme.themeSwitchSource
import com.zr.zr_gallery.ui.vault.VaultScreen
import com.zr.zr_gallery.ui.viewer.ViewerScreen

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ActivityBridge.attach(this)
        val app = application as ZrApp
        applyRefreshRate(app.settings.highRefresh)
        setContent {
            val settings = app.settings
            LaunchedEffect(settings.highRefresh) { applyRefreshRate(settings.highRefresh) }
            // Status and navigation bar icons follow the app's own light or dark mode.
            val dark = isDark(settings)
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            // ZrTheme applies the interface size from Settings.
            ZrTheme(settings) {
                run {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val overlays = remember { Overlays() }
                        val scope = rememberCoroutineScope()
                        val nav = remember { Nav(scope) }
                        CompositionLocalProvider(
                            LocalWidthDp provides maxWidth.value,
                            LocalOverlays provides overlays,
                            LocalBlurOn provides settings.glassBlur,
                            LocalNav provides nav,
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize().themeSwitchSource()) {
                                    PermissionGate {
                                        NavHost(nav) { route -> Screen(route) }
                                    }
                                    // Sticker edit mode: the bar with Add and Done, and back leaves the mode.
                                    androidx.activity.compose.BackHandler(enabled = com.zr.zr_gallery.ui.sticker.StickerEdit.editing) {
                                        com.zr.zr_gallery.ui.sticker.StickerEdit.stop()
                                    }
                                    com.zr.zr_gallery.ui.sticker.StickerOverlay()
                                    overlays.Host()
                                }
                                ThemeSwitchOverlay()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        ActivityBridge.detach(this)
        super.onDestroy()
    }

    /** Asks for the fastest refresh rate the screen has, or lets Android pick. */
    private fun applyRefreshRate(high: Boolean) {
        val display = if (Build.VERSION.SDK_INT >= 30) display else null
        val modes = display?.supportedModes ?: return
        val current = display.mode
        val best = modes.filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate }
        window.attributes = window.attributes.apply { preferredDisplayModeId = if (high && best != null) best.modeId else 0 }
    }
}

@Composable
private fun Screen(route: Route) {
    when (route) {
        Route.Home -> HomeShell()
        is Route.Album -> AlbumScreen(route.source, inVault = route.inVault)
        is Route.Viewer -> ViewerScreen(route)
        is Route.Collage -> CollageScreen(route)
        is Route.Slideshow -> SlideshowScreen(route)
        Route.Vault -> VaultScreen()
        is Route.Picker -> PickerScreen(route)
        is Route.SettingsPage -> SettingsPageScreen(route.category)
        is Route.StickerMaker -> com.zr.zr_gallery.ui.sticker.StickerMakerScreen(route)
        Route.Stickers -> com.zr.zr_gallery.ui.sticker.StickerLibraryScreen()
        is Route.Search -> com.zr.zr_gallery.ui.smart.SearchScreen(route)
        is Route.PhotoMap -> com.zr.zr_gallery.ui.smart.MapScreen(route)
        Route.Cleanup -> com.zr.zr_gallery.ui.smart.CleanupScreen()
        is Route.Results -> com.zr.zr_gallery.ui.smart.ResultsScreen(route)
        is Route.Animate -> com.zr.zr_gallery.ui.sticker.AnimateScreen(route)
        is Route.Editor -> if (route.item.isVideo) com.zr.zr_gallery.ui.editor.VideoEditorScreen(route.item)
            else com.zr.zr_gallery.ui.editor.PhotoEditorScreen(route.item)
    }
}

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun FragmentActivity.hasMediaAccess(): Boolean {
    fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 34 -> granted(Manifest.permission.READ_MEDIA_IMAGES) ||
            granted(Manifest.permission.READ_MEDIA_VIDEO) || granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO)
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

/** Asks for photo and video access before showing the app. */
@Composable
private fun PermissionGate(content: @Composable () -> Unit) {
    val activity = androidx.compose.ui.platform.LocalContext.current as FragmentActivity
    val app = activity.application as ZrApp
    var access by remember { mutableStateOf(activity.hasMediaAccess()) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = activity.hasMediaAccess(); asked = true
    }
    LaunchedEffect(access) {
        if (access) { app.repo.load(); app.repo.startWatching() } else if (!asked) launcher.launch(mediaPermissions())
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                // Back from Android settings, or new photos taken while away.
                val now = activity.hasMediaAccess()
                if (now && access) {
                    app.repo.refresh(0)
                    // A download may still be finishing when you come back; look once more.
                    app.repo.reloadSoon(2500)
                } else access = now
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (access) { content(); return }
    Box(Modifier.fillMaxSize()) {
        AppBackdrop(Modifier.fillMaxSize())
        if (asked) {
            Glass(Modifier.align(Alignment.Center).padding(28.dp).widthIn(max = 420.dp), RoundedCornerShape(32.dp), strong = true) {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Rounded.PhotoLibrary, null, tint = Ink.accent, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Let zrGallery see your photos", style = MaterialTheme.typography.titleLarge, color = Ink.onGlass, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Everything stays on your phone. zrGallery only reads your photos and videos to show them.",
                        color = Ink.muted, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { launcher.launch(mediaPermissions()) }) {
                        Icon(Icons.Rounded.LockOpen, null); Spacer(Modifier.size(8.dp)); Text("Allow access")
                    }
                    TextButton(onClick = {
                        activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
                    }) { Text("Open settings") }
                }
            }
        }
    }
}
