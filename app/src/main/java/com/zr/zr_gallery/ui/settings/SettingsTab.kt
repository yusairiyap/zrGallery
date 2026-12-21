package com.zr.zr_gallery.ui.settings

import com.zr.zr_gallery.ui.common.softScrollEdges
import android.Manifest
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import com.zr.zr_gallery.ui.common.fadeEdges
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.BuildConfig
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.ActivityBridge
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.data.NotABackupException
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.PageTitle
import com.zr.zr_gallery.ui.common.albumSortEntries
import com.zr.zr_gallery.ui.common.albumSortLabels
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.itemSortEntries
import com.zr.zr_gallery.ui.common.itemSortLabels
import com.zr.zr_gallery.ui.common.navClearance
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Nav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import com.zr.zr_gallery.ui.theme.Seed
import com.zr.zr_gallery.ui.theme.accentPresets
import com.zr.zr_gallery.ui.theme.backgroundPresets
import com.zr.zr_gallery.ui.theme.presetById
import com.zr.zr_gallery.ui.vault.openVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One settings group. Its rows are built by [CategoryItems] so they always show current values. */
private class Category(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val summary: String,
)

private val sizeLabels = mapOf("small" to "Small", "medium" to "Medium", "large" to "Large")

private fun themeLabel(mode: Int) = when (mode) { 1 -> "Light"; 2 -> "Dark"; else -> "Auto" }

private fun backgroundLabel(value: String) = when {
    value.startsWith("grad:") -> presetById(value.removePrefix("grad:"))?.name ?: "Default glow"
    value.startsWith("color:") -> "Plain colour"
    value.startsWith("asset:") -> "Your photo or video"
    else -> "Default glow"
}

private val version: String get() =
    if (BuildConfig.BUILD_NUMBER > 0) "2.0 (build ${BuildConfig.BUILD_NUMBER})" else "2.0"

private fun categories(s: AppSettings) = listOf(
    Category("look", "Look", Icons.Rounded.Palette, Color(0xFF8E7CFF),
        "${themeLabel(s.themeMode)} · ${sizeLabels[s.uiSize]} · ${backgroundLabel(s.appBackground)}"),
    Category("grid", "Grid and albums", Icons.Rounded.GridView, Color(0xFF2FB7A8),
        "${if (s.flatGrid) "Edge to edge" else "Rounded"} · ${if (s.masonry) "Masonry" else "Squares"}"),
    Category("smart", "Smart features", Icons.Rounded.AutoAwesome, Color(0xFF6C8CFF),
        if (s.smartOn) "On · works on this phone only" else "Off · search and albums by what's in a photo"),
    Category("videos", "Videos", Icons.Rounded.SmartDisplay, Color(0xFFFF7A59),
        if (s.videoSwipeCloses) "Swipe down to close" else "Swipe for volume"),
    Category("slideshow", "Slideshow", Icons.Rounded.Slideshow, Color(0xFFF2B33D),
        "${s.slideSeconds.roundToInt()} s per photo"),
    Category("stickers", "Stickers", Icons.Rounded.EmojiEmotions, Color(0xFFFF9F43),
        "${app.stickers.library.size} stickers · ${app.stickers.placements.size} placed"),
    Category("backup", "Backup and restore", Icons.Rounded.CloudSync, Color(0xFF4C9AFF),
        "Albums, collages and settings"),
    Category("privacy", "Privacy", Icons.Rounded.Fingerprint, Color(0xFFE5577C),
        "Locked vault for hidden photos"),
    Category("about", "About", Icons.Rounded.Info, Color(0xFF8A8FA3), "Version $version"),
)

/** Fourth tab. On a wide screen the chosen group opens beside the list; on a phone it gets its own page. */
@Composable
fun SettingsTab() {
    val s = app.settings
    val nav = LocalNav.current
    var selected by rememberSaveable { mutableStateOf("look") }
    val cats = categories(s)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        val list: @Composable (Modifier) -> Unit = { mod ->
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(
                mod.softScrollEdges(listState, statusTop() + 40.dp, navClearance()),
                listState,
                contentPadding = PaddingValues(bottom = navClearance()),
            ) {
                item { PageTitle("Settings", modifier = Modifier.padding(horizontal = 12.dp)) }
                item {
                    Glass(Modifier.padding(horizontal = 12.dp).fillMaxWidth(), strong = true) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            for (c in cats) {
                                CategoryRow(c, wide && c.id == selected) {
                                    if (wide) selected = c.id else nav.push(Route.SettingsPage(c.id))
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!wide) {
            list(Modifier.fillMaxSize())
        } else {
            Row(Modifier.fillMaxSize()) {
                list(Modifier.width(360.dp))
                // Switching group slides and fades the right side only, the
                // same way the tabs switch.
                androidx.compose.animation.AnimatedContent(
                    selected,
                    Modifier.weight(1f),
                    transitionSpec = {
                        val down = cats.indexOfFirst { it.id == targetState } >= cats.indexOfFirst { it.id == initialState }
                        val ease = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(380, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                        (androidx.compose.animation.fadeIn(tween(380)) + androidx.compose.animation.slideInVertically(ease) { h -> (if (down) 0.05f else -0.05f).let { (h * it).toInt() } }) togetherWith
                            (androidx.compose.animation.fadeOut(tween(220)) + androidx.compose.animation.slideOutVertically(ease) { h -> (if (down) -0.03f else 0.03f).let { (h * it).toInt() } })
                    },
                    label = "settings group",
                ) { id ->
                    val current = cats.firstOrNull { it.id == id } ?: cats.first()
                    val paneScroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxSize().softScrollEdges(paneScroll, statusTop() + 40.dp, navClearance()).verticalScroll(paneScroll)
                            .padding(start = 8.dp, end = 20.dp, top = statusTop() + 30.dp, bottom = navClearance()),
                    ) {
                        Text(
                            current.title.uppercase(), letterSpacing = 1.2.sp, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, color = Ink.muted,
                            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                        )
                        Section { CategoryItems(current.id) }
                    }
                }
            }
        }
    }
}

/** One settings group as its own page (phones). */
@Composable
fun SettingsPageScreen(category: String) {
    val s = app.settings
    val nav = LocalNav.current
    val cat = categories(s).firstOrNull { it.id == category } ?: categories(s).first()
    GlassScreen(
        bars = {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = statusTop() + 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(12.dp))
                Text(
                    cat.title, color = Ink.onGlass, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) {
        val pageScroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().softScrollEdges(pageScroll, statusTop() + 72.dp, 48.dp).verticalScroll(pageScroll)
                // Same side gap as the main Settings list, so the cards line up.
                .padding(start = 12.dp, end = 12.dp, top = statusTop() + 72.dp)
                .navigationBarsPadding().padding(bottom = 24.dp),
        ) {
            Section { CategoryItems(cat.id) }
        }
    }
}

@Composable
private fun CategoryRow(c: Category, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Ink.accent.copy(alpha = 0.12f) else Color.Transparent, label = "sel")
    Row(
        Modifier.fillMaxWidth().background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).background(c.color, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.title, color = Ink.onGlass, fontWeight = FontWeight.SemiBold)
            Text(c.summary, color = Ink.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Ink.muted)
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Glass(Modifier.fillMaxWidth(), strong = true) {
        Column(Modifier.padding(vertical = 6.dp)) { content() }
    }
}

@Composable
private fun CategoryItems(id: String) {
    when (id) {
        "look" -> LookItems()
        "grid" -> GridItems()
        "smart" -> SmartItems()
        "videos" -> VideoItems()
        "slideshow" -> SlideshowItems()
        "stickers" -> StickerItems()
        "backup" -> BackupItems()
        "privacy" -> PrivacyItems()
        else -> AboutItems()
    }
}

// Rows -------------------------------------------------------------------------------------------

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Ink.muted, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink.onGlass, fontSize = 16.sp)
                if (subtitle != null) Text(subtitle, color = Ink.muted, fontSize = 13.sp)
            }
            trailing?.invoke()
        }
        below?.invoke()
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(icon, title, subtitle, onClick = { onChange(!value) }, trailing = {
        Spacer(Modifier.width(12.dp))
        Switch(checked = value, onCheckedChange = onChange)
    })
}

@Composable
private fun SliderRow(
    icon: ImageVector,
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    SettingRow(icon, title, below = {
        Slider(
            value = value, onValueChange = onChange, valueRange = range, steps = steps,
            modifier = Modifier.padding(start = 34.dp),
        )
    })
}

@Composable
private fun Chevron() = Icon(Icons.Rounded.ChevronRight, null, tint = Ink.muted)

// Look --------------------------------------------------------------------------------------------

@Composable
private fun LookItems() {
    val s = app.settings
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        val modes = listOf(Triple(0, "Auto", Icons.Rounded.BrightnessAuto), Triple(1, "Light", Icons.Rounded.LightMode), Triple(2, "Dark", Icons.Rounded.DarkMode))
        modes.forEachIndexed { i, (mode, label, icon) ->
            SegmentedButton(
                selected = s.themeMode == mode,
                onClick = { scope.launch { com.zr.zr_gallery.ui.theme.ThemeSwitch.run(null) { s.setThemeMode(mode) } } },
                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                icon = { Icon(icon, null, Modifier.size(18.dp)) },
            ) { Text(label) }
        }
    }
    UiSizePicker()
    FontPicker()
    AccentPicker(scope, overlays)
    SettingRow(Icons.Rounded.Wallpaper, "App background", backgroundLabel(s.appBackground), onClick = {
        scope.launch { pickBackground(overlays, nav) }
    }, trailing = { Chevron() })
    SwitchRow(Icons.Rounded.BlurOn, "Glass blur", "Frosted panels. Turn off to save battery", s.glassBlur, s::setGlassBlur)
    SwitchRow(Icons.Rounded.Speed, "High refresh rate", "Smoother scrolling, uses a bit more battery", s.highRefresh, s::setHighRefresh)
    SwitchRow(Icons.Rounded.HighQuality, "Full quality backgrounds", "App and folder backgrounds at the photo's real size. Off uses less memory",
        s.hqBackgrounds, s::setHqBackgrounds)
    SwitchRow(Icons.Rounded.Gradient, "Soft edges when scrolling", "Photos and albums fade out at the top and bottom", s.softEdges, s::setSoftEdges)
}

/** Small, medium or large: three little phones, each drawn at the size the app would be. */
@Composable
private fun UiSizePicker() {
    val s = app.settings
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text("App size", color = Ink.onGlass, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (id in AppSettings.uiSizes) {
                val on = s.uiSize == id
                val k = when (id) { "small" -> 0.86f; "large" -> 1.25f; else -> 1f }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(if (on) Ink.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .border(if (on) 2.dp else 1.dp, if (on) Ink.accent else Ink.muted.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                        .clickable { s.setUiSize(id) }
                        .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PhonePreview(k)
                    Spacer(Modifier.height(6.dp))
                    Text(sizeLabels[id] ?: id, color = if (on) Ink.accent else Ink.onGlass, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Each font as a little card that shows it, in a row that scrolls sideways. */
@Composable
private fun FontPicker() {
    val s = app.settings
    Column(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
        Text("Font", color = Ink.onGlass, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, bottom = 8.dp))
        val fontScroll = rememberScrollState()
        androidx.compose.foundation.layout.Row(
            Modifier.fadeEdges(fontScroll).horizontalScroll(fontScroll).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (f in com.zr.zr_gallery.ui.theme.appFonts) {
                val on = s.font == f.id
                val family = f.family ?: androidx.compose.ui.text.font.FontFamily.Default
                Column(
                    Modifier.size(104.dp, 92.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) Ink.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .border(if (on) 2.dp else 1.dp, if (on) Ink.accent else Ink.muted.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                        .clickable { s.setFont(f.id) }
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    // Fixed line heights so every font sits the same way in its card.
                    Text("Aa", fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = if (on) Ink.accent else Ink.onGlass,
                        style = androidx.compose.ui.text.TextStyle(lineHeight = 34.sp, platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.height(34.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(f.name, fontFamily = family, fontSize = 12.sp, color = if (on) Ink.accent else Ink.muted,
                        style = androidx.compose.ui.text.TextStyle(lineHeight = 16.sp, platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.height(16.dp),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** A tiny phone with a title, a grid and a floating bar, drawn at size [k]. */
@Composable
private fun PhonePreview(k: Float) {
    val accent = Ink.accent
    val ink = Ink.onGlass
    val muted = Ink.muted.copy(alpha = 0.35f)
    Canvas(Modifier.size(44.dp, 74.dp)) {
        val u = size.width / 44f
        drawRoundRect(muted, cornerRadius = CornerRadius(9 * u), style = Stroke(1.5f * u))
        val pad = 4 * u
        drawRoundRect(ink.copy(alpha = 0.7f), Offset(pad, pad), Size(18 * k * u, 4 * k * u), CornerRadius(2 * u))
        val cell = 9f * k
        val cols = (32f / cell).toInt().coerceIn(2, 5)
        val gap = 1.5f * u
        val side = (36 * u - (cols - 1) * gap) / cols
        val top = pad + 4 * k * u + 3 * k * u
        val bottom = size.height - pad - 6 * k * u - 3 * u
        var row = 0
        while (true) {
            val y = top + row * (side + gap)
            if (y + side > bottom) break
            for (c in 0 until cols) {
                val i = row * cols + c
                drawRoundRect(
                    accent.copy(alpha = 0.25f + (i % 3) * 0.15f),
                    Offset(pad + c * (side + gap), y), Size(side, side), CornerRadius(1.5f * u),
                )
            }
            row++
        }
        val bw = 26 * k * u
        drawRoundRect(muted, Offset((size.width - bw) / 2, size.height - pad - 6 * k * u), Size(bw, 6 * k * u), CornerRadius(4 * u))
    }
}

/** Auto, the presets and a custom colour. */
@Composable
private fun AccentPicker(scope: CoroutineScope, overlays: Overlays) {
    val s = app.settings
    val current = s.accentColor
    val isPreset = current == null || accentPresets.any { argb(it) == current }
    Column(Modifier.padding(top = 6.dp, bottom = 8.dp)) {
        androidx.compose.foundation.layout.Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Palette, null, tint = Ink.muted)
            Spacer(Modifier.width(18.dp))
            Text("Accent colour", color = Ink.onGlass, fontSize = 16.sp)
        }
        Spacer(Modifier.height(10.dp))
        val accentScroll = rememberScrollState()
        androidx.compose.foundation.layout.Row(Modifier.fadeEdges(accentScroll).horizontalScroll(accentScroll).padding(horizontal = 16.dp)) {
            Dot(current == null, { s.setAccentColor(null) },
                brush = Brush.sweepGradient(listOf(Color(0xFF7C5CFF), Color(0xFF00B3C7), Color(0xFFF2B01E), Color(0xFFFF4D6A), Color(0xFF7C5CFF)))) {
                Icon(Icons.Rounded.AutoAwesome, "Auto, follows folder backgrounds", tint = Color.White, modifier = Modifier.size(16.dp))
            }
            for (c in accentPresets) Dot(current == argb(c), { s.setAccentColor(argb(c)) }, brush = Brush.linearGradient(listOf(c, c)))
            val custom = if (isPreset) null else Color(current!!.toInt())
            Dot(
                !isPreset,
                {
                    scope.launch {
                        pickColor(overlays, custom ?: current?.let { Color(it.toInt()) } ?: Seed, "Accent colour")?.let { s.setAccentColor(argb(it)) }
                    }
                },
                brush = if (custom != null) Brush.linearGradient(listOf(custom, custom))
                else Brush.linearGradient(listOf(Ink.onGlass.copy(alpha = 0.15f), Ink.onGlass.copy(alpha = 0.05f))),
            ) {
                Icon(Icons.Rounded.Colorize, "Custom colour", tint = if (custom == null) Ink.onGlass else Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
        }
    }
}

private fun argb(c: Color): Long = c.toArgb().toLong() and 0xFFFFFFFFL

@Composable
private fun Dot(selected: Boolean, onClick: () -> Unit, brush: Brush, content: @Composable () -> Unit = {}) {
    Box(
        Modifier.padding(end = 10.dp).size(38.dp)
            .border(2.dp, if (selected) Ink.onGlass else Color.Transparent, CircleShape)
            .padding(3.dp).clip(CircleShape).background(brush).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private suspend fun pickBackground(overlays: Overlays, nav: Nav) {
    val s = app.settings
    val choice = overlays.sheet<String> { done -> BackgroundSheet(s.appBackground, done) } ?: return
    when (choice) {
        "pick-color" -> {
            val now = s.appBackground.removePrefix("color:").toLongOrNull()?.let { Color(it.toInt()) } ?: Seed
            pickColor(overlays, now, "Background colour")?.let { s.setAppBackground("color:${argb(it)}") }
        }
        "pick-asset" -> nav.push(
            Route.Picker("Choose a background", listOf(AlbumSource.recent(), AlbumSource.photos(), AlbumSource.videos())) { picked ->
                picked.firstOrNull()?.let { s.setAppBackground("asset:${it.key}") }
            },
        )
        else -> s.setAppBackground(choice)
    }
}

@Composable
private fun BackgroundSheet(current: String, done: (String?) -> Unit) {
    val dark = LocalDark.current
    SheetPanel {
        SheetTitle("App background")
        val tileScroll = rememberScrollState()
        androidx.compose.foundation.layout.Row(
            Modifier.fadeEdges(tileScroll).horizontalScroll(tileScroll).padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            @Composable
            fun tile(value: String, name: String, swatch: @Composable () -> Unit) {
                val on = current == value || (value == "pick-color" && current.startsWith("color:")) ||
                    (value == "pick-asset" && current.startsWith("asset:"))
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { done(value) }) {
                    Box(
                        Modifier.size(92.dp, 120.dp)
                            .border(2.5.dp, if (on) Ink.accent else Color.Transparent, RoundedCornerShape(18.dp))
                            .padding(3.dp).clip(RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) { swatch() }
                    Spacer(Modifier.height(6.dp))
                    Text(name, fontSize = 12.sp, color = Ink.onGlass)
                }
            }
            tile("default", "Default glow") { AppBackdrop(Modifier.fillMaxSize(), choice = "default") }
            for (p in backgroundPresets) {
                tile("grad:${p.id}", p.name) {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(p.colors(dark))))
                }
            }
            tile("pick-color", "Plain colour") {
                Box(Modifier.fillMaxSize().background(Ink.onGlass.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Palette, null, tint = Ink.onGlass)
                }
            }
            tile("pick-asset", "Photo or video") {
                Box(Modifier.fillMaxSize().background(Ink.onGlass.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Ink.onGlass)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** A hue, colour and brightness picker in a sheet. Null when closed. */
suspend fun pickColor(overlays: Overlays, initial: Color, title: String): Color? =
    overlays.sheet<Color> { done -> ColorSheet(initial, title, done) }

@Composable
private fun ColorSheet(initial: Color, title: String, done: (Color?) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1].coerceAtLeast(0.2f)) }
    var v by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.3f)) }
    val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))
    val hues = remember { (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) } }
    SheetPanel {
        SheetTitle(title)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(18.dp)).background(color))
            Spacer(Modifier.height(14.dp))
            ColorTrack("Colour", h / 360f, Brush.horizontalGradient(hues)) { h = it * 360f }
            ColorTrack("Strength", sat, Brush.horizontalGradient(listOf(
                Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 0f, v))),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, v))),
            ))) { sat = it }
            ColorTrack("Brightness", v, Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, 1f)))))) { v = it }
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { done(null) }) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { done(color) }) { Text("Use") }
            }
        }
    }
}

/** A gradient bar with a round knob. [value] runs 0 to 1. */
@Composable
private fun ColorTrack(label: String, value: Float, brush: Brush, onChange: (Float) -> Unit) {
    Text(label, color = Ink.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
    Box(Modifier.fillMaxWidth().height(36.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(brush))
        Slider(
            value = value, onValueChange = onChange, valueRange = 0f..1f,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = Color.White, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Grid --------------------------------------------------------------------------------------------

@Composable
private fun GridItems() {
    val s = app.settings
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val orderAnchor = rememberAnchor()
    GridStylePicker()
    // Edge to edge keeps photos square, so there it only shapes the album cards.
    SliderRow(Icons.Rounded.RoundedCorner, if (s.flatGrid) "Album corner roundness" else "Corner roundness", s.tileRadius.toFloat(), 0f..28f, 13) {
        s.setTileRadius(it.roundToInt())
    }
    SliderRow(
        Icons.Rounded.SpaceBar,
        if (s.flatGrid) "Album spacing" else "Spacing",
        s.tileSpacing.toFloat(), 0f..16f, 15,
    ) { s.setTileSpacing(it.roundToInt()) }
    SwitchRow(Icons.Rounded.Dashboard, "Masonry grid", "Keep each photo's shape instead of squares", s.masonry, s::setMasonry)
    SettingRow(
        Icons.Rounded.SwapVert, "Order",
        "Albums: ${albumSortLabels[s.albumSort]} · Items: ${itemSortLabels[s.itemSort]}",
        onClick = { overlays.menu(orderAnchor.rect, albumSortEntries(s) + MenuEntry.Divider + itemSortEntries(s)) },
        modifier = Modifier.anchor(orderAnchor),
        trailing = { Chevron() },
    )
    SwitchRow(Icons.Rounded.Folder, "Show the Folders group", "Off shows only My albums on the Albums tab", s.showFolders, s::setShowFolders)
    SettingRow(
        Icons.Rounded.VisibilityOff, "Hidden albums",
        if (s.listHiddenAlbums.isEmpty()) "None. Tap to pick albums to hide" else "${s.listHiddenAlbums.size} hidden. Tap to change",
        onClick = { scope.launch { overlays.sheet<Unit> { HiddenAlbumsSheet() } } },
        trailing = { Chevron() },
    )
}

@Composable
private fun HiddenAlbumsSheet() {
    val s = app.settings
    val lib = app.repo.library.value
    SheetPanel {
        SheetTitle("Hidden albums", "Switch one on to hide it from the Albums tab. It isn't locked.")
        // Every album, kept in one steady order so rows don't jump while switching.
        val all = remember(lib, s.customAlbums, s.hiddenAlbums) {
            s.customAlbums.map { Triple("custom:${it.id}", it.name, true) } +
                lib.folders.filter { it.id !in s.hiddenAlbums }.sortedBy { it.name.lowercase() }.map { Triple(it.id, it.name, false) }
        }
        // Hidden ones that no longer exist on the phone can still be shown again.
        val gone = s.listHiddenAlbums.filter { id -> all.none { it.first == id } }
        if (all.isEmpty() && gone.isEmpty()) Text("No albums yet", color = Ink.muted, modifier = Modifier.padding(20.dp))
        for ((id, name, custom) in all) {
            val hidden = s.isListHidden(id)
            SheetRow(
                if (custom) Icons.Rounded.PhotoAlbum else Icons.Rounded.Folder, name,
                if (hidden) "Hidden" else null,
                trailing = { Switch(checked = hidden, onCheckedChange = { s.setListHidden(id, it) }) },
            ) { s.setListHidden(id, !hidden) }
        }
        for (id in gone) {
            SheetRow(Icons.Rounded.Folder, "Removed folder", "Hidden",
                trailing = {
                    TextButton(onClick = { s.setListHidden(id, false) }) {
                        Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Show")
                    }
                },
            ) {}
        }
    }
}

/** Two picture choices for how grids look. */
@Composable
private fun GridStylePicker() {
    val s = app.settings
    androidx.compose.foundation.layout.Row(
        // Fixed-size previews and a two-line hint keep both cards the same
        // compact height, whatever the screen width.
        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp).widthIn(max = 420.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((value, label, hint) in listOf(
            Triple("glass", "Rounded", "Soft corners and small gaps"),
            Triple("flat", "Edge to edge", "Photos touch, with a hairline between"),
        )) {
            val on = s.gridStyle == value
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .background(if (on) Ink.accent.copy(alpha = 0.14f) else Color.Transparent)
                    .border(if (on) 2.dp else 1.dp, if (on) Ink.accent else Ink.muted.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                    .clickable { s.setGridStyle(value) }.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GridPreview(flat = value == "flat", Modifier.size(72.dp))
                Spacer(Modifier.height(8.dp))
                Text(label, color = Ink.onGlass, fontWeight = FontWeight.Bold)
                Text(hint, color = Ink.muted, fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
            }
        }
    }
}

@Composable
private fun GridPreview(flat: Boolean, modifier: Modifier) {
    val a = Ink.accent
    val t = androidx.compose.material3.MaterialTheme.colorScheme.tertiary
    val r = app.settings.tileRadius
    Canvas(modifier.clip(RoundedCornerShape(if (flat) 4.dp else 10.dp))) {
        val gap = if (flat) 1f else (app.settings.tileSpacing / 2f).dp.toPx()
        val side = (size.width - gap * 2) / 3
        for (i in 0 until 9) {
            val c = lerp(a, t, (i % 4) / 3f).copy(alpha = 0.35f + (i % 3) * 0.2f)
            drawRoundRect(
                c, Offset((i % 3) * (side + gap), (i / 3) * (side + gap)), Size(side, side),
                CornerRadius(if (flat) 0f else (r / 2f).dp.toPx()),
            )
        }
    }
}

// Videos, slideshow -------------------------------------------------------------------------------

@Composable
private fun VideoItems() {
    val s = app.settings
    SwitchRow(Icons.Rounded.SwipeVertical, "Swipe up or down to close", "Same as photos. Replaces the brightness and volume swipes",
        s.videoSwipeCloses, s::setVideoSwipeCloses)
    SwitchRow(Icons.Rounded.Swipe, "Swipe sideways for next or previous", "Off: a sideways swipe moves through the video",
        s.videoSwipePages, s::setVideoSwipePages)
    if (s.glassBlur) SwitchRow(Icons.Rounded.BlurOff, "No blur while playing", "Saves battery. The frosted panels come back when you pause",
        s.videoNoBlur, s::setVideoNoBlur)
}

@Composable
private fun SlideshowItems() {
    val s = app.settings
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    SliderRow(Icons.Rounded.Timer, "Each photo: ${s.slideSeconds.roundToInt()} s", s.slideSeconds.toFloat(), 2f..12f, 9) {
        s.setSlideSeconds(it.roundToInt().toDouble())
    }
    SwitchRow(Icons.Rounded.ZoomOutMap, "Slow zoom", "Photos drift and zoom a little while shown", s.kenBurns, s::setKenBurns)
    SettingRow(
        Icons.Rounded.LibraryMusic, "Music", s.musicTitle ?: "None",
        onClick = { scope.launch { pickMusic(overlays) } },
        trailing = {
            if (s.musicId != null) GlassIconButton(Icons.Rounded.Close, "Remove music", { s.setMusic(null, null) }, size = 36.dp)
        },
    )
}

private suspend fun pickMusic(overlays: Overlays) {
    val s = app.settings
    val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    if (!ActivityBridge.requestPermission(perm)) {
        overlays.toast("Allow music access to pick a song")
        return
    }
    val songs = app.repo.audio()
    val picked = overlays.sheet<Pair<Long, String>> { done ->
        SheetPanel {
            SheetTitle("Slideshow music")
            if (songs.isEmpty()) Text("No music found on this phone", color = Ink.muted, modifier = Modifier.padding(24.dp))
            for (song in songs) SheetRow(Icons.Rounded.MusicNote, song.second) { done(song) }
        }
    } ?: return
    s.setMusic(picked.first.toString(), picked.second)
}

// Backup, privacy, about --------------------------------------------------------------------------

@Composable
private fun BackupItems() {
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    SettingRow(Icons.Rounded.CloudUpload, "Back up", "Save albums, collages and settings to a file", onClick = {
        scope.launch {
            try {
                if (app.backup.export(app.repo.library.value)) overlays.toast("Backup saved")
            } catch (e: Exception) {
                overlays.toast("Could not save the backup")
            }
        }
    })
    SettingRow(Icons.Rounded.SettingsBackupRestore, "Restore", "Load a zrGallery backup file", onClick = {
        scope.launch {
            val ok = overlays.confirm(
                "Restore from backup?",
                "Your albums, collages, backgrounds, favourites, vault list and settings will be replaced by the ones " +
                    "in the file. Photos and videos are not touched.",
                action = "Pick file", danger = false,
            )
            if (!ok) return@launch
            try {
                val report = app.backup.restore(app.repo.library.value) ?: return@launch
                overlays.toast(
                    if (report.missing == 0) "Restored. All ${report.items} items found."
                    else "Restored. ${report.missing} of ${report.items} items are not on this phone.",
                )
            } catch (e: NotABackupException) {
                overlays.toast(e.message ?: "This file is not a zrGallery backup.")
            } catch (e: Exception) {
                overlays.toast("Could not restore that file")
            }
        }
    })
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun StickerItems() {
    val st = app.stickers
    val overlays = LocalOverlays.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    SettingRow(Icons.Rounded.AddPhotoAlternate, "Make a sticker", "Cut the subject out of a photo, refine it, save a transparent PNG",
        onClick = { com.zr.zr_gallery.ui.sticker.makeSticker(nav, scope) }, trailing = { Chevron() })
    SettingRow(Icons.Rounded.Edit, "Edit stickers", "Drag, pinch, flip or replace stickers anywhere they are placed", onClick = {
        com.zr.zr_gallery.ui.sticker.StickerEdit.start()
        overlays.toast("Sticker edit mode is on. Tap any sticker to change it.")
    }, trailing = { Chevron() })
    val ctx = androidx.compose.ui.platform.LocalContext.current
    SettingRow(Icons.Rounded.Share, "Add to WhatsApp", "Send your stickers as one WhatsApp sticker pack (3 to 30)", onClick = {
        scope.launch { com.zr.zr_gallery.ui.sticker.addStickersToWhatsApp(ctx, overlays) }
    }, trailing = { Chevron() })
    SwitchRow(Icons.Rounded.Visibility, "Show stickers", "Turn off to hide them everywhere without removing them", st.show, st::setShow)
    SwitchRow(Icons.Rounded.Layers, "Stickers over photos", "Off puts album page stickers behind the photos, on the background", st.inFront, st::setInFront)
    SwitchRow(Icons.Rounded.OpenInFull, "Hang over edges", "Stickers can stick out past an album card or page edge", st.overEdges, st::setOverEdges)
    SwitchRow(Icons.Rounded.BlurOn, "Soft shadow", "A light shadow under each sticker", st.shadow, st::setShadow)
    SliderRow(Icons.Rounded.Opacity, "Sticker opacity ${(st.opacity * 100).roundToInt()}%", st.opacity, 0.3f..1f, 0, st::setOpacity)

    Text("Library", color = Ink.onGlass, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
    if (st.library.isEmpty()) {
        Text("No stickers yet. Make one from any photo.", color = Ink.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
    } else {
        Text("Tap a sticker to edit, rename or delete it", color = Ink.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (sticker in st.library) {
                androidx.compose.runtime.key(sticker.id) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                        com.zr.zr_gallery.ui.sticker.StickerThumb(sticker.id, Modifier.size(72.dp).clickable {
                            com.zr.zr_gallery.ui.sticker.stickerActions(sticker.id, overlays, nav, scope)
                        })
                        Text(sticker.name, color = Ink.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    Text("Sticker maker", color = Ink.onGlass, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
    SwitchRow(Icons.Rounded.CenterFocusStrong, "Main subject only", "Start with small separate bits removed", st.keepLargest, st::setKeepLargest)
    SwitchRow(Icons.Rounded.BorderOuter, "White outline", "New stickers start with a die-cut white border", st.defaultOutline, st::setDefaultOutline)
    SwitchRow(Icons.Rounded.SaveAlt, "Save a PNG copy", "Also keep each sticker in Pictures/zrGallery/Stickers", st.saveCopy, st::setSaveCopy)

    SettingRow(Icons.Rounded.RestartAlt, "Remove all placed stickers", "Your sticker library stays", onClick = {
        scope.launch {
            if (st.placements.isNotEmpty() && overlays.confirm("Remove all placed stickers?", "They come off every album, card and page. The stickers stay in your library.", "Remove")) {
                st.clearAll()
                overlays.toast("All placed stickers removed")
            }
        }
    })
}

@Composable
private fun PrivacyItems() {
    val s = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    SettingRow(
        Icons.Rounded.Lock, "Hidden vault", "Locked with your fingerprint or screen lock",
        onClick = { scope.launch { openVault(nav, overlays) } }, trailing = { Chevron() },
    )
    SwitchRow(Icons.Rounded.LockOpen, "Lock button on the Albums page", "A quick way into the vault, next to the title",
        s.showVaultButton, s::setShowVaultButton)
}

@Composable
private fun SmartItems() {
    val s = app.settings
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val index = com.zr.zr_gallery.ui.common.rememberSmart()
    SwitchRow(Icons.Rounded.AutoAwesome, "Look at my photos", "Sorts photos and videos by what is in them, so you can search and get smart albums", s.smartOn, s::setSmartOn)
    com.zr.zr_gallery.ui.smart.ScanLine(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    if (s.smartOn) {
        SwitchRow(Icons.Rounded.TextFields, "Read words in photos", "Finds documents, receipts and IDs, and lets you search for text", s.smartText, s::setSmartText)
        SwitchRow(Icons.Rounded.Face, "Count faces", "For people, selfies and group photos. It never works out who somebody is.", s.smartFaces, s::setSmartFaces)
        SwitchRow(Icons.Rounded.Brush, "Creative picks", "Chooses photos and videos that suit collages and frames", s.creativePicks, s::setCreativePicks)
        SwitchRow(Icons.Rounded.BatteryChargingFull, "Only while charging", "Slower to finish, but never uses your battery", s.smartCharging, s::setSmartCharging)
    }
    SwitchRow(Icons.Rounded.Place, "Photo places", "Reads where photos were taken, for the map, trips and places", s.smartPlace) { on ->
        if (!on) s.setSmartPlace(false) else scope.launch {
            if (!app.insights.turnOnPlaces()) overlays.toast("Allow photo locations in Android's app settings first")
        }
    }
    SwitchRow(Icons.Rounded.EventNote, "Automatic albums", "Trips, big days and places, made from dates and locations", s.autoAlbums, s::setAutoAlbums)
    if (s.hiddenAuto.isNotEmpty()) SettingRow(Icons.Rounded.Visibility, "Show hidden smart albums", "${s.hiddenAuto.size} hidden", onClick = { s.showAllAuto() })
    if (index.insights.isNotEmpty()) SettingRow(Icons.Rounded.DeleteSweep, "Forget what was found", "${index.insights.size} photos and videos looked at", onClick = {
        scope.launch {
            if (overlays.confirm("Forget what was found?", "Your photos stay. Smart features start again from the beginning, or stay empty if they are off.", "Forget")) {
                app.insights.clear()
                app.insights.settingsChanged()
            }
        }
    })
    SettingRow(Icons.Rounded.Shield, "Everything stays on this phone", "No photo, word or place is uploaded. Google Play services may download the reading tools once.")
}

@Composable
private fun AboutItems() {
    SettingRow(Icons.Rounded.PhotoLibrary, "zrGallery", "Version $version")
    if (BuildConfig.BUILD_NUMBER > 0) {
        SettingRow(Icons.Rounded.BuildCircle, "Build", "GitHub Actions run #${BuildConfig.BUILD_NUMBER} · ${BuildConfig.GIT_SHA}")
    }
    SettingRow(Icons.Rounded.Public, "Map data", "Town names from GeoNames (geonames.org), CC BY 4.0. Coastlines and borders from Natural Earth.")
    SettingRow(Icons.Rounded.Shield, "Your photos stay on your phone", "Nothing is uploaded anywhere")
}
