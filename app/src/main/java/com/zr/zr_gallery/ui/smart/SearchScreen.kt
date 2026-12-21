package com.zr.zr_gallery.ui.smart

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.Finder
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.categories
import com.zr.zr_gallery.ui.common.AssetTile
import com.zr.zr_gallery.ui.common.EmptyNote
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.ThumbImage
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.rememberSmart
import com.zr.zr_gallery.ui.common.softScrollEdges
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.home.SectionHeader
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.gridColumnsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows what can be typed. Names, dates and kinds work without the smart index. */
private val examples = listOf("video last month", "screenshot today", "december 2023", "favorite weekend", ">50mb video")
private val smartExamples = listOf("red car", "food -video", "receipt last month", "sunset beach", "cat or dog", "\"total\" 2024")

/**
 * One box that finds anything: things in the picture, words written in it,
 * places, dates, colours, file names and sizes, in any mix.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(route: Route.Search) {
    val s = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val lib = rememberLibrary()
    val index = rememberSmart()
    var box by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(route.query, TextRange(route.query.length))) }
    val query = box.text.trim()
    var found by remember { mutableStateOf<Finder.Found?>(null) }
    var foundFor by remember { mutableStateOf("") }
    var hints by remember { mutableStateOf<List<String>>(emptyList()) }
    fun put(text: String) { box = TextFieldValue(text, TextRange(text.length)) }

    LaunchedEffect(box.text, lib, index, s.favorites) {
        if (query.isEmpty()) { found = null; hints = emptyList(); return@LaunchedEffect }
        delay(if (query == foundFor) 600 else 140)
        val (f, h) = withContext(Dispatchers.Default) {
            Finder.find(query, lib, index, s) to if (box.text.endsWith(' ')) emptyList() else Finder.suggestions(box.text, lib, index, s)
        }
        found = f; hints = h; foundFor = query
    }
    val keyboard = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (route.query.isEmpty() && query.isEmpty()) { delay(320); runCatching { keyboard.requestFocus() } } }

    val top = statusTop()
    GlassScreen(bars = {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(10.dp))
                Glass(Modifier.weight(1f).height(46.dp), RoundedCornerShape(23.dp), strong = true) {
                    Row(Modifier.fillMaxSize().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, null, tint = Ink.muted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (box.text.isEmpty()) Text("Cars, food, Langkawi, March 2023…", color = Ink.muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicTextField(
                                box, { box = it }, Modifier.fillMaxWidth().focusRequester(keyboard), singleLine = true,
                                textStyle = TextStyle(color = Ink.onGlass, fontSize = 16.sp), cursorBrush = SolidColor(Ink.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { s.addRecentSearch(query); focus.clearFocus() }),
                            )
                        }
                        if (box.text.isNotEmpty()) Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).clickable { put(""); runCatching { keyboard.requestFocus() } },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, "Clear", tint = Ink.muted, modifier = Modifier.size(19.dp)) }
                    }
                }
            }
            if (hints.isNotEmpty() && query.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    hints.forEach { h -> Pill(null, h.trim()) { put("$h ") } }
                }
            }
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val columns = gridColumnsFor(s.columns.coerceAtLeast(3), maxWidth.value)
            val gap = if (s.flatGrid) 1.dp else s.photoGap.dp
            val cell = with(LocalDensity.current) { (maxWidth / columns).roundToPx() }
            val state = rememberLazyGridState()
            val pad = PaddingValues(start = 12.dp, end = 12.dp, top = top + 74.dp + (if (hints.isNotEmpty()) 46.dp else 0.dp), bottom = 60.dp)
            val f = found
            LazyVerticalGrid(
                GridCells.Fixed(columns), Modifier.fillMaxSize().softScrollEdges(state, top + 64.dp, 48.dp), state, pad,
                verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                fun wide(key: String, content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }
                if (query.isEmpty() || f == null) {
                    wide("start") {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (!s.smartOn) SmartOptIn() else ScanLine()
                            if (s.recentSearches.isNotEmpty()) {
                                SectionHeader("Recent") { TextButton({ s.clearRecentSearches() }) { Text("Clear") } }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    s.recentSearches.forEach { q -> Pill(Icons.Rounded.History, q) { put(q); focus.clearFocus() } }
                                }
                            }
                            SectionHeader("Try")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (if (s.smartOn) smartExamples + examples.take(2) else examples).forEach { q -> Pill(null, q) { put(q); focus.clearFocus() } }
                            }
                        }
                    }
                    val groups = categories.filter { index.members[it.id].orEmpty().isNotEmpty() }
                    if (groups.isNotEmpty()) wide("g-title") { SectionHeader("What's in your photos", Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                    items(groups, key = { "g-${it.id}" }) { c ->
                        val cover = remember(index, lib) { lib.all.firstOrNull { it.key in index.members[c.id].orEmpty() } }
                        CoverTile(c.name, index.members[c.id].orEmpty().size, cover) { put(c.name.lowercase()); s.addRecentSearch(c.name); focus.clearFocus() }
                    }
                    val towns = index.auto.filter { it.kind == "place" }.take(12)
                    if (towns.isNotEmpty()) wide("p-title") { SectionHeader("Places", Modifier.padding(top = 14.dp, bottom = 6.dp)) }
                    items(towns, key = { "p-${it.id}" }) { a ->
                        CoverTile(a.name, a.ids.size, a.ids.firstNotNullOfOrNull { lib.item(it) }) { put(a.name.lowercase()); focus.clearFocus() }
                    }
                } else {
                    wide("info") {
                        Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // What the search box understood, so a wrong guess is easy to spot.
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { f.understood.forEach { Tag(it) } }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (f.items.size == 1) "1 result" else "${f.items.size} results", color = Ink.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                if (f.items.isNotEmpty()) Pill(Icons.Rounded.BookmarkAdd, "Save as album") {
                                    scope.launch {
                                        val name = overlays.askName("Save this search", query.replaceFirstChar { it.uppercase() }) ?: return@launch
                                        s.saveSearch(name, query)
                                        overlays.toast("Saved. It's on the Smart tab and fills itself.")
                                    }
                                }
                            }
                        }
                    }
                    if (f.items.isEmpty()) wide("none") {
                        EmptyNote(
                            Icons.Rounded.SearchOff, "Nothing found",
                            when {
                                !s.smartOn -> "Only names, folders and dates can be searched now. Turn on smart features to search by what is in a photo."
                                app.insights.progress.value.running -> "Your phone is still looking through your photos, so more may turn up soon."
                                else -> "Try fewer words, or a more general one."
                            },
                        )
                    }
                    itemsIndexed(f.items, key = { _, it -> it.key }) { i, item ->
                        AssetTile(item, cell, Modifier.animateItem().aspectRatio(1f), favorite = s.isFavorite(item.key), radius = if (s.flatGrid) 0 else s.tileRadius,
                            onClick = { s.addRecentSearch(query); focus.clearFocus(); nav.push(Route.Viewer(f.items, i)) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverTile(name: String, count: Int, cover: MediaItem?, onClick: () -> Unit) {
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape((app.settings.tileRadius + 2).dp)).background(Ink.accent.copy(alpha = 0.25f)).clickable(onClick = onClick)) {
        if (cover != null) ThumbImage(cover, 256, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC0000000)))))
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("$count", color = Color(0xD9FFFFFF), fontSize = 12.sp)
        }
    }
}

/** A plain grid of items with a title, like "More like this". */
@Composable
fun ResultsScreen(route: Route.Results) {
    val s = app.settings
    val nav = LocalNav.current
    val lib = rememberLibrary()
    // Leave out what was deleted or hidden while this page was open.
    val items = remember(route.items, lib, s.hiddenAssets) { route.items.filter { lib.item(it.key) != null && it.key !in s.hiddenAssets } }
    val top = statusTop()
    GlassScreen(bars = {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
            Spacer(Modifier.width(12.dp))
            Text(route.title, color = Ink.onGlass, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = gridColumnsFor(s.columns.coerceAtLeast(2), maxWidth.value)
            val gap = if (s.flatGrid) 1.dp else s.photoGap.dp
            val cell = with(LocalDensity.current) { (maxWidth / columns).roundToPx() }
            val state = rememberLazyGridState()
            if (items.isEmpty()) EmptyNote(Icons.Rounded.SearchOff, "Nothing here", modifier = Modifier.align(Alignment.Center))
            LazyVerticalGrid(
                GridCells.Fixed(columns), Modifier.fillMaxSize().softScrollEdges(state, top + 64.dp, 48.dp), state,
                PaddingValues(start = gap, end = gap, top = top + 70.dp, bottom = 60.dp),
                verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                    AssetTile(item, cell, Modifier.animateItem().aspectRatio(1f), favorite = s.isFavorite(item.key), radius = if (s.flatGrid) 0 else s.tileRadius,
                        onClick = { nav.push(Route.Viewer(items, i)) })
                }
            }
        }
    }
}
