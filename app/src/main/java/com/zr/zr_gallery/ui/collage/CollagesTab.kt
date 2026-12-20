package com.zr.zr_gallery.ui.collage

import com.zr.zr_gallery.ui.common.softScrollEdges
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.model.CollagePreset
import com.zr.zr_gallery.ui.common.PageTitle
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.collageSortEntries
import com.zr.zr_gallery.ui.common.navClearance
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.Overlays
import com.zr.zr_gallery.ui.glass.SheetAction
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.cardColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Third tab: saved collages with previews, in folders you make. */
@Composable
fun CollagesTab() {
    val settings = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    val folders = settings.collageFolders
    if (folder != null && folders.none { it.id == folder }) folder = null
    val presets = (if (folder == null) settings.collages else settings.collages.filter { it.folderId == folder }).let { list ->
        when (settings.collageSort) {
            "oldest" -> list.sortedBy { it.createdAt }
            "name" -> list.sortedBy { it.name.lowercase() }
            else -> list.sortedByDescending { it.createdAt }
        }
    }
    val sortAnchor = rememberAnchor()

    fun newFolder() = scope.launch {
        val name = overlays.askName("New folder", action = "Create") ?: return@launch
        folder = settings.createCollageFolder(name).id
    }

    fun folderMenu(id: String, name: String) = overlays.actions(name, listOf(
        SheetAction(Icons.Rounded.Edit, "Rename") {
            scope.launch { overlays.askName("Rename folder", name)?.let { settings.renameCollageFolder(id, it) } }
        },
        SheetAction(Icons.Rounded.Delete, "Delete folder", danger = true) {
            scope.launch {
                if (overlays.confirm("Delete \"$name\"?", "The collages inside move back to All.")) {
                    settings.deleteCollageFolder(id)
                    if (folder == id) folder = null
                }
            }
        },
    ))

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = cardColumns(maxWidth.value, 200f)
        val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize()
                .softScrollEdges(gridState, com.zr.zr_gallery.ui.common.statusTop() + 56.dp, com.zr.zr_gallery.ui.common.navClearance()),
            gridState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = navClearance()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                PageTitle(
                    "Collages",
                    if (presets.isEmpty()) "Select items in any album, then tap Collage" else "${presets.size} saved",
                ) {
                    GlassIconButton(Icons.AutoMirrored.Rounded.Sort, "Sort", { overlays.menu(sortAnchor.rect, collageSortEntries(settings)) }, Modifier.anchor(sortAnchor))
                    GlassIconButton(Icons.Rounded.Add, "New collage", { nav.push(Route.Collage()) })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "folders") {
                LazyRow(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FolderChip(Icons.Rounded.Dashboard, "All", folder == null, { folder = null }) }
                    items(folders, key = { it.id }) { f ->
                        val count = settings.collages.count { it.folderId == f.id }
                        FolderChip(Icons.Rounded.Folder, "${f.name}  $count", folder == f.id, { folder = f.id }) { folderMenu(f.id, f.name) }
                    }
                    item { FolderChip(Icons.Rounded.CreateNewFolder, "New folder", false, { newFolder() }) }
                }
            }
            if (presets.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    if (folder != null) {
                        Text(
                            "This folder is empty. Long-press a collage and pick Move to folder.",
                            color = Ink.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(28.dp),
                        )
                    } else {
                        Glass(Modifier.padding(4.dp), RoundedCornerShape(28.dp)) {
                            Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.DashboardCustomize, null, tint = Ink.accent, modifier = Modifier.size(52.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "Photos and videos play side by side in a collage. Drag the lines between tiles to resize them. Layouts you save show up here.",
                                    color = Ink.onGlass, textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { nav.push(Route.Collage()) }) {
                                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("New collage")
                                }
                            }
                        }
                    }
                }
            }
            items(presets, key = { it.id }) { p -> PresetCard(p, overlays, scope) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val fg = if (selected) Color.White else Ink.onGlass
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(19.dp))
            .background(if (selected) Ink.accent.copy(alpha = 0.85f) else Ink.onGlass.copy(alpha = 0.08f))
            .then(if (selected) Modifier else Modifier.border(1.dp, Ink.muted.copy(alpha = 0.3f), RoundedCornerShape(19.dp)))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = fg, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetCard(preset: CollagePreset, overlays: Overlays, scope: CoroutineScope) {
    val settings = app.settings
    val nav = LocalNav.current
    fun moveToFolder() = overlays.actions("Move \"${preset.name}\" to", buildList {
        add(SheetAction(Icons.Rounded.Dashboard, "No folder") { settings.moveCollageToFolder(preset.id, null) })
        for (f in settings.collageFolders) {
            add(SheetAction(if (preset.folderId == f.id) Icons.Rounded.CheckCircle else Icons.Rounded.Folder, f.name) {
                settings.moveCollageToFolder(preset.id, f.id)
            })
        }
        add(SheetAction(Icons.Rounded.CreateNewFolder, "New folder") {
            scope.launch {
                val name = overlays.askName("New folder", action = "Create") ?: return@launch
                settings.moveCollageToFolder(preset.id, settings.createCollageFolder(name).id)
            }
        })
    })
    Glass(
        Modifier.aspectRatio(0.72f).clip(RoundedCornerShape(24.dp)).combinedClickable(
            onClick = { nav.push(Route.Collage(presetId = preset.id)) },
            onLongClick = {
                overlays.actions(preset.name, listOf(
                    SheetAction(Icons.Rounded.Edit, "Rename") {
                        scope.launch { overlays.askName("Rename collage", preset.name)?.let { settings.renameCollage(preset.id, it) } }
                    },
                    SheetAction(Icons.Rounded.DriveFileMove, "Move to folder") { moveToFolder() },
                    SheetAction(Icons.Rounded.Delete, "Delete", danger = true) {
                        scope.launch {
                            if (overlays.confirm("Delete \"${preset.name}\"?", "Only the saved layout is deleted, not your photos.")) {
                                settings.deleteCollage(preset.id)
                            }
                        }
                    },
                ))
            },
        ),
        RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                CollageCanvas(
                    preset.root,
                    preset.style.copy(gap = preset.style.gap / 2, radius = preset.style.radius / 2),
                    Modifier.fillMaxSize(), interactive = false, previewCrops = preset.crops,
                )
            }
            Text(
                preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold, color = Ink.onGlass,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp),
            )
            Text("${preset.root.ids.size} items", fontSize = 12.sp, color = Ink.muted, modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp))
        }
    }
}
