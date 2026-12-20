@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.animation.ExperimentalAnimationApi::class)

package com.zr.zr_gallery.ui.collage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenRotationAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zr.zr_gallery.data.AlbumSource
import com.zr.zr_gallery.model.Axis
import com.zr.zr_gallery.model.CollageLayouts
import com.zr.zr_gallery.model.CollageNode
import com.zr.zr_gallery.model.CollagePreset
import com.zr.zr_gallery.model.CollageStyle
import com.zr.zr_gallery.model.add
import com.zr.zr_gallery.model.removeAt
import com.zr.zr_gallery.ui.common.AppBackdrop
import com.zr.zr_gallery.ui.common.ExpandableBar
import com.zr.zr_gallery.ui.glass.HazeSource
import com.zr.zr_gallery.ui.glass.LocalHaze
import com.zr.zr_gallery.ui.glass.rememberScreenHaze
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.glass.SheetPanel
import com.zr.zr_gallery.ui.glass.SheetRow
import com.zr.zr_gallery.ui.glass.SheetTitle
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import com.zr.zr_gallery.model.replace
import com.zr.zr_gallery.model.swapSides
import com.zr.zr_gallery.model.turnSplit
import com.zr.zr_gallery.model.withRatio
import com.zr.zr_gallery.model.at
import com.zr.zr_gallery.ui.viewer.findActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val shapes = listOf("Fill" to 0f, "1:1" to 1f, "4:5" to 0.8f, "9:16" to 9f / 16f, "16:9" to 16f / 9f)
private val backgrounds = listOf("Glass" to 0, "Black" to 1, "White" to 2, "Accent" to 3)

/**
 * The live collage: photos and videos side by side, playing together.
 * Drag the white lines to resize, long-press a tile and drop it on another
 * to swap, pinch inside a tile to zoom, tap a video for its sound and seek
 * bar. The bars fade after a few quiet seconds; a tap brings them back.
 */
@Composable
fun CollageScreen(route: Route.Collage) {
    val settings = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val preset = remember { route.presetId?.let { id -> settings.collages.firstOrNull { it.id == id } } }
    var root by remember {
        mutableStateOf(preset?.root ?: route.ids.takeIf { it.isNotEmpty() }?.let { CollageNode.balanced(it, Axis.Vertical) })
    }
    var style by remember { mutableStateOf(preset?.style ?: CollageStyle()) }
    var editing by remember { mutableStateOf(preset == null) }
    var exporting by remember { mutableStateOf(false) }
    var unmuted by remember { mutableStateOf<String?>(null) }
    var controls by remember { mutableStateOf<String?>(null) }
    var presetId by remember { mutableStateOf(preset?.id) }
    var name by remember { mutableStateOf(preset?.name ?: "New collage") }
    val folderId = remember { preset?.folderId }
    // How each tile shows its photo (moved and zoomed), saved with the collage.
    val zooms = remember {
        mutableStateMapOf<String, CropState>().apply { preset?.crops?.forEach { (slot, c) -> put(slot, CropState(c)) } }
    }
    fun savedCrops(): Map<String, com.zr.zr_gallery.model.TileCrop> =
        zooms.mapValues { it.value.crop }.filterValues { !it.isDefault }
    var bars by remember { mutableStateOf(true) }
    // The line whose swap menu is open, with where it is on screen.
    var lineMenu by remember { mutableStateOf<Pair<com.zr.zr_gallery.model.NodePath, androidx.compose.ui.geometry.Offset>?>(null) }
    // The last menu shown, kept while it animates closed.
    val lastMenu = remember { arrayOfNulls<Pair<com.zr.zr_gallery.model.NodePath, androidx.compose.ui.geometry.Offset>>(1) }
    var poke by remember { mutableIntStateOf(0) }
    val accent = MaterialTheme.colorScheme.primaryContainer
    val dark = LocalDark.current
    val d = LocalDensity.current

    // Bars hide after three quiet seconds; system bars follow them.
    LaunchedEffect(poke, bars, root == null, exporting) {
        if (bars && root != null && !exporting) {
            delay(3000)
            if (!overlays.isOpen) bars = false else poke++
        }
    }
    val window = ctx.findActivity()?.window
    LaunchedEffect(bars) {
        window?.let {
            val c = WindowCompat.getInsetsController(it, it.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (bars) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose { window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }
    fun showBars() { bars = true; poke++ }

    var canvasDp by remember { mutableStateOf(0f to 0f) }
    fun rootAxis(): Axis {
        val aspect = if (style.aspect == 0f) canvasDp.first / canvasDp.second.coerceAtLeast(1f) else style.aspect
        return if (aspect >= 1f) Axis.Horizontal else Axis.Vertical
    }

    fun add() {
        nav.push(Route.Picker("Add to collage", listOf(AlbumSource.recent(), AlbumSource.photos(), AlbumSource.videos(), AlbumSource.favorites()), multiple = true) { picked ->
            var r = root
            for (a in picked) r = r.add(a.key, rootAxis())
            root = r
        })
    }

    fun replacePhoto(path: com.zr.zr_gallery.model.NodePath) {
        nav.push(Route.Picker("Replace photo", listOf(AlbumSource.recent(), AlbumSource.photos(), AlbumSource.videos(), AlbumSource.favorites())) { picked ->
            val new = picked.firstOrNull() ?: return@Picker
            val cur = root ?: return@Picker
            unmuted = null; controls = null
            root = cur.replace(path, CollageNode.Leaf(new.key))
        })
    }

    fun canvasColor(): Color? = when (style.background) {
        1 -> Color.Black
        2 -> Color.White
        3 -> accent
        else -> null
    }

    fun store(newName: String, asNew: Boolean) {
        val r = root ?: return
        val saved = if (asNew || presetId == null) CollagePreset.create(newName, r, style).copy(folderId = folderId, crops = savedCrops())
        else CollagePreset(presetId!!, newName, r, style, System.currentTimeMillis(), folderId, savedCrops())
        settings.saveCollage(saved)
        presetId = saved.id; name = saved.name
        overlays.toast("Saved \"${saved.name}\"")
    }

    val bgArgb = (canvasColor() ?: if (dark) Color(0xFF0E0C16) else Color(0xFFF2F1F7)).toArgb()
    fun export() {
        val r = root ?: return
        if (exporting) return
        exporting = true
        scope.launch {
            try {
                val bytes = renderCollage(ctx, r, style, canvasDp.first, canvasDp.second, bgArgb, zooms.toMap(), d.density)
                val uri = app.ownFolders.save(bytes, "zrGallery_collage_${System.currentTimeMillis()}.png", collage = true, png = true)
                overlays.toast(if (uri != null) "Saved to the Collages album" else "Could not save the image")
            } catch (_: Exception) {
                overlays.toast("Could not save the image")
            } finally {
                exporting = false
            }
        }
    }

    fun save() {
        if (root == null) return
        scope.launch {
            if (presetId == null) {
                overlays.askName("Save collage", name)?.let { store(it, asNew = true) }
                return@launch
            }
            val choice = overlays.sheet<String> { done ->
                SheetPanel {
                    SheetTitle("Save \"$name\"")
                    SheetRow(Icons.Rounded.Save, "Save changes", "Update this collage") { done("update") }
                    SheetRow(Icons.Rounded.LibraryAdd, "Save as a new collage", "Keep the original as it was") { done("copy") }
                    SheetRow(Icons.Rounded.Image, "Save as image", "PNG in your Collages album") { done("image") }
                }
            }
            when (choice) {
                "update" -> store(name, asNew = false)
                "copy" -> overlays.askName("Save collage", "$name copy")?.let { store(it, asNew = true) }
                "image" -> export()
            }
        }
    }

    fun layouts() {
        val r = root ?: return
        val options = CollageLayouts.forItems(r.ids)
        val aspect = if (style.aspect == 0f) 0.62f else style.aspect.coerceIn(0.5f, 1.8f)
        scope.launch {
            val pick = overlays.sheet<CollageNode> { done ->
                SheetPanel {
                    SheetTitle("Layouts for ${r.ids.size} items", "You can still drag the lines after picking one")
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (o in options) {
                            Box(
                                Modifier.height(112.dp).aspectRatio(aspect).clip(RoundedCornerShape(12.dp))
                                    .background(Ink.onGlass.copy(alpha = 0.08f))
                                    .border(1.dp, Ink.muted.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .clickable { done(o) }.padding(4.dp),
                            ) { LayoutThumb(o, Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
            if (pick != null) { unmuted = null; controls = null; zooms.clear(); root = pick }
        }
    }

    fun openStyle() {
        scope.launch {
            overlays.sheet<Unit> { _ ->
                SheetPanel {
                    SheetTitle("Collage style")
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Text("Shape", color = Ink.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((label, v) in shapes) FilterChip(style.aspect == v, { style = style.copy(aspect = v) }, { Text(label) })
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Background", color = Ink.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((label, v) in backgrounds) FilterChip(style.background == v, { style = style.copy(background = v) }, { Text(label) })
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Spacing ${style.gap.toInt()}", color = Ink.muted)
                        Slider(style.gap, { style = style.copy(gap = it) }, valueRange = 0f..24f)
                        Text("Corners ${style.radius.toInt()}", color = Ink.muted)
                        Slider(style.radius, { style = style.copy(radius = it) }, valueRange = 0f..40f)
                    }
                }
            }
        }
    }

    val collageHaze = rememberScreenHaze()
    val r = root
    val canvasColor = canvasColor()
    val showBars = bars || r == null
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // Any touch while the bars are up keeps them up a little longer.
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    if (bars) poke++
                }
            }
        },
    ) {
        // The collage is the blur source for its own bars and menus. Glass on
        // the tiles (video controls) sits over photos, so it stays tinted.
        HazeSource(collageHaze, Modifier.fillMaxSize()) {
        AppBackdrop(Modifier.fillMaxSize())
        if (canvasColor != null) Box(Modifier.fillMaxSize().background(canvasColor))
        val pad by animateDpAsState(if (r == null) 8.dp else 0.dp, label = "pad")
        if (r == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Glass(Modifier.padding(24.dp).widthIn(max = 380.dp), RoundedCornerShape(28.dp)) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.DashboardCustomize, null, tint = Ink.accent, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Add photos and videos to start", color = Ink.onGlass)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { add() }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Add items") }
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val boxModifier = if (style.aspect > 0f) {
                    val fitsWidth = maxWidth / maxHeight < style.aspect
                    if (fitsWidth) Modifier.fillMaxWidth().aspectRatio(style.aspect) else Modifier.fillMaxSize().aspectRatio(style.aspect, matchHeightConstraintsFirst = true)
                } else Modifier.fillMaxSize()
                BoxWithConstraints(boxModifier.padding(style.gap.dp)) {
                    val measured = (maxWidth.value + style.gap * 2) to (maxHeight.value + style.gap * 2)
                    SideEffect { canvasDp = measured }
                    CollageCanvas(
                        r, style, Modifier.fillMaxSize(),
                        interactive = true, editing = editing, crops = zooms,
                        unmuted = unmuted, controlsFor = controls,
                        onChange = { root = it },
                        onRemove = { path ->
                            zooms.clear(); unmuted = null; controls = null
                            root = r.removeAt(path)
                        },
                        onTap = { leaf, isVideo ->
                            when {
                                leaf != null && isVideo -> {
                                    // A tap on a video brings the bars back too.
                                    if (!bars) showBars()
                                    if (controls == leaf.slot) controls = null else { controls = leaf.slot; unmuted = leaf.slot }
                                }
                                controls != null -> controls = null
                                bars -> bars = false
                                else -> showBars()
                            }
                        },
                        onMuteTap = { slot -> unmuted = if (unmuted == slot) null else slot },
                        onLineTap = { path, at -> lineMenu = path to at },
                    )
                }
            }
            // Soft shade under the top bar so it reads on any photo.
            AnimatedVisibility(showBars, enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))))
            }
        }

        }
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides collageHaze) {
        AnimatedVisibility(showBars, Modifier.align(Alignment.TopCenter), enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 12.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                Spacer(Modifier.width(10.dp))
                Text(
                    name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    style = androidx.compose.material3.LocalTextStyle.current.copy(
                        color = if (r != null || canvasColor == Color.Black) Color.White else Ink.onGlass,
                        fontWeight = FontWeight.ExtraBold, fontSize = 18.sp,
                        shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 8f),
                    ),
                )
                if (r != null) {
                    GlassIconButton(Icons.Rounded.BookmarkAdd, "Save collage", { save() })
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(if (exporting) Icons.Rounded.HourglassTop else Icons.Rounded.IosShare, "Export as image", { export() })
                }
            }
        }

        AnimatedVisibility(showBars && r != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Glass(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 10.dp, end = 10.dp, bottom = 16.dp),
                RoundedCornerShape(32.dp), strong = true,
            ) {
                ExpandableBar(listOf<@Composable () -> Unit>(
                    { Tool(Icons.Rounded.AddPhotoAlternate, "Add") { add() } },
                    { Tool(Icons.Rounded.AutoAwesomeMosaic, "Layout") { layouts() } },
                    { Tool(Icons.Rounded.Shuffle, "Shuffle") {
                        root?.let { cur -> unmuted = null; controls = null; zooms.clear(); root = cur.fillWith(cur.ids.shuffled()) }
                    } },
                    { Tool(Icons.Rounded.ScreenRotationAlt, "Rotate") { root = root?.rotated() } },
                    { Tool(Icons.Rounded.Palette, "Style") { openStyle() } },
                    { Tool(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, if (editing) "Done" else "Edit", active = editing) { editing = !editing } },
                ), Modifier.padding(6.dp))
            }
        }
        // The frosted swap menu for a tapped line, over the collage. It pops
        // out of the line and shrinks back when closed.
        if (lineMenu != null) lastMenu[0] = lineMenu
        val menu = lastMenu[0]
        val cur = root
        if (lineMenu != null) androidx.activity.compose.BackHandler { lineMenu = null }
        androidx.compose.animation.AnimatedVisibility(
            visible = lineMenu != null && cur != null,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
        ) {
            if (menu != null && cur != null) DividerMenu(
                menu.first, cur, menu.second,
                onDismiss = { lineMenu = null },
                onSwap = { root = cur.swapSides(menu.first) },
                onEven = { root = cur.withRatio(menu.first, 0.5f) },
                onTurn = { root = cur.turnSplit(menu.first); lineMenu = null },
                onReplace = { side ->
                    lineMenu = null
                    val leafPath = menu.first + side
                    if (cur.at(leafPath) is CollageNode.Leaf) replacePhoto(leafPath)
                },
                panelModifier = Modifier.animateEnterExit(
                    enter = androidx.compose.animation.scaleIn(
                        androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                        initialScale = 0.6f,
                    ),
                    exit = androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(160), targetScale = 0.8f),
                ),
            )
        }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(if (active) Ink.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Ink.accent)
        Spacer(Modifier.height(2.dp))
        com.zr.zr_gallery.ui.common.FitLabel(label, Ink.onGlass)
    }
}
