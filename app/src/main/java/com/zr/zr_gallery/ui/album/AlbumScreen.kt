package com.zr.zr_gallery.ui.album

import com.zr.zr_gallery.ui.common.softScrollEdges
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.moved
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.common.AssetTile
import com.zr.zr_gallery.ui.common.FolderBackground
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.Shimmer
import com.zr.zr_gallery.ui.common.addToAlbum
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.deleteFiles
import com.zr.zr_gallery.ui.common.dragOut
import com.zr.zr_gallery.ui.common.holdToPeek
import com.zr.zr_gallery.ui.common.ExpandableBar
import com.zr.zr_gallery.ui.common.itemSortEntries
import com.zr.zr_gallery.ui.common.moveOrCopyFiles
import com.zr.zr_gallery.ui.common.pinchColumns
import com.zr.zr_gallery.ui.common.rememberAccent
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.common.rememberItems
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.common.swipeSelect
import com.zr.zr_gallery.ui.common.keyAt
import com.zr.zr_gallery.ui.common.scrollPx
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.zr.zr_gallery.ui.common.rememberHideOnScroll
import com.zr.zr_gallery.ui.common.tileGestures
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.AccentScope
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.gridColumnsFor
import kotlinx.coroutines.launch
import com.zr.zr_gallery.ui.viewer.useAs
import com.zr.zr_gallery.ui.sticker.StickerEdit
import com.zr.zr_gallery.ui.sticker.StickerLayer
import com.zr.zr_gallery.ui.sticker.createFrom
import com.zr.zr_gallery.ui.sticker.rememberStickerTarget
import com.zr.zr_gallery.ui.common.deleteFolder
import com.zr.zr_gallery.ui.sticker.stickerMenuSubtitle
import com.zr.zr_gallery.data.tileSurface
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.ui.zIndex
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * One folder, smart album or album made here: its background, a uniform
 * or masonry grid, and multi-select for collages, slideshows and more.
 */
@Composable
fun AlbumScreen(source: AlbumSource, embedded: Boolean = false, inVault: Boolean = false) {
    val settings = app.settings
    val background = settings.backgroundFor(source.id)
    val lib = rememberLibrary()
    val accent = rememberAccent(background?.let { lib.item(it) })
    AccentScope(accent) {
        AlbumBody(source, embedded, inVault, background)
    }
}

@Composable
private fun AlbumBody(source: AlbumSource, embedded: Boolean, inVault: Boolean, background: String?) {
    val settings = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val lib = rememberLibrary()
    val all = rememberItems(source, lib, includeHidden = inVault)
    val visible = remember(all, inVault, settings.hiddenAssets) {
        if (inVault && source.id == "smart:hidden") all.filter { it.key in settings.hiddenAssets } else all
    }
    val selected = remember { mutableStateListOf<String>() }
    val selecting = selected.isNotEmpty()
    var arranging by rememberSaveable { mutableStateOf(false) }
    var peek by remember { mutableStateOf(false) }
    var pinching by remember { mutableStateOf(false) }
    val customId = source.customId
    val accent = MaterialTheme.colorScheme.primary
    val stickers = app.stickers
    val stickerSurface = "album:${source.id}"
    val entry = com.zr.zr_gallery.ui.nav.LocalEntry.current
    val onTop = embedded || nav.top.key == entry?.key
    // In sticker edit mode, the Add button puts new stickers on the page that is showing.
    androidx.compose.runtime.LaunchedEffect(StickerEdit.editing, onTop) {
        if (StickerEdit.editing && onTop) StickerEdit.setTarget(stickerSurface, source.name)
    }
    val stickersInFront = stickers.inFront || StickerEdit.editing

    BackHandler(enabled = selecting || arranging) { selected.clear(); arranging = false }

    fun toggle(item: MediaItem) { if (!selected.remove(item.key)) selected.add(item.key) }
    // Swipe to select: what was ticked when the swipe began, so moving back undoes.
    var swipeBase by remember { mutableStateOf<Set<String>?>(null) }
    fun swipeSpan(start: Any, now: Any) {
        val base = swipeBase ?: selected.toSet().also { swipeBase = it }
        val a = visible.indexOfFirst { it.key == start }
        val b = visible.indexOfFirst { it.key == now }
        if (a < 0 || b < 0) return
        val adding = start !in base
        val range = visible.subList(minOf(a, b), maxOf(a, b) + 1).mapTo(HashSet()) { it.key }
        val target = if (adding) base + range else base - range
        val before = selected.size
        selected.removeAll { it !in target }
        visible.forEach { if (it.key in target && it.key !in selected) selected.add(it.key) }
        if (selected.size != before) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun swipeEnd() { swipeBase = null }
    fun selectedItems() = visible.filter { it.key in selected }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun openViewer(i: Int) = nav.push(Route.Viewer(visible, i, source, inVault))
    val setPeek: (Boolean) -> Unit = { v ->
        if (!(v && (selecting || arranging)) && peek != v) {
            if (v) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            peek = v
        }
    }
    val menuAnchor = rememberAnchor()
    val gridAlpha by animateFloatAsState(if (peek) 0f else 1f, tween(220), label = "peek")
    val top = statusTop()
    val barWatch = rememberHideOnScroll()
    val barHide by animateFloatAsState(
        if (barWatch.hidden && !selecting && !arranging) 1f else 0f,
        tween(300, easing = FastOutSlowInEasing), label = "barHide",
    )

    fun menu(): List<MenuEntry> = buildList {
        val custom = customId != null
        if (custom) {
            add(MenuEntry.Item(Icons.Rounded.AddPhotoAlternate, "Add items") {
                nav.push(Route.Picker("Add to ${source.name}", listOf(AlbumSource.recent()), multiple = true) { picked ->
                    val n = settings.addToAlbum(customId!!, picked.map { it.key })
                    overlays.toast("$n added")
                })
            })
            add(MenuEntry.Item(Icons.Rounded.SwapHoriz, "Arrange items", "Hold and drag to a new spot") { selected.clear(); arranging = true })
        }
        add(MenuEntry.Item(Icons.Rounded.Checklist, "Select items", "Or long-press any item") { visible.firstOrNull()?.let { selected.add(it.key) } })
        add(MenuEntry.Item(Icons.Rounded.Wallpaper, if (custom) "Album background" else "Folder background", "Any photo or video, it loops") {
            nav.push(Route.Picker(if (custom) "Album background" else "Folder background", listOf(source, AlbumSource.recent())) { picked ->
                picked.firstOrNull()?.let { settings.setBackground(source.id, it.key) }
            })
        })
        if (background != null) add(MenuEntry.Item(Icons.Rounded.HideImage, "Remove background") { settings.setBackground(source.id, null) })
        add(MenuEntry.Item(Icons.Rounded.EmojiEmotions, "Sticker", stickerMenuSubtitle(stickerSurface)) {
            // Edit mode: the bar at the top has Add, Reset and Remove.
            selected.clear(); arranging = false
            StickerEdit.start(stickerSurface, source.name)
        })
        if (!source.isSmart && !inVault && !custom) add(MenuEntry.Item(Icons.Rounded.Lock, "Move folder to vault") {
            settings.setAlbumHidden(source.id, true)
            if (!embedded) nav.pop()
        })
        if (inVault && !source.isSmart) add(MenuEntry.Item(Icons.Rounded.LockOpen, "Take folder out of vault") {
            settings.setAlbumHidden(source.id, false)
            nav.pop()
        })
        if (custom) add(MenuEntry.Item(Icons.Rounded.Delete, "Delete album", "Your photos and videos stay where they are", danger = true) {
            scope.launch {
                if (overlays.confirm("Delete \"${source.name}\"?", "Only the album goes. Your photos and videos stay where they are.")) {
                    settings.deleteAlbum(customId!!)
                    app.stickers.clearGroup(stickerSurface)
                    if (!embedded) nav.pop()
                }
            }
        })
        if (settings.notIn[source.id].orEmpty().isNotEmpty()) add(MenuEntry.Item(Icons.Rounded.AutoAwesome, "Put back what I took out", "${settings.notIn[source.id]?.size} items") {
            settings.setNotIn(source.id, settings.notIn[source.id].orEmpty(), false)
        })
        if (source.isFolder && !inVault) add(MenuEntry.Item(Icons.Rounded.Delete, "Delete folder", "Moves its ${visible.size} items to the phone's trash", danger = true) {
            scope.launch {
                val gone = deleteFolder(overlays, source.name, all)
                if (gone && !embedded) nav.pop()
            }
        })
        if (!custom) { add(MenuEntry.Divider); addAll(itemSortEntries(settings)) }
    }

    GlassScreen(
        background = {
            if (!embedded) AppBackdrop(Modifier.fillMaxSize())
            if (background != null) FolderBackground(background, Modifier.fillMaxSize(), full = settings.hqBackgrounds)
            // Stickers behind the photos, on the background.
            if (!stickersInFront) StickerLayer(stickerSurface, Modifier.fillMaxSize(), source.name)
        },
        bars = {
            // Stickers over the photos, under the bars.
            if (stickersInFront) StickerLayer(stickerSurface, Modifier.fillMaxSize(), source.name)
            // Top bar.
            Row(
                Modifier.fillMaxWidth()
                    .graphicsLayer {
                        // Tucks up out of the way while scrolling down, like the bottom bar.
                        translationY = -barHide * (size.height + (top + 10.dp).toPx())
                        alpha = gridAlpha * (1f - barHide)
                    }
                    .padding(start = 12.dp, end = 12.dp, top = top + 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    arranging -> GlassIconButton(Icons.Rounded.Check, "Done", { arranging = false }, active = true)
                    selecting -> GlassIconButton(Icons.Rounded.Close, "Clear selection", { selected.clear() })
                    !embedded -> GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    when { arranging -> "Hold and drag to arrange"; selecting -> "${selected.size} selected"; else -> "" },
                    color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                when {
                    arranging -> {}
                    selecting -> GlassIconButton(Icons.Rounded.SelectAll, "Select all", {
                        visible.forEach { if (it.key !in selected) selected.add(it.key) }
                    })
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(
                            if (settings.masonry) Icons.Rounded.GridView else Icons.Rounded.Dashboard,
                            if (settings.masonry) "Uniform grid" else "Masonry grid",
                            { settings.setMasonry(!settings.masonry) },
                        )
                        GlassIconButton(Icons.Rounded.Slideshow, "Slideshow", {
                            if (visible.isNotEmpty()) nav.push(Route.Slideshow(visible))
                        })
                        GlassIconButton(Icons.Rounded.MoreVert, "More", { overlays.menu(menuAnchor.rect, menu()) }, Modifier.anchor(menuAnchor))
                    }
                }
            }
            // Selection actions.
            AnimatedVisibility(
                selecting,
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Glass(
                    Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 16.dp).widthIn(max = 640.dp),
                    shape = RoundedCornerShape(32.dp), strong = true,
                ) {
                    val actions = buildList<@Composable () -> Unit> {
                        add { ActionButton(Icons.Rounded.AutoAwesome, "Create") {
                            createFrom(selectedItems(), scope, overlays, nav) { selected.clear() }
                        } }
                        add { ActionButton(Icons.Rounded.Slideshow, "Slideshow") { nav.push(Route.Slideshow(selectedItems())) } }
                        add { ActionButton(Icons.Rounded.Favorite, "Favorite") {
                            val ids = selectedItems().map { it.key }
                            settings.setFavorites(ids, !ids.all(settings::isFavorite)); selected.clear()
                        } }
                        if (!inVault) add { ActionButton(Icons.Rounded.PhotoAlbum, "Album") {
                            scope.launch { if (addToAlbum(overlays, selectedItems())) selected.clear() }
                        } }
                        if (customId != null) {
                            add { ActionButton(Icons.Rounded.DriveFileMove, "Move") {
                                scope.launch { if (addToAlbum(overlays, selectedItems(), customId, move = true)) selected.clear() }
                            } }
                            add { ActionButton(Icons.Rounded.RemoveCircleOutline, "Remove") {
                                settings.removeFromAlbum(customId, selectedItems().map { it.key })
                                overlays.toast("Removed from album. The files are untouched.")
                                selected.clear()
                            } }
                        }
                        if (source.isGuess) add { ActionButton(Icons.Rounded.RemoveCircleOutline, "Not here") {
                            val ids = selectedItems().map { it.key }
                            settings.setNotIn(source.id, ids, true)
                            overlays.toast("Taken out of ${source.name}. The files are untouched.")
                            selected.clear()
                        } }
                        val folderId = if (source.isFolder) source.id else null
                        add { ActionButton(Icons.Outlined.DriveFileMove, "Move file") {
                            scope.launch { if (moveOrCopyFiles(overlays, selectedItems(), true, folderId) > 0) selected.clear() }
                        } }
                        add { ActionButton(Icons.Rounded.FileCopy, "Copy file") {
                            scope.launch { if (moveOrCopyFiles(overlays, selectedItems(), false, folderId) > 0) selected.clear() }
                        } }
                        add { ActionButton(Icons.Rounded.Delete, "Delete") {
                            scope.launch { if (deleteFiles(overlays, selectedItems()).isNotEmpty()) selected.clear() }
                        } }
                        if (selected.size == 1) add { ActionButton(Icons.Rounded.Wallpaper, "Use as") {
                            val item = selectedItems().firstOrNull() ?: return@ActionButton
                            scope.launch { useAs(context, overlays, settings, item, source); selected.clear() }
                        } }
                        add { ActionButton(if (inVault) Icons.Rounded.LockOpen else Icons.Rounded.Lock, if (inVault) "Unhide" else "Hide") {
                            settings.setAssetsHidden(selectedItems().map { it.key }, !inVault)
                            overlays.toast(if (inVault) "Moved out of the vault" else "Moved to the vault")
                            selected.clear()
                        } }
                    }
                    ExpandableBar(actions, Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
                }
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(barWatch)) {
            val widthDp = maxWidth.value
            val columns = gridColumnsFor(settings.columns, widthDp)
            val masonry = settings.masonry && !arranging
            val flat = settings.gridStyle == "flat"
            val side = if (flat) 0.dp else (settings.photoGap + if (masonry) 6 else 2).dp
            // Edge to edge still keeps a hairline between photos so they read apart.
            val gap = if (flat) 1.dp else settings.photoGap.dp
            val radius = if (flat) 0 else settings.tileRadius
            val d = LocalDensity.current
            val cellPx = with(d) { ((maxWidth - side * 2) / columns).roundToPx() }
            val header: @Composable () -> Unit = {
                Column(
                    Modifier.fillMaxWidth().holdToPeek(setPeek)
                        .padding(start = 14.dp, end = 14.dp, top = top + 76.dp + if (background == null) 8.dp else 120.dp, bottom = 16.dp),
                ) {
                    Text(source.name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = Ink.onGlass)
                    Text(if (!lib.loaded) "Loading…" else "${visible.size} items", color = Ink.muted)
                }
            }
            val footer: @Composable () -> Unit = { Box(Modifier.fillMaxWidth().height(140.dp).holdToPeek(setPeek)) }
            val tile: @Composable (Int, MediaItem, Modifier) -> Unit = { i, item, mod ->
                var wasSelected by remember { mutableStateOf(false) }
                var draggedOut by remember { mutableStateOf(false) }
                // Stickers stuck to this photo ride along with it when the grid
                // scrolls or a pinch changes the columns.
                val onTile = tileSurface(source.id, item.key)
                val tileStickers = stickers.count(onTile) > 0
                Box(mod.zIndex(if (tileStickers) 1f else 0f).then(rememberStickerTarget(onTile, stickerSurface))) {
                AssetTile(
                    item, cellPx,
                    Modifier.fillMaxSize().tileGestures(
                        // In sticker edit mode photos don't open or select;
                        // Done in the sticker bar brings that back.
                        enabled = !arranging && !StickerEdit.editing,
                        onTap = { if (selecting) toggle(item) else openViewer(i) },
                        onLongPress = {
                            draggedOut = false
                            wasSelected = item.key in selected
                            if (!wasSelected) selected.add(item.key)
                        },
                        onHoldMove = { off ->
                            if (!draggedOut && off.getDistance() > with(d) { 24.dp.toPx() }) {
                                draggedOut = true
                                dragOut(view, selectedItems(), accent.toArgb())
                            }
                        },
                        onRelease = { if (!draggedOut && wasSelected) toggle(item) },
                    ),
                    selected = item.key in selected,
                    selecting = selecting,
                    favorite = settings.isFavorite(item.key),
                    radius = radius,
                    // One per row: show the original photo, not a thumbnail.
                    full = columns == 1,
                )
                if (tileStickers) StickerLayer(onTile, Modifier.matchParentSize(), source.name)
                }
            }
            // Wide screens show more columns than the saved setting, so a pinch
            // asks for one more or fewer on screen and saves whichever setting
            // gives the nearest count in that direction.
            val minCols = gridColumnsFor(1, widthDp)
            val maxCols = gridColumnsFor(8, widthDp)
            val pinch = !StickerEdit.editing
            val gridMod = Modifier.fillMaxSize().alpha(gridAlpha)
                .pinchColumns(columns, minCols, maxCols, { target ->
                    if (!pinch) return@pinchColumns
                    val fewer = target < columns
                    (1..8).map { it to gridColumnsFor(it, widthDp) }
                        .filter { (_, shown) -> if (fewer) shown < columns else shown > columns }
                        .minByOrNull { (_, shown) -> kotlin.math.abs(shown - target) }
                        ?.let { (p, _) -> settings.setColumns(p) }
                }, { pinching = it })
            val pad = PaddingValues(horizontal = side)
            when {
                arranging && customId != null -> {
                    val state = rememberLazyGridState()
                    val reorder = rememberReorderableLazyGridState(state) { from, to ->
                        val ids = settings.customAlbum(customId)?.assetIds ?: return@rememberReorderableLazyGridState
                        val a = ids.indexOf(from.key as? String); val b = ids.indexOf(to.key as? String)
                        if (a >= 0 && b >= 0) settings.setAlbumItems(customId, ids.moved(a, b))
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    LazyVerticalGrid(
                        GridCells.Fixed(columns), gridMod, state, pad,
                        verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "header") { header() }
                        itemsIndexed(visible, key = { _, it -> it.key }) { i, item ->
                            ReorderableItem(reorder, item.key) { dragging ->
                                val s by animateFloatAsState(if (dragging) 1.08f else 1f, label = "lift")
                                Box(Modifier.aspectRatio(1f).scale(s).longPressDraggableHandle()) {
                                    AssetTile(item, cellPx, Modifier.fillMaxSize(), radius = radius)
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "footer") { footer() }
                    }
                }
                !lib.loaded -> LazyVerticalGrid(GridCells.Fixed(columns), gridMod, contentPadding = pad, userScrollEnabled = false,
                    verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    item(span = { GridItemSpan(maxLineSpan) }) { header() }
                    items(columns * 6) { Shimmer(Modifier.aspectRatio(1f).clip(RoundedCornerShape(radius.dp))) }
                }
                masonry -> {
                    val state = rememberLazyStaggeredGridState()
                    LazyVerticalStaggeredGrid(
                        StaggeredGridCells.Fixed(columns),
                        gridMod.softScrollEdges(state, top + 64.dp, 72.dp)
                            .swipeSelect(selecting, { state.keyAt(it) }, { state.scrollPx(it) }, ::swipeSpan, ::swipeEnd),
                        state, pad,
                        verticalItemSpacing = gap, horizontalArrangement = Arrangement.spacedBy(gap),
                        userScrollEnabled = !pinching,
                    ) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "header") { header() }
                        itemsIndexed(visible, key = { _, it -> it.key }) { i, item ->
                            // animateItem: tiles glide to their new places when a pinch changes the columns.
                            tile(i, item, Modifier.animateItem().aspectRatio(item.ratio.coerceIn(0.4f, 2.5f)))
                        }
                        item(span = StaggeredGridItemSpan.FullLine, key = "footer") { footer() }
                    }
                }
                else -> {
                    val state = rememberLazyGridState()
                    LazyVerticalGrid(
                        GridCells.Fixed(columns),
                        gridMod.softScrollEdges(state, top + 64.dp, 72.dp)
                            .swipeSelect(selecting, { state.keyAt(it) }, { state.scrollPx(it) }, ::swipeSpan, ::swipeEnd),
                        state, pad,
                        verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap),
                        userScrollEnabled = !pinching,
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "header") { header() }
                        itemsIndexed(visible, key = { _, it -> it.key }) { i, item -> tile(i, item, Modifier.animateItem().aspectRatio(1f)) }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "footer") { footer() }
                    }
                }
            }
        }
    }
}

@Composable
fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Ink.accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        com.zr.zr_gallery.ui.common.FitLabel(label, Ink.onGlass)
    }
}

