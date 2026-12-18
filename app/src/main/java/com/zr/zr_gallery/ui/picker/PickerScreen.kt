package com.zr.zr_gallery.ui.picker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.ui.common.AssetTile
import com.zr.zr_gallery.ui.common.rememberItems
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.nav.LocalEntry
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink

/** Pick one or more photos and videos, in a tall glass sheet over the screen that asked. */
@Composable
fun PickerScreen(route: Route.Picker) {
    val nav = LocalNav.current
    val lib = rememberLibrary()
    val entry = LocalEntry.current
    // Phone folders come after the given sources, so anything can be picked.
    val sources = remember(lib.folders.size) {
        (route.sources + lib.folders.map { AlbumSource.folder(it) }).distinctBy { it.id }
    }
    var index by remember { mutableIntStateOf(0) }
    val picked = remember { mutableStateListOf<MediaItem>() }
    val source = sources[index.coerceIn(0, sources.lastIndex)]
    val items = rememberItems(source, lib)
    fun finish(list: List<MediaItem>) {
        if (list.isNotEmpty()) route.onPicked(list)
        nav.pop()
    }
    val t = entry?.anim?.value ?: 1f
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * t))
                .clickable(remember { MutableInteractionSource() }, indication = null) { nav.pop() },
        )
        // The sheet blurs the screen it opened over.
        val below = nav.entries.takeWhile { it.key != entry?.key }.asReversed()
            .firstNotNullOfOrNull { com.zr.zr_gallery.ui.glass.ScreenHaze.states[it.key] }
        androidx.compose.runtime.CompositionLocalProvider(com.zr.zr_gallery.ui.glass.LocalHaze provides below) {
        Glass(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.systemBars)
                .padding(8.dp).widthIn(max = 760.dp).fillMaxWidth().fillMaxHeight(0.9f)
                .graphicsLayer { translationY = (1f - t) * size.height * 0.4f }
                .clickable(remember { MutableInteractionSource() }, indication = null) {},
            RoundedCornerShape(30.dp), strong = true,
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).size(40.dp, 4.dp).background(Ink.muted, RoundedCornerShape(4.dp)))
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(route.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink.onGlass, modifier = Modifier.weight(1f))
                    if (route.multiple) Button(onClick = { finish(picked.toList()) }, enabled = picked.isNotEmpty()) { Text("Add ${picked.size}") }
                }
                if (sources.size > 1) {
                    LazyRow(Modifier.fillMaxWidth().height(44.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(sources, key = { _, s -> s.id }) { i, s ->
                            FilterChip(i == index, { index = i }, { Text(s.name) })
                        }
                    }
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(110.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(items, key = { it.key }) { item ->
                        val on = picked.any { it.key == item.key }
                        AssetTile(
                            item, 256, Modifier.aspectRatio(1f), selected = on, selecting = route.multiple, radius = 6,
                            favorite = app.settings.isFavorite(item.key),
                            onClick = {
                                if (!route.multiple) finish(listOf(item))
                                else if (on) picked.removeAll { it.key == item.key } else picked.add(item)
                            },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(0.dp))
        }
    }
}
