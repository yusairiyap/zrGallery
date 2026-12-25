package com.zr.zr_gallery.ui.smart

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.data.Library
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.SmartIndex
import com.zr.zr_gallery.data.formatSize
import com.zr.zr_gallery.data.isScreenshot
import com.zr.zr_gallery.model.Insight
import com.zr.zr_gallery.model.Shot
import com.zr.zr_gallery.model.similarGroups
import com.zr.zr_gallery.ui.common.AssetTile
import com.zr.zr_gallery.ui.common.EmptyNote
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.deleteFiles
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.rememberSmart
import com.zr.zr_gallery.ui.common.softScrollEdges
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.home.SectionHeader
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.gridColumnsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Items that belong together. In a group of similar shots the first one is the best. */
private class Pile(val title: String?, val items: List<MediaItem>)

private val kinds = listOf(
    Triple("similar", "Similar shots", Icons.Rounded.FilterNone),
    Triple("blurry", "Blurry", Icons.Rounded.BlurOn),
    Triple("screens", "Old screenshots", Icons.Rounded.Screenshot),
    Triple("videos", "Big videos", Icons.Rounded.Movie),
)

private fun piles(kind: String, lib: Library, index: SmartIndex, s: AppSettings): List<Pile> {
    val all = AlbumSource.visible(lib, s).filter { it.key !in s.hiddenAssets }
    return when (kind) {
        "similar" -> {
            val shots = all.filter { !it.isVideo }.mapNotNull { i ->
                index.insights[i.key]?.takeIf { it.done and Insight.LOOK != 0 }?.let { Shot(i.key, i.dateMs, it.hash, it.sharp, i.width.toLong() * i.height, i.size) }
            }
            similarGroups(shots).map { g -> g.mapNotNull { lib.item(it.id) } }.filter { it.size > 1 }
                .map { g -> Pile("${g.size} alike · ${formatSize(g.drop(1).sumOf { it.size })} to free", g) }
        }
        "blurry" -> listOf(Pile(null, all.filter { i ->
            val it = index.insights[i.key]
            it != null && !i.isVideo && !i.isScreenshot && it.done and Insight.LOOK != 0 && it.sharp < 0.1f && it.text.length < 25 && it.bright > 0.03f
        }))
        "screens" -> {
            val old = System.currentTimeMillis() - 30L * 86_400_000
            listOf(Pile(null, all.filter { it.isScreenshot && it.dateMs < old }))
        }
        else -> listOf(Pile(null, all.filter { it.isVideo && it.size > 40L shl 20 }.sortedByDescending { it.size }))
    }.filter { it.items.isNotEmpty() }
}

/** Finds things that only take up room. Nothing goes without a tap on Delete and Android's own question. */
@Composable
fun CleanupScreen() {
    val s = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val lib = rememberLibrary()
    val index = rememberSmart()
    var kind by rememberSaveable { mutableStateOf("similar") }
    var piles by remember { mutableStateOf<List<Pile>?>(null) }
    var picked by remember(kind) { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(kind, lib, index, s.hiddenAssets) { piles = withContext(Dispatchers.Default) { piles(kind, lib, index, s) } }
    val shown = piles.orEmpty()
    val items = remember(shown) { shown.flatMap { it.items } }
    val chosen = remember(items, picked) { items.filter { it.key in picked } }
    val needsSmart = !s.smartOn && (kind == "similar" || kind == "blurry")
    val top = statusTop()

    GlassScreen(bars = {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = top + 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(12.dp))
                Text("Clean up", color = Ink.onGlass, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEach { (id, name, icon) -> Pill(icon, name, active = kind == id) { if (kind != id) { piles = null; kind = id } } }
            }
        }
        if (chosen.isNotEmpty()) Button(
            onClick = {
                scope.launch {
                    val gone = deleteFiles(overlays, chosen)
                    picked = picked - gone.toSet()
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp),
        ) {
            Icon(Icons.Rounded.Delete, null)
            Spacer(Modifier.width(8.dp))
            Text("Delete ${chosen.size} · ${formatSize(chosen.sumOf { it.size })}")
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = gridColumnsFor(if (kind == "similar") 4 else 3, maxWidth.value)
            val cell = with(LocalDensity.current) { (maxWidth / columns).roundToPx() }
            val state = rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Fixed(columns), Modifier.fillMaxSize().softScrollEdges(state, top + 118.dp, 48.dp), state,
                PaddingValues(start = 12.dp, end = 12.dp, top = top + 122.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            needsSmart -> SmartOptIn()
                            piles == null -> Text("Looking…", color = Ink.muted)
                            shown.isEmpty() -> EmptyNote(Icons.Rounded.CleaningServices, "All tidy", "Nothing to clean up here.")
                            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${items.size} items · ${formatSize(items.sumOf { it.size })}", color = Ink.muted, modifier = Modifier.weight(1f))
                                TextButton({
                                    // Of similar shots the best one stays; favourites always stay.
                                    val all = shown.flatMap { p -> if (kind == "similar") p.items.drop(1) else p.items }.filter { !s.isFavorite(it.key) }.map { it.key }.toSet()
                                    picked = if (picked.containsAll(all)) emptySet() else all
                                }) { Text(if (picked.isEmpty()) (if (kind == "similar") "Keep the best" else "Select all") else "Change all") }
                            }
                        }
                        if (kind == "similar" || kind == "blurry") ScanLine()
                    }
                }
                for ((n, p) in shown.withIndex()) {
                    if (p.title != null) item(span = { GridItemSpan(maxLineSpan) }, key = "t-${p.items.first().key}") {
                        SectionHeader(p.title, Modifier.padding(top = 8.dp)) {
                            TextButton({ nav.push(Route.Viewer(p.items, 0)) }) { Text("Compare") }
                        }
                    }
                    itemsIndexed(p.items, key = { _, it -> "$n-${it.key}" }) { i, item ->
                        AssetTile(
                            item, cell, Modifier.aspectRatio(1f), selected = item.key in picked, selecting = true, favorite = s.isFavorite(item.key), radius = s.tileRadius,
                            onClick = { picked = if (item.key in picked) picked - item.key else picked + item.key },
                            onLongClick = { nav.push(Route.Viewer(p.items, i)) },
                        )
                    }
                }
            }
        }
    }
}
