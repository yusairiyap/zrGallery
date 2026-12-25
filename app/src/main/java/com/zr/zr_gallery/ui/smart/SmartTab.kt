package com.zr.zr_gallery.ui.smart

import com.zr.zr_gallery.ui.common.softScrollEdges
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.model.categories
import com.zr.zr_gallery.ui.common.rememberSmart
import com.zr.zr_gallery.ui.common.AlbumCard
import com.zr.zr_gallery.ui.common.PageTitle
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.holdToPeek
import com.zr.zr_gallery.ui.common.itemSortEntries
import com.zr.zr_gallery.ui.common.itemSortLabels
import com.zr.zr_gallery.ui.common.navClearance
import com.zr.zr_gallery.ui.common.pinchColumns
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.home.SectionHeader
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.albumColumnsFor
import com.zr.zr_gallery.ui.theme.maxAlbumColumns
import java.util.Calendar

private class Group(val title: String, val albums: List<AlbumSource>, val hideEmpty: Boolean = true, /** Shown until "Show all" is tapped. */ val first: Int = Int.MAX_VALUE)

private val paperwork = setOf("documents", "receipts", "ids", "text")

/** Second tab: albums the app builds for you. Groups other than Library hide empty albums. */
@Composable
fun SmartTab() {
    val settings = app.settings
    val lib = rememberLibrary()
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val haptic = LocalHapticFeedback.current
    val day = Calendar.getInstance().let { "${it.get(Calendar.YEAR)}-${it.get(Calendar.DAY_OF_YEAR)}" }
    val index = rememberSmart()
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val groups = remember(day, index, settings.savedSearches, settings.hiddenAuto, settings.smartOn, settings.creativePicks) {
        fun made(kind: String) = index.auto.filter { it.kind == kind }.map { AlbumSource.auto(it) }
        val things = if (settings.smartOn) categories.partition { it.id in paperwork } else (emptyList<com.zr.zr_gallery.model.Category>() to emptyList())
        listOf(
            Group("Library", listOf(AlbumSource.recent(), AlbumSource.photos(), AlbumSource.videos(), AlbumSource.favorites()), hideEmpty = false),
            Group("Moments", listOf(AlbumSource.onThisDay())),
            Group("Your searches", settings.savedSearches.map { AlbumSource.search(it) }, hideEmpty = false),
            Group("Picked for you", if (settings.smartOn && settings.creativePicks) listOf(AlbumSource.creative()) else emptyList()),
            Group("Trips", made("trip"), first = 6),
            Group("Big days", made("event"), first = 6),
            Group("Places", made("place"), first = 6),
            // The fullest groups come first, so the page starts with what this library is about.
            Group("Things", things.second.sortedByDescending { index.members[it.id]?.size ?: 0 }.map { AlbumSource.category(it) }, first = 9),
            Group("Paperwork", things.first.map { AlbumSource.category(it) }),
            Group("Kinds", listOf(
                AlbumSource.screenshots(), AlbumSource.camera(), AlbumSource.downloads(), AlbumSource.panoramas(),
                AlbumSource.gifs(), AlbumSource.longVideos(), AlbumSource.bigFiles(),
            )),
            Group("Made in zrGallery", listOf(AlbumSource.collages(), AlbumSource.snaps()), hideEmpty = false),
        ).map { g -> Group(g.title, g.albums.filter { it.id !in settings.hiddenAuto }, g.hideEmpty, g.first) }
    }
    // Counting is a quick filter over the in-memory index.
    val shown = remember(groups, lib, settings.notIn, settings.hiddenAssets, settings.hiddenAlbums, settings.listHiddenAlbums, settings.favorites, settings.collageFolderId, settings.snapFolderId) {
        groups.map { g ->
            g to if (!g.hideEmpty || !lib.loaded) g.albums else g.albums.filter { it.items(lib, settings).isNotEmpty() }
        }.filter { it.second.isNotEmpty() }
    }
    var peek by remember { mutableStateOf(false) }
    val setPeek: (Boolean) -> Unit = { if (it != peek) { if (it) haptic.performHapticFeedback(HapticFeedbackType.LongPress); peek = it } }
    val peekAlpha by animateFloatAsState(if (peek) 0f else 1f, tween(220), label = "peek")
    var pinching by remember { mutableStateOf(false) }
    val sortAnchor = rememberAnchor()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val columns = albumColumnsFor(widthDp, false, settings.smartColumns)
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize().alpha(peekAlpha)
                .pinchColumns(columns, 1, maxAlbumColumns(widthDp, false), { if (!com.zr.zr_gallery.ui.sticker.StickerEdit.editing) settings.setSmartColumns(it) }, { pinching = it && !com.zr.zr_gallery.ui.sticker.StickerEdit.editing })
                .softScrollEdges(gridState, com.zr.zr_gallery.ui.common.statusTop() + 56.dp, com.zr.zr_gallery.ui.common.navClearance()),
            gridState,
            contentPadding = PaddingValues(start = (settings.albumGap + 2).dp, end = (settings.albumGap + 2).dp),
            verticalArrangement = Arrangement.spacedBy(settings.albumGap.dp),
            horizontalArrangement = Arrangement.spacedBy(settings.albumGap.dp),
            userScrollEnabled = !pinching,
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                PageTitle("Smart albums", itemSortLabels[settings.itemSort], Modifier.holdToPeek(setPeek)) {
                    GlassIconButton(Icons.Rounded.Search, "Search", { nav.push(Route.Search()) })
                    GlassIconButton(Icons.AutoMirrored.Rounded.Sort, "Sort", {
                        overlays.menu(sortAnchor.rect, itemSortEntries(settings))
                    }, Modifier.anchor(sortAnchor))
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "tools") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(Icons.Rounded.Map, "Photo map", Modifier.weight(1f)) { nav.push(Route.PhotoMap()) }
                    Pill(Icons.Rounded.CleaningServices, "Clean up", Modifier.weight(1f)) { nav.push(Route.Cleanup) }
                }
            }
            if (!settings.smartOn) item(span = { GridItemSpan(maxLineSpan) }, key = "optin") { SmartOptIn(Modifier.animateItem()) }
            item(span = { GridItemSpan(maxLineSpan) }, key = "progress") { ScanLine() }
            for ((g, albums) in shown) {
                val whole = g.title in open || albums.size <= g.first
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-${g.title}") {
                    SectionHeader(g.title, Modifier.animateItem().holdToPeek(setPeek)) {
                        if (albums.size > g.first) androidx.compose.material3.TextButton({ open = if (whole) open - g.title else open + g.title }) {
                            androidx.compose.material3.Text(if (whole) "Show less" else "Show all ${albums.size}")
                        }
                    }
                }
                items(if (whole) albums else albums.take(g.first), key = { it.id }) { a ->
                    // Cards glide to their new places when a pinch changes the columns, as on the Albums tab.
                    AlbumCard(a, Modifier.animateItem().aspectRatio(0.82f), onClick = { nav.push(Route.Album(a)) },
                        onLongClick = if (a.isGuess || a.group == "searches") ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); smartAlbumActions(a, scope, overlays) }) else null)
                }
                if (g.title == "Made in zrGallery") item(key = "stickers") {
                    com.zr.zr_gallery.ui.sticker.StickersCard(Modifier.animateItem().aspectRatio(0.82f)) { nav.push(Route.Stickers) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "end") {
                Box(Modifier.fillMaxWidth().height(navClearance() + 40.dp).holdToPeek(setPeek))
            }
        }
    }
}
