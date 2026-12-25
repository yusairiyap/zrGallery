package com.zr.zr_gallery.ui.home

import com.zr.zr_gallery.ui.common.softScrollEdges
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.ui.zIndex
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.Library
import com.zr.zr_gallery.data.AppSettings
import com.zr.zr_gallery.ui.album.AlbumScreen
import com.zr.zr_gallery.ui.common.AlbumCard
import com.zr.zr_gallery.ui.common.PageTitle
import com.zr.zr_gallery.ui.common.Shimmer
import com.zr.zr_gallery.ui.common.albumSortEntries
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.holdToPeek
import com.zr.zr_gallery.ui.common.isWide
import com.zr.zr_gallery.ui.common.itemSortEntries
import com.zr.zr_gallery.ui.common.navClearance
import com.zr.zr_gallery.ui.common.pinchColumns
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.glass.SheetAction
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import com.zr.zr_gallery.ui.theme.albumColumnsFor
import com.zr.zr_gallery.ui.theme.maxAlbumColumns
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** Albums made here plus folders moved into My albums, then the rest of the folders, each in the chosen order. */
fun albumSections(lib: Library, s: AppSettings): Pair<List<AlbumSource>, List<AlbumSource>> {
    fun visible(a: AlbumSource) = a.id !in s.hiddenAlbums && !s.isListHidden(a.id)
    val custom = s.customAlbums.map(AlbumSource::custom).filter(::visible)
    val folders = lib.folders.map(AlbumSource::folder).filter(::visible)
    fun ordered(list: List<AlbumSource>): List<AlbumSource> {
        val cmp: Comparator<AlbumSource> = when (s.albumSort) {
            "name" -> compareBy { it.name.lowercase() }
            "count" -> compareByDescending { it.items(lib, s).size }
            "newest" -> compareByDescending { it.items(lib, s).firstOrNull()?.dateMs ?: 0L }
            else -> return list
        }
        return list.sortedWith(compareBy<AlbumSource> { if (s.isPinned(it.id)) 0 else 1 }.then(cmp))
    }
    val mine = ordered(s.sortByOrder(custom + folders.filter { s.isInMyAlbums(it.id) }, { it.id }, mine = true))
    val rest = ordered(s.sortByOrder(folders.filterNot { s.isInMyAlbums(it.id) }, { it.id }, mine = false))
    return mine to rest
}

@Composable
fun AlbumsTab() {
    val settings = app.settings
    val lib = rememberLibrary()
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val wide = isWide
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var peek by remember { mutableStateOf(false) }
    var pinching by remember { mutableStateOf(false) }
    val sections = remember(lib, settings.customAlbums, settings.hiddenAlbums, settings.listHiddenAlbums, settings.albumSort,
        settings.folderOrder, settings.myOrder, settings.myFolders, settings.pinnedAlbums, settings.hiddenAssets) { albumSections(lib, settings) }
    val (mine, folders) = sections
    val peekAlpha by animateFloatAsState(if (peek) 0f else 1f, tween(220), label = "peek")
    val setPeek: (Boolean) -> Unit = { v -> if (peek != v) { if (v) haptic.performHapticFeedback(HapticFeedbackType.LongPress); peek = v } }

    fun open(a: AlbumSource) { if (wide) selectedId = a.id else nav.push(Route.Album(a)) }
    fun newAlbum() = scope.launch {
        val name = overlays.askName("New album", action = "Create") ?: return@launch
        val album = settings.createAlbum(name)
        overlays.toast("Album \"${album.name}\" created")
    }
    fun moveSection(a: AlbumSource, toMine: Boolean) {
        if (!a.isFolder) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        settings.setInMyAlbums(a.id, toMine)
        overlays.toast(if (toMine) "${a.name} is in My albums" else "${a.name} is back in Folders")
    }
    fun albumMenu(a: AlbumSource) {
        val cid = a.customId
        overlays.actions(a.name, buildList {
            if (cid != null) add(SheetAction(Icons.Rounded.Edit, "Rename") {
                scope.launch { overlays.askName("Rename album", a.name)?.let { settings.renameAlbum(cid, it) } }
            })
            val pinned = settings.isPinned(a.id)
            add(SheetAction(if (pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin, if (pinned) "Unpin" else "Pin to top") { settings.setPinned(a.id, !pinned) })
            if (cid == null) {
                val inMine = settings.isInMyAlbums(a.id)
                add(SheetAction(
                    if (inMine) Icons.Rounded.FolderOpen else Icons.Rounded.CollectionsBookmark,
                    if (inMine) "Move back to Folders" else "Show in My albums",
                    if (inMine) null else "The folder stays on your device, it just shows up there",
                ) { settings.setInMyAlbums(a.id, !inMine) })
            }
            if (settings.backgroundFor(a.id) != null) add(SheetAction(Icons.Rounded.HideImage, "Remove background") { settings.setBackground(a.id, null) })
            val cardSurface = "card:${a.id}"
            add(SheetAction(Icons.Rounded.EmojiEmotions, "Sticker", com.zr.zr_gallery.ui.sticker.stickerMenuSubtitle(cardSurface)) {
                com.zr.zr_gallery.ui.sticker.StickerEdit.start(cardSurface, "${a.name} card")
            })
            add(SheetAction(Icons.Rounded.VisibilityOff, "Hide from list", "Show it again any time from Settings") {
                settings.setListHidden(a.id, true)
                if (selectedId == a.id) selectedId = null
                overlays.toast("${a.name} hidden. Show it again in Settings.")
            })
            if (cid == null) add(SheetAction(Icons.Rounded.Lock, "Move folder to vault", "Hidden here until unlocked") {
                settings.setAlbumHidden(a.id, true)
                overlays.toast("${a.name} moved to vault")
            })
            if (cid == null) add(SheetAction(Icons.Rounded.Delete, "Delete folder", "Moves its ${a.items(lib, settings).size} items to the phone's trash", danger = true) {
                scope.launch {
                    if (com.zr.zr_gallery.ui.common.deleteFolder(overlays, a.name, a.items(lib, settings)) && selectedId == a.id) selectedId = null
                }
            })
            if (cid != null) add(SheetAction(Icons.Rounded.Delete, "Delete album", danger = true) {
                scope.launch {
                    if (overlays.confirm("Delete \"${a.name}\"?", "Only the album goes. Your photos and videos stay where they are.")) {
                        settings.deleteAlbum(cid)
                        if (selectedId == a.id) selectedId = null
                    }
                }
            })
        })
    }

    var movedInDrag by remember { mutableStateOf(false) }
    // The last group change while dragging, told once the card is let go.
    var crossed by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    fun dropped(a: AlbumSource) {
        if (!movedInDrag) albumMenu(a)
        crossed?.let { (name, toMine) -> overlays.toast(if (toMine) "$name is in My albums" else "$name is back in Folders") }
        crossed = null
    }
    val list: @Composable (Modifier) -> Unit = { mod ->
        BoxWithConstraints(mod) {
            val widthDp = maxWidth.value
            val columns = albumColumnsFor(widthDp, false, settings.albumColumns)
            val state = rememberLazyGridState()
            val mineIds = mine.map { it.id }.toSet()
            val reorder = rememberReorderableLazyGridState(state) { from, to ->
                movedInDrag = true
                val f = from.key as? String ?: return@rememberReorderableLazyGridState
                val t = to.key as? String ?: return@rememberReorderableLazyGridState
                val fromMine = f in mineIds
                val toMine = t in mineIds
                if (fromMine != toMine) {
                    // Crossing into the other group: drop it where the finger is,
                    // with a light tick, so the card glides over instead of jumping.
                    val a = (mine + folders).firstOrNull { it.id == f }
                    if (a != null && a.isFolder) {
                        val target = (if (toMine) mine else folders).map { it.id }
                        val at = target.indexOf(t).coerceAtLeast(0)
                        val placed = target.toMutableList().apply { add(if (toMine) at else (at + 1).coerceAtMost(size), f) }
                        settings.setSectionOrder(placed, mine = toMine)
                        settings.setInMyAlbums(f, toMine)
                        crossed = a.name to toMine
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                } else if (settings.albumSort == "custom") {
                    settings.moveInSection((if (fromMine) mine else folders).map { it.id }, f, t, mine = fromMine)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            val sortAnchor = rememberAnchor()
            LazyVerticalGrid(
                GridCells.Fixed(columns),
                Modifier.fillMaxSize().alpha(peekAlpha)
                    .pinchColumns(columns, 1, maxAlbumColumns(widthDp, false), { if (!com.zr.zr_gallery.ui.sticker.StickerEdit.editing) settings.setAlbumColumns(it) }, { pinching = it && !com.zr.zr_gallery.ui.sticker.StickerEdit.editing })
                    .softScrollEdges(state, com.zr.zr_gallery.ui.common.statusTop() + 56.dp, com.zr.zr_gallery.ui.common.navClearance()),
                state,
                PaddingValues(start = (settings.albumGap + 2).dp, end = (settings.albumGap + 2).dp),
                verticalArrangement = Arrangement.spacedBy(settings.albumGap.dp),
                horizontalArrangement = Arrangement.spacedBy(settings.albumGap.dp),
                userScrollEnabled = !pinching,
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "title") {
                    PageTitle(
                        "zrGallery",
                        if (!lib.loaded) "Loading…" else if (settings.showFolders) "${mine.size} albums · ${folders.size} folders" else "${mine.size} albums",
                        Modifier.holdToPeek(setPeek),
                    ) {
                        GlassIconButton(androidx.compose.material.icons.Icons.Rounded.Search, "Search", { nav.push(Route.Search()) })
                        GlassIconButton(Icons.Rounded.Sort, "Sort", {
                            overlays.menu(sortAnchor.rect, albumSortEntries(settings) + MenuEntry.Divider + itemSortEntries(settings) + MenuEntry.Divider +
                                MenuEntry.Item(Icons.Rounded.FolderOpen, "Show Folders group", checked = settings.showFolders) { settings.setShowFolders(!settings.showFolders) } +
                                MenuEntry.Divider +
                                MenuEntry.Item(Icons.Rounded.EmojiEmotions, "Sticker", com.zr.zr_gallery.ui.sticker.stickerMenuSubtitle("tab:albums")) {
                                    com.zr.zr_gallery.ui.sticker.StickerEdit.start("tab:albums", "Albums page")
                                })
                        }, Modifier.anchor(sortAnchor))
                        val dark = LocalDark.current
                        val themeAnchor = rememberAnchor()
                        GlassIconButton(if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, "Switch light or dark", {
                            scope.launch {
                                com.zr.zr_gallery.ui.theme.ThemeSwitch.run(themeAnchor.rect.center) { settings.setThemeMode(if (dark) 1 else 2) }
                            }
                        }, Modifier.anchor(themeAnchor))
                        if (settings.showVaultButton) GlassIconButton(Icons.Rounded.Lock, "Vault", { scope.launch { com.zr.zr_gallery.ui.vault.openVault(nav, overlays) } })
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-mine") {
                    SectionHeader("My albums", Modifier.holdToPeek(setPeek)) {
                        GlassIconButton(Icons.Rounded.Add, "New album", { newAlbum() }, size = 36.dp)
                    }
                }
                items(mine, key = { it.id }) { a ->
                    ReorderableItem(reorder, a.id, modifier = Modifier.zIndex(if (app.stickers.count("card:${a.id}") > 0) 1f else 0f)) { dragging ->
                        AlbumCard(
                            a,
                            Modifier.aspectRatio(0.82f).then(com.zr.zr_gallery.ui.sticker.rememberStickerTarget("card:${a.id}", "tab:albums")),
                            selected = wide && selectedId == a.id,
                            lifted = dragging,
                            onClick = { open(a) },
                            onLongClick = {},
                            // Hold and let go for the album's actions; hold and move to reorder.
                            handle = Modifier.longPressDraggableHandle(
                                onDragStarted = { movedInDrag = false; crossed = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                onDragStopped = { dropped(a) },
                            ),
                        )
                    }
                }
                if (settings.showFolders) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-folders") {
                    SectionHeader("Folders", Modifier.animateItem().holdToPeek(setPeek)) {
                        GlassIconButton(Icons.Rounded.VisibilityOff, "Hide the Folders group", {
                            settings.setShowFolders(false)
                            overlays.toast("Folders hidden. Show them again from the sort menu or Settings.")
                        }, size = 36.dp)
                    }
                }
                if (!lib.loaded) {
                    items(columns * 2) { Shimmer(Modifier.aspectRatio(0.82f).clip(RoundedCornerShape(24.dp))) }
                }
                items(folders, key = { it.id }) { a ->
                    ReorderableItem(reorder, a.id, modifier = Modifier.zIndex(if (app.stickers.count("card:${a.id}") > 0) 1f else 0f)) { dragging ->
                        AlbumCard(
                            a,
                            Modifier.aspectRatio(0.82f).then(com.zr.zr_gallery.ui.sticker.rememberStickerTarget("card:${a.id}", "tab:albums")),
                            selected = wide && selectedId == a.id,
                            lifted = dragging,
                            onClick = { open(a) },
                            onLongClick = {},
                            // Hold and let go for the album's actions; hold and move to reorder.
                            handle = Modifier.longPressDraggableHandle(
                                onDragStarted = { movedInDrag = false; crossed = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                onDragStopped = { dropped(a) },
                            ),
                        )
                    }
                }
                }
                item(span = { GridItemSpan(maxLineSpan) }, key = "end") {
                    Box(Modifier.fillMaxWidth().height(navClearance() + 40.dp).holdToPeek(setPeek))
                }
            }
            // Stickers stuck on the Albums page itself.
            com.zr.zr_gallery.ui.sticker.StickerLayer("tab:albums", Modifier.fillMaxSize(), "Albums page")
        }
    }

    if (!wide) { list(Modifier.fillMaxSize()); return }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val min = 300f
        val max = (maxWidth.value * 0.6f).coerceAtLeast(min)
        var drag by remember { mutableStateOf<Float?>(null) }
        val width = (drag ?: settings.albumPaneWidth.toFloat()).coerceIn(min, max)
        val selected = (mine + folders).firstOrNull { it.id == selectedId }
        Row(Modifier.fillMaxSize()) {
            list(Modifier.width(width.dp).fillMaxHeight())
            Box(
                Modifier.width(20.dp).fillMaxHeight().pointerInput(min, max) {
                    detectHorizontalDragGestures(
                        onDragEnd = { drag?.let { settings.setAlbumPaneWidth(it.toDouble()) }; drag = null },
                        onDragCancel = { drag = null },
                    ) { c, dx ->
                        c.consume()
                        drag = ((drag ?: settings.albumPaneWidth.toFloat()) + with(d) { dx.toDp().value }).coerceIn(min, max)
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(4.dp).height(48.dp).clip(RoundedCornerShape(2.dp)).background(Ink.muted.copy(alpha = 0.5f)))
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(top = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(30.dp))) {
                AnimatedContent(
                    selected,
                    transitionSpec = { (fadeIn(tween(320)) + scaleIn(initialScale = 0.97f)) togetherWith fadeOut(tween(200)) },
                    contentKey = { it?.id },
                    label = "pane",
                ) { a ->
                    if (a == null) {
                        Glass(Modifier.fillMaxSize(), RoundedCornerShape(30.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.TouchApp, null, tint = Ink.muted, modifier = Modifier.size(48.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("Pick an album", color = Ink.muted)
                            }
                        }
                    } else {
                        AlbumScreen(a, embedded = true)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink.onGlass, modifier = Modifier.weight(1f))
        trailing()
    }
}

