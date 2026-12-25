package com.zr.zr_gallery.ui.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.CompositionLocalProvider
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.glass.ScreenHaze
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.data.formatDuration
import com.zr.zr_gallery.ui.common.FullImage
import com.zr.zr_gallery.ui.common.ThumbImage
import com.zr.zr_gallery.ui.common.anchor
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.deleteFiles
import com.zr.zr_gallery.ui.common.moveOrCopyFiles
import com.zr.zr_gallery.ui.common.pickCustomAlbum
import com.zr.zr_gallery.ui.common.rememberAnchor
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.MenuEntry
import com.zr.zr_gallery.ui.nav.LocalEntry
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val stripHeight = 64.dp

/**
 * Full-screen swipeable viewer. Title, date, time and size on top, a
 * floating strip of every item below, swipe down or up to close.
 */
@Composable
fun ViewerScreen(route: Route.Viewer) {
    val settings = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val items = remember { mutableStateListOf<MediaItem>().apply { addAll(route.items) } }
    if (items.isEmpty()) return
    val pager = rememberPagerState(route.start.coerceIn(0, items.lastIndex)) { items.size }
    val index = pager.currentPage.coerceIn(0, items.lastIndex)
    val current = items[index]
    var chrome by remember { mutableStateOf(true) }
    var videoPlaying by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    val dismiss = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val entry = LocalEntry.current
    val dark = LocalDark.current
    val source: AlbumSource? = route.source
    val hazeState = remember { HazeState() }
    androidx.compose.runtime.DisposableEffect(entry, hazeState) {
        val key = entry?.key
        if (key != null) ScreenHaze.states[key] = hazeState
        onDispose { if (key != null && ScreenHaze.states[key] === hazeState) ScreenHaze.states.remove(key) }
    }

    // Hide the system bars with the viewer's own bars.
    val window = ctx.findActivity()?.window
    LaunchedEffect(chrome) {
        window?.let {
            val c = WindowCompat.getInsetsController(it, it.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (chrome) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { locked = false } }
    // A new page starts with the blur back; its video reports when it plays.
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { videoPlaying = false } }

    fun drop() {
        items.removeAt(index)
        if (items.isEmpty()) nav.pop()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val heightPx = with(d) { maxHeight.toPx() }
        val leaving = entry?.leaving == true
        val away = (abs(dismiss.value) / (heightPx * 0.5f)).coerceIn(0f, 1f)
        val chromeShown = chrome && !dragging && !leaving
        val base = if (dark) Color.Black else Color(0xFFF2F1F7)
        // The photo is the blur source for the bars and for menus opened here.
        // Glass drawn inside the source (the video controls) must not blur
        // the source itself, or it draws itself over and over.
        // Settings > Videos can drop the blur around a playing video to save
        // battery; it eases back in on pause.
        val blurLevel = androidx.compose.animation.core.animateFloatAsState(
            if (settings.glassBlur && settings.videoNoBlur && videoPlaying) 0f else 1f,
            tween(450), label = "video blur",
        )
        // The photo stays the blur source (menus opened here still blur it);
        // only the bars stop blurring, which is where the cost is.
        Box(Modifier.fillMaxSize().haze(hazeState)) { CompositionLocalProvider(LocalHaze provides null) {
        Box(Modifier.fillMaxSize().background(base.copy(alpha = (1f - away * 1.2f).coerceIn(0f, 1f))))

        val onDismissDrag: (Float) -> Unit = { dy ->
            dragging = dy != 0f
            scope.launch { dismiss.snapTo(dy) }
        }
        val onDismissEnd: (Float) -> Unit = { v ->
            dragging = false
            val far = abs(dismiss.value) > min(with(d) { 140.dp.toPx() }, heightPx * 0.16f)
            val fast = abs(v) > 900f && (v > 0) == (dismiss.value > 0)
            if (far || fast) nav.pop() else scope.launch { dismiss.animateTo(0f, tween(240)) }
        }

        HorizontalPager(
            pager,
            Modifier.fillMaxSize().graphicsLayer {
                translationY = dismiss.value
                val s = 1f - away * 0.14f
                scaleX = s; scaleY = s
                clip = away > 0f
                shape = RoundedCornerShape((28 * away).dp)
            },
            beyondViewportPageCount = 1,
            userScrollEnabled = !locked && !dragging,
            key = { items[it].key },
        ) { i ->
            val item = items[i]
            if (item.isVideo) {
                VideoPage(
                    item, active = i == pager.settledPage, chromeVisible = chromeShown,
                    controlsLift = if (items.size > 1) stripHeight else 0.dp,
                    onToggleChrome = { chrome = !chrome },
                    onLockChanged = { if (i == pager.currentPage) locked = it },
                    onDismissDrag = onDismissDrag, onDismissEnd = onDismissEnd,
                    onPlayingChanged = { if (i == pager.settledPage) videoPlaying = it },
                )
            } else {
                ZoomImage(item, onTap = { chrome = !chrome }, onZoom = { if (i == pager.currentPage) locked = it },
                    onDismissDrag = onDismissDrag, onDismissEnd = onDismissEnd)
            }
        }

        } }
        CompositionLocalProvider(LocalHaze provides hazeState, com.zr.zr_gallery.ui.glass.LocalBlurLevel provides blurLevel) {
        // Top bar.
        AnimatedVisibility(chromeShown, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            TopBar(
                current, "${index + 1} / ${items.size}", settings.isFavorite(current.key),
                onBack = { nav.pop() },
                onFavorite = { settings.toggleFavorite(current.key) },
                onEdit = { nav.push(Route.Editor(current)) },
                menu = {
                    buildList {
                        add(MenuEntry.Item(Icons.Rounded.Edit, if (current.isVideo) "Edit video" else "Edit photo") { nav.push(Route.Editor(current)) })
                        add(MenuEntry.Item(Icons.Rounded.Info, "Details") {
                            scope.launch { overlays.sheet<Unit> { DetailsSheet(current) } }
                        })
                        if (canUseAs(current, source)) add(MenuEntry.Item(Icons.Rounded.Wallpaper, "Use as") {
                            scope.launch { useAs(ctx, overlays, settings, current, source) }
                        })
                        if (!route.inVault) add(MenuEntry.Item(Icons.Rounded.PhotoAlbum, "Add to album") {
                            scope.launch {
                                val target = pickCustomAlbum(overlays, "Add to album") ?: return@launch
                                val added = settings.addToAlbum(target, listOf(current.key))
                                val name = settings.customAlbum(target)?.name ?: "album"
                                overlays.toast(if (added == 0) "Already in $name" else "Added to $name")
                            }
                        })
                        add(MenuEntry.Item(Icons.Rounded.DashboardCustomize, "Create…", if (current.isVideo) "Collage, animated sticker or GIF" else "Collage or sticker") {
                            com.zr.zr_gallery.ui.sticker.createFrom(listOf(current), scope, overlays, nav)
                        })
                        // Items in the vault are never looked at, so there is nothing to compare or show.
                        val known = if (route.inVault) null else app.insights.index.value.insights[current.key]
                        if (!current.isVideo) add(MenuEntry.Item(Icons.Rounded.TextFields, "Copy text", "Reads the words in this photo") {
                            scope.launch { overlays.sheet<Unit> { done -> TextSheet(current) { done(Unit) } } }
                        })
                        if (known != null && known.labels.isNotEmpty()) add(MenuEntry.Item(Icons.Rounded.ImageSearch, "More like this") {
                            val item = current
                            scope.launch {
                                val alike = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                    com.zr.zr_gallery.data.Finder.like(item, app.repo.library.value, app.insights.index.value, settings)
                                }
                                if (alike.isEmpty()) overlays.toast("Nothing similar found") else nav.push(Route.Results("More like this", alike))
                            }
                        })
                        if (known != null && known.hasPlace) add(MenuEntry.Item(Icons.Rounded.Place, "Show on map") { nav.push(Route.PhotoMap(current)) })
                        if (source?.isGuess == true && !route.inVault) add(MenuEntry.Item(Icons.Rounded.RemoveCircleOutline, "Not in this album", source.name) {
                            settings.setNotIn(source.id, listOf(current.key), true)
                            drop()
                        })
                        add(MenuEntry.Divider)
                        val folderId = if (source?.isFolder == true) source.id else null
                        add(MenuEntry.Item(Icons.Outlined.DriveFileMove, "Move to folder") {
                            scope.launch {
                                val n = moveOrCopyFiles(overlays, listOf(current), true, folderId)
                                if (n > 0 && folderId != null) drop()
                            }
                        })
                        add(MenuEntry.Item(Icons.Rounded.FileCopy, "Copy to folder") { scope.launch { moveOrCopyFiles(overlays, listOf(current), false, folderId) } })
                        add(MenuEntry.Item(if (route.inVault) Icons.Rounded.LockOpen else Icons.Rounded.Lock, if (route.inVault) "Take out of vault" else "Move to vault") {
                            settings.setAssetsHidden(listOf(current.key), !route.inVault)
                            overlays.toast(if (route.inVault) "Moved out of the vault" else "Moved to the vault")
                            drop()
                        })
                        add(MenuEntry.Divider)
                        add(MenuEntry.Item(Icons.Rounded.Delete, "Delete", danger = true) {
                            scope.launch { if (deleteFiles(overlays, listOf(current)).isNotEmpty()) drop() }
                        })
                    }
                },
            )
        }
        if (items.size > 1) {
            AnimatedVisibility(
                chromeShown, Modifier.align(Alignment.BottomCenter),
                enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it },
            ) {
                TimelineStrip(items, index) { i ->
                    scope.launch { if (abs(i - index) > 3) pager.scrollToPage(i) else pager.animateScrollToPage(i) }
                }
            }
        }
        }
    }
}

@Composable
private fun ZoomImage(item: MediaItem, onTap: () -> Unit, onZoom: (Boolean) -> Unit, onDismissDrag: (Float) -> Unit, onDismissEnd: (Float) -> Unit) {
    val zoom = remember { ZoomState(8f) }
    val scope = rememberCoroutineScope()
    val handler = remember {
        object : DragHandler {
            override fun classify(start: Offset, horizontal: Boolean, size: Size) = if (horizontal) 0 else 1
            override fun drag(kind: Int, total: Offset, delta: Offset) = onDismissDrag(total.y)
            override fun end(kind: Int, velocityY: Float) = onDismissEnd(velocityY)
        }
    }
    Box(
        Modifier.fillMaxSize()
            .zoomGestures(zoom, scope, handler, onZoom)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { at -> scope.launch { zoom.toggle(at); onZoom(zoom.zoomed) } })
            },
    ) {
        Box(Modifier.fillMaxSize().zoomLayer(zoom)) {
            ThumbImage(item, 512, Modifier.fillMaxSize(), ContentScale.Fit)
            FullImage(item, Modifier.fillMaxSize())
        }
    }
}

private val dateFormat = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
private fun TopBar(item: MediaItem, position: String, favorite: Boolean, onBack: () -> Unit, onFavorite: () -> Unit, onEdit: () -> Unit, menu: () -> List<MenuEntry>) {
    val overlays = LocalOverlays.current
    val anchor = rememberAnchor()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = statusTop() + 10.dp)) {
        val small = maxWidth < 360.dp
        val button = if (small) 38.dp else 44.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack, size = button)
            Spacer(Modifier.width(if (small) 6.dp else 10.dp))
            Glass(Modifier.weight(1f).height(44.dp), RoundedCornerShape(22.dp)) {
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                    val date = Date(item.dateMs)
                    val chips = buildList<Pair<Float, Pair<ImageVector, String>>> {
                        add(110f to (Icons.Rounded.CalendarToday to dateFormat.format(date)))
                        add(66f to (Icons.Rounded.Schedule to timeFormat.format(date)))
                        if (item.isVideo) add(70f to (Icons.Outlined.Timer to formatDuration(item.durationMs)))
                        if (item.width > 0) add(118f to (Icons.Rounded.AspectRatio to "${item.shownWidth} × ${item.shownHeight}"))
                    }
                    val showPos = maxWidth >= 200.dp
                    var budget = maxWidth.value - 140f - (if (showPos) 64f else 0f)
                    val shown = chips.takeWhile { (w, _) -> (w <= budget).also { if (it) budget -= w } }
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (item.isVideo) Icons.Outlined.PlayCircleOutline else Icons.Outlined.Image, null, tint = Ink.accent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(item.name.ifEmpty { if (item.isVideo) "Video" else "Photo" }, color = Ink.onGlass, fontWeight = FontWeight.Bold,
                            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        shown.forEach { (_, chip) ->
                            Spacer(Modifier.width(12.dp))
                            Icon(chip.first, null, tint = Ink.muted, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(chip.second, color = Ink.muted, fontSize = 12.5.sp, maxLines = 1)
                        }
                        if (showPos) {
                            Spacer(Modifier.width(12.dp))
                            Text(position, color = Ink.onGlass, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.background(Ink.accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.width(if (small) 6.dp else 10.dp))
            GlassIconButton(Icons.Rounded.Edit, if (item.isVideo) "Edit video" else "Edit photo", onEdit, size = button)
            Spacer(Modifier.width(if (small) 4.dp else 8.dp))
            GlassIconButton(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorite", onFavorite, size = button, active = favorite)
            Spacer(Modifier.width(if (small) 4.dp else 8.dp))
            GlassIconButton(Icons.Rounded.MoreVert, "More", { overlays.menu(anchor.rect, menu()) }, Modifier.anchor(anchor), size = button)
        }
    }
}

@Composable
private fun TimelineStrip(items: List<MediaItem>, index: Int, onTap: (Int) -> Unit) {
    val state = rememberLazyListState()
    val d = LocalDensity.current
    val accent = MaterialTheme.colorScheme.primary
    Glass(Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 10.dp).fillMaxWidth(), RoundedCornerShape(20.dp)) {
        BoxWithConstraints(Modifier.padding(6.dp).height(stripHeight - 16.dp).fillMaxWidth()) {
            val side = max(0f, maxWidth.value / 2f - 29f).dp
            LaunchedEffect(index) {
                val target = index
                if (abs(state.firstVisibleItemIndex - target) > 30) state.scrollToItem(target) else state.animateScrollToItem(target)
            }
            LazyRow(state = state, contentPadding = PaddingValues(start = side, end = side)) {
                itemsIndexed(items, key = { _, it -> it.key }) { i, item ->
                    val selected = i == index
                    val w by animateDpAsState(if (selected) 58.dp else 40.dp, tween(220), label = "w")
                    Box(
                        Modifier.padding(end = 4.dp).width(w).fillMaxHeight().clip(RoundedCornerShape(11.5.dp))
                            .then(if (selected) Modifier.border(2.dp, accent, RoundedCornerShape(11.5.dp)) else Modifier)
                            .clickable { onTap(i) },
                    ) {
                        ThumbImage(item, 192, Modifier.fillMaxSize().padding(if (selected) 3.5.dp else 0.dp).clip(RoundedCornerShape(if (selected) 8.dp else 10.dp)))
                        if (item.isVideo) Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(14.dp))
                    }
                }
            }
        }
    }
}

