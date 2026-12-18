package com.zr.zr_gallery.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.South
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.glass.ScreenHaze
import com.zr.zr_gallery.ui.glass.HazeSource
import com.zr.zr_gallery.ui.glass.rememberScreenHaze
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.theme.Ink
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

/** Window width in dp, after the UI size setting. */
val LocalWidthDp = staticCompositionLocalOf { 400f }

val isTablet: Boolean @Composable get() = LocalWidthDp.current >= 720f
val isWide: Boolean @Composable get() = LocalWidthDp.current >= 980f

/** Bottom room so content can scroll above the floating nav bar. */
@Composable
fun navClearance(): androidx.compose.ui.unit.Dp {
    if (isTablet) return 24.dp
    val d = LocalDensity.current
    return 110.dp + with(d) { WindowInsets.navigationBars.getBottom(d).toDp() }
}

@Composable
fun statusTop(): androidx.compose.ui.unit.Dp {
    val d = LocalDensity.current
    return with(d) { WindowInsets.statusBars.getTop(d).toDp() }
}

/**
 * A screen's blur source. Everything drawn in [content] can be blurred by
 * glass bars drawn in [bars], which sit on top and outside the source.
 */
@Composable
fun GlassScreen(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit = { AppBackdrop(Modifier.fillMaxSize()) },
    bars: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    // Two blur sources: the whole screen for the bars on top, and the
    // backdrop alone for glass inside the content (titles, cards, chips),
    // so every panel gets the same frosted look without blurring itself.
    val state = rememberScreenHaze()
    val backdrop = remember { HazeState() }
    Box(modifier.fillMaxSize()) {
        HazeSource(state, Modifier.fillMaxSize(), inner = backdrop) {
            Box(Modifier.fillMaxSize().haze(backdrop)) { background() }
            content()
        }
        CompositionLocalProvider(LocalHaze provides state) { bars() }
    }
}

/** Keeps a component's window position, for menus that open from it. */
class Anchor {
    var rect: Rect = Rect.Zero
}

@Composable
fun rememberAnchor() = remember { Anchor() }

fun Modifier.anchor(a: Anchor) = onGloballyPositioned { a.rect = it.boundsInWindow() }

/** Big title at the top of a tab or album, with glass buttons on the right. */
@Composable
fun PageTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    val narrow = LocalWidthDp.current < 360f
    Row(
        // No side padding: the title lines up with the content edge of whatever list it sits in.
        modifier.fillMaxWidth().padding(top = statusTop() + 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (narrow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold, color = Ink.onGlass,
            )
            if (subtitle != null) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Ink.muted, fontSize = 14.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

data class NavItem(val icon: ImageVector, val selectedIcon: ImageVector, val label: String)

/** Floating pill navigation: across the bottom on phones, down the left on tablets. */
@Composable
fun GlassNav(items: List<NavItem>, index: Int, vertical: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val compact = !vertical && LocalWidthDp.current < 340f
    Glass(modifier, shape = RoundedCornerShape(34.dp), strong = true) {
        val buttons: @Composable () -> Unit = {
            items.forEachIndexed { i, item ->
                NavButton(item, i == index, vertical, compact) { onChange(i) }
            }
        }
        if (vertical) Column(Modifier.padding(6.dp)) { buttons() } else Row(Modifier.padding(6.dp)) { buttons() }
    }
}

@Composable
private fun NavButton(item: NavItem, selected: Boolean, vertical: Boolean, compact: Boolean, onClick: () -> Unit) {
    val accent = Ink.accent
    val color by animateColorAsState(if (selected) accent else Ink.muted, label = "c")
    val bg by animateColorAsState(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent, label = "b")
    val shape = RoundedCornerShape(28.dp)
    val inner = Modifier
        // On the side rail every button is the same width, so icons and labels line up.
        .then(if (vertical) Modifier.width(76.dp) else Modifier)
        .padding(2.dp)
        .background(bg, shape)
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
        .animateContentSize()
        .padding(
            horizontal = if (vertical) 4.dp else if (compact) 12.dp else if (selected) 18.dp else 14.dp,
            vertical = 12.dp,
        )
    if (vertical) {
        Column(inner, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (selected) item.selectedIcon else item.icon, item.label, tint = color, modifier = Modifier.size(24.dp))
            Text(item.label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(inner, verticalAlignment = Alignment.CenterVertically) {
            Icon(if (selected) item.selectedIcon else item.icon, item.label, tint = color, modifier = Modifier.size(24.dp))
            if (selected && !compact) {
                Spacer(Modifier.width(8.dp))
                Text(item.label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

val itemSortLabels = mapOf("newest" to "Newest first", "oldest" to "Oldest first", "edited" to "Recently changed", "name" to "File name")
private val itemSortIcons = mapOf("newest" to Icons.Rounded.South, "oldest" to Icons.Rounded.North, "edited" to Icons.Rounded.EditCalendar, "name" to Icons.Rounded.SortByAlpha)
val albumSortLabels = mapOf("custom" to "My order", "name" to "Name", "count" to "Most items", "newest" to "Newest photo")
private val albumSortIcons = mapOf("custom" to Icons.Rounded.DragIndicator, "name" to Icons.Rounded.SortByAlpha, "count" to Icons.Rounded.FormatListNumbered, "newest" to Icons.Rounded.Schedule)
val collageSortLabels = mapOf("newest" to "Newest first", "oldest" to "Oldest first", "name" to "Name")

fun itemSortEntries(s: AppSettings): List<MenuEntry> = listOf(MenuEntry.Header("Photos and videos")) +
    AppSettings.itemSorts.map { id -> MenuEntry.Item(itemSortIcons.getValue(id), itemSortLabels.getValue(id), checked = s.itemSort == id) { s.setItemSort(id) } }

fun albumSortEntries(s: AppSettings): List<MenuEntry> = listOf(MenuEntry.Header("Albums")) +
    AppSettings.albumSorts.map { id ->
        MenuEntry.Item(
            albumSortIcons.getValue(id), albumSortLabels.getValue(id),
            subtitle = if (id == "custom") "Hold a card and drag it" else null,
            checked = s.albumSort == id,
        ) { s.setAlbumSort(id) }
    }

fun collageSortEntries(s: AppSettings): List<MenuEntry> = listOf(MenuEntry.Header("Collages")) +
    AppSettings.collageSorts.map { id -> MenuEntry.Item(itemSortIcons[id] ?: Icons.Rounded.SortByAlpha, collageSortLabels.getValue(id), checked = s.collageSort == id) { s.setCollageSort(id) } }

/** A small "empty" message in the middle of a page. */
@Composable
fun EmptyNote(icon: ImageVector, title: String, body: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Ink.muted, modifier = Modifier.size(48.dp))
        Spacer(Modifier.size(12.dp))
        Text(title, color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (body != null) {
            Spacer(Modifier.size(6.dp))
            Text(body, color = Ink.muted, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}


