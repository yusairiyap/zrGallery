package com.zr.zr_gallery.ui.smart

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zr.zr_gallery.data.MediaItem
import com.zr.zr_gallery.model.Geo
import com.zr.zr_gallery.model.MapCluster
import com.zr.zr_gallery.model.MapPoint
import com.zr.zr_gallery.model.PlaceNames
import com.zr.zr_gallery.model.WorldShapes
import com.zr.zr_gallery.model.clusterPoints
import com.zr.zr_gallery.model.heatMap
import com.zr.zr_gallery.model.localTime
import com.zr.zr_gallery.ui.common.AssetTile
import com.zr.zr_gallery.ui.common.GlassScreen
import com.zr.zr_gallery.ui.common.ThumbImage
import com.zr.zr_gallery.ui.common.app
import com.zr.zr_gallery.ui.common.rememberLibrary
import com.zr.zr_gallery.ui.common.rememberSmart
import com.zr.zr_gallery.ui.common.statusTop
import com.zr.zr_gallery.ui.glass.Glass
import com.zr.zr_gallery.ui.glass.GlassIconButton
import com.zr.zr_gallery.ui.glass.LocalOverlays
import com.zr.zr_gallery.ui.nav.LocalNav
import com.zr.zr_gallery.ui.nav.Route
import com.zr.zr_gallery.ui.theme.Ink
import com.zr.zr_gallery.ui.theme.LocalDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What part of the world is on screen: the middle, in map units 0..1, and how many pixels wide the whole world is. */
private data class MapView(val x: Double, val y: Double, val world: Double) {
    fun px(mx: Double, w: Int) = ((mx - x) * world + w / 2.0).toFloat()
    fun py(my: Double, h: Int) = ((my - y) * world + h / 2.0).toFloat()
}

/** One finished drawing of the map for [view], with a margin so panning doesn't show empty edges at once. */
private class MapFrame(val view: MapView, val w: Int, val h: Int, val land: ImageBitmap, val heat: ImageBitmap?, val clusters: List<MapCluster>)

private const val MARGIN = 0.35f

/** The world, read from the app's own files once. */
private object MapData {
    private var shapes: WorldShapes? = null
    @Synchronized fun shapes(): WorldShapes = shapes ?: WorldShapes(app.assets.open("map/world.bin")).also { shapes = it }
}

private class MapInk(val sea: Int, val land: Int, val border: Int, val text: Int, val halo: Int)

private fun drawLand(v: MapView, w: Int, h: Int, ink: MapInk, shapes: WorldShapes, names: PlaceNames, density: Float): Bitmap {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    c.drawColor(ink.sea)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.land }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.border; style = Paint.Style.STROKE; strokeWidth = density }
    val path = Path()
    /** Builds one outline, skipping points too close together to see. False when it is all off the map. */
    fun trace(a: FloatArray, close: Boolean): Boolean {
        path.rewind()
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        var lx = 0f; var ly = 0f
        val n = a.size / 2
        for (i in 0 until n) {
            val x = v.px(a[2 * i].toDouble(), w); val y = v.py(a[2 * i + 1].toDouble(), h)
            x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
            if (i == 0) path.moveTo(x, y) else if (abs(x - lx) + abs(y - ly) < 1.2f && i != n - 1) continue else path.lineTo(x, y)
            lx = x; ly = y
        }
        if (close) path.close()
        return x1 >= 0 && x0 <= w && y1 >= 0 && y0 <= h && (x1 - x0 > 0.6f || y1 - y0 > 0.6f)
    }
    for (r in shapes.land) if (trace(r, true)) c.drawPath(path, fill)
    for (b in shapes.borders) if (trace(b, false)) c.drawPath(path, line)

    // Town names, biggest first, as long as there is room.
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.text; textSize = 11.5f * density; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val halo = Paint(text).apply { color = ink.halo; style = Paint.Style.STROKE; strokeWidth = 3f * density; strokeJoin = Paint.Join.ROUND }
    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.text }
    val taken = ArrayList<android.graphics.RectF>()
    val most = (w * h / (density * density) / 9000).toInt().coerceIn(12, 90)
    // Zoomed out, small towns would only be noise.
    val least = when { v.world < 1500 * density -> 3_000_000; v.world < 6000 * density -> 500_000; v.world < 30_000 * density -> 60_000; else -> 0 }
    for (i in names.names.indices) {
        if (taken.size >= most || names.people[i] < least) break
        val x = v.px(Geo.x(names.lon[i] / 1e4), w); val y = v.py(Geo.y(names.lat[i] / 1e4), h)
        if (x < 0 || y < 0 || x > w || y > h) continue
        val box = android.graphics.RectF(x - 4 * density, y - 9 * density, x + 9 * density + text.measureText(names.names[i]), y + 9 * density)
        if (taken.any { android.graphics.RectF.intersects(it, box) }) continue
        taken += box
        c.drawCircle(x, y, 2.2f * density, dot)
        c.drawText(names.names[i], x + 6 * density, y + 4 * density, halo)
        c.drawText(names.names[i], x + 6 * density, y + 4 * density, text)
    }
    return out
}

/**
 * Where your photos were taken, on a map that is part of the app: no
 * internet, no account. Heat shows the busiest places, thumbnails show
 * what is there.
 */
@Composable
fun MapScreen(route: Route.PhotoMap) {
    val s = app.settings
    val nav = LocalNav.current
    val overlays = LocalOverlays.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib = rememberLibrary()
    val index = rememberSmart()
    val dark = LocalDark.current
    val density = LocalDensity.current.density
    var heat by rememberSaveable { mutableStateOf(true) }
    var photos by rememberSaveable { mutableStateOf(true) }
    var year by rememberSaveable { mutableStateOf(0) }
    val years = remember(index, lib) { index.points.mapNotNull { p -> lib.item(p.id)?.let { localTime(it.dateMs).year } }.toSet().sortedDescending() }
    val points: List<MapPoint> = remember(index, lib, year) {
        if (year == 0) index.points else index.points.filter { p -> lib.item(p.id)?.let { localTime(it.dateMs).year } == year }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var view by remember { mutableStateOf<MapView?>(null) }
    var frame by remember { mutableStateOf<MapFrame?>(null) }
    var chosen by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    val glide = remember { Animatable(1f) }

    fun limit(v: MapView): MapView {
        val least = max(size.height.toDouble(), size.width * 0.9).coerceAtLeast(200.0)
        val world = v.world.coerceIn(least, 4_000_000.0 * density)
        val hx = min(0.5, size.width / 2.0 / world); val hy = min(0.5, size.height / 2.0 / world)
        return MapView(v.x.coerceIn(hx, 1 - hx), v.y.coerceIn(hy, 1 - hy), world)
    }
    /** The view that fits [list], with some room around it. */
    fun fit(list: List<MapPoint>): MapView {
        if (list.isEmpty() || size == IntSize.Zero) return limit(MapView(0.5, 0.42, 0.0))
        val x0 = list.minOf { it.x }; val x1 = list.maxOf { it.x }; val y0 = list.minOf { it.y }; val y1 = list.maxOf { it.y }
        val world = min(size.width * 0.62 / max(x1 - x0, 0.00005), size.height * 0.5 / max(y1 - y0, 0.00005))
        return limit(MapView((x0 + x1) / 2, (y0 + y1) / 2, min(world, 60_000.0 * density)))
    }
    fun flyTo(to: MapView) {
        val from = view ?: run { view = to; return }
        scope.launch {
            glide.snapTo(0f)
            glide.animateTo(1f, tween(650)) {
                val t = value.toDouble()
                val world = from.world * (to.world / from.world).pow(t)
                // Moves in step with the zoom, so the target drifts smoothly to the middle.
                val k = if (abs(to.world - from.world) < 1) t else (1 / from.world - 1 / world) / (1 / from.world - 1 / to.world)
                view = limit(MapView(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k, world))
            }
        }
    }

    // First look: the photo it was opened for, else where most pictures are.
    LaunchedEffect(size, index.points.isEmpty()) {
        if (size == IntSize.Zero || (view != null && index.points.isEmpty())) return@LaunchedEffect
        val focus = route.focus?.let { f -> index.points.firstOrNull { it.id == f.key } }
        view = if (focus != null) limit(MapView(focus.x, focus.y, 60_000.0 * density)) else fit(index.points)
    }

    val ink = remember(dark) {
        if (dark) MapInk(0xFF0D1220.toInt(), 0xFF262C3D.toInt(), 0xFF46506A.toInt(), 0xFFC9D1E6.toInt(), 0xCC141927.toInt())
        else MapInk(0xFFCFE3F3.toInt(), 0xFFF6F3EA.toInt(), 0xFFC4BCA6.toInt(), 0xFF3C4356.toInt(), 0xE6FFFFFF.toInt())
    }
    // Draws in the background; while fingers move, the last drawing is moved and scaled.
    LaunchedEffect(points, ink, heat, size) {
        if (size == IntSize.Zero) return@LaunchedEffect
        snapshotFlow { view }.conflate().collect { v ->
            if (v == null) return@collect
            frame = withContext(Dispatchers.Default) {
                val w = (size.width * (1 + 2 * MARGIN)).roundToInt(); val h = (size.height * (1 + 2 * MARGIN)).roundToInt()
                val land = drawLand(v, w, h, ink, MapData.shapes(), app.insights.placeNames, density)
                val near = points.filter { v.px(it.x, w) in 0f..w.toFloat() && v.py(it.y, h) in 0f..h.toFloat() }
                val warm = if (!heat || near.isEmpty()) null else {
                    val k = 2f * density
                    val hw = (w / k).toInt(); val hh = (h / k).toInt()
                    val at = FloatArray(near.size * 2) { i -> near[i / 2].let { if (i % 2 == 0) v.px(it.x, w) else v.py(it.y, h) } / k }
                    Bitmap.createBitmap(heatMap(at, hw, hh, (34 * density / k).toInt()), hw, hh, Bitmap.Config.ARGB_8888).asImageBitmap()
                }
                // Groups keep their squares while panning, because the squares belong to the map, not the screen.
                val step = 2.0.pow(kotlin.math.floor(kotlin.math.log2(v.world) * 2) / 2)
                MapFrame(v, w, h, land.asImageBitmap(), warm, clusterPoints(near, 92.0 * density / step))
            }
        }
    }

    val top = statusTop()
    GlassScreen(
        background = { Box(Modifier.fillMaxSize().background(Color(ink.sea))) },
        bars = {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = top + 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", { nav.pop() })
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(Icons.Rounded.Whatshot, "Heat map", { heat = !heat }, active = heat)
                        GlassIconButton(Icons.Rounded.Photo, "Photos on the map", { photos = !photos }, active = photos)
                        GlassIconButton(Icons.Rounded.ZoomOutMap, "Show everything", { flyTo(fit(points)) })
                    }
                }
                if (years.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(null, "All years", active = year == 0) { year = 0; chosen = emptyList() }
                        years.forEach { y -> Pill(null, "$y", active = year == y) { year = y; chosen = emptyList() } }
                    }
                }
                if (s.smartPlace) ScanLine(Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
            }
            AnimatedVisibility(
                chosen.isNotEmpty(), Modifier.align(Alignment.BottomCenter),
                enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it },
            ) {
                // Keeps showing the last pick while it slides away.
                var shown by remember { mutableStateOf(chosen) }
                LaunchedEffect(chosen) { if (chosen.isNotEmpty()) shown = chosen }
                PlaceSheet(shown, index.places[shown.firstOrNull()?.key]?.let { "${it.name}, ${it.country}" }, onOpen = { i -> nav.push(Route.Viewer(shown, i)) },
                    onAll = { nav.push(Route.Results(index.places[shown.first().key]?.name ?: "Photos here", shown)) },
                    onMaps = {
                        val i = index.insights[shown.first().key]
                        if (i != null) try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${i.lat},${i.lon}?q=${i.lat},${i.lon}")))
                        } catch (_: Exception) {
                            overlays.toast("No maps app found")
                        }
                    })
            }
            if (!s.smartPlace || (!app.insights.hasPlacePermission())) Glass(Modifier.align(Alignment.Center).padding(28.dp).widthIn(max = 420.dp), RoundedCornerShape(30.dp), strong = true) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Map, null, tint = Ink.accent, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("See your photos on a map", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text("zrGallery reads the place saved inside each photo. The map is part of the app, so no place ever leaves your phone.", color = Ink.muted, textAlign = TextAlign.Center, fontSize = 14.sp)
                    Spacer(Modifier.height(16.dp))
                    Button({ scope.launch { if (!app.insights.turnOnPlaces()) overlays.toast("Allow photo locations in Android's app settings to use the map") } }) { Text("Turn on") }
                }
            } else if (index.points.isEmpty() && !rememberProgress().running) Glass(Modifier.align(Alignment.Center).padding(28.dp).widthIn(max = 420.dp), RoundedCornerShape(30.dp), strong = true) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No places found yet", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Photos only have a place when the camera app may use your location. Pictures from chat apps never have one.", color = Ink.muted, textAlign = TextAlign.Center, fontSize = 14.sp)
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxSize().clipToBounds().onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centre, pan, zoom, _ ->
                        val v = view ?: return@detectTransformGestures
                        scope.launch { glide.stop() }
                        // The spot under the fingers stays under the fingers.
                        val mx = v.x + (centre.x - pan.x - size.width / 2.0) / v.world
                        val my = v.y + (centre.y - pan.y - size.height / 2.0) / v.world
                        val world = limit(v.copy(world = v.world * zoom)).world
                        view = limit(MapView(mx - (centre.x - size.width / 2.0) / world, my - (centre.y - size.height / 2.0) / world, world))
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { chosen = emptyList() }, onDoubleTap = { at ->
                        val v = view ?: return@detectTapGestures
                        val mx = v.x + (at.x - size.width / 2.0) / v.world; val my = v.y + (at.y - size.height / 2.0) / v.world
                        flyTo(limit(MapView(mx, my, v.world * 2.6)))
                    })
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val f = frame ?: return@Canvas
                val v = view ?: return@Canvas
                val k = v.world / f.view.world
                val left = (f.view.x - v.x) * v.world + size.width / 2.0 - f.w * k / 2
                val upper = (f.view.y - v.y) * v.world + size.height / 2.0 - f.h * k / 2
                val at = IntOffset(left.roundToInt(), upper.roundToInt())
                val to = IntSize((f.w * k).roundToInt(), (f.h * k).roundToInt())
                drawImage(f.land, dstOffset = at, dstSize = to)
                f.heat?.let { drawImage(it, dstOffset = at, dstSize = to, filterQuality = FilterQuality.Medium) }
            }
            val f = frame
            if (photos && f != null) for (c in f.clusters.take(80)) key(c.ids.first()) {
                val item = lib.item(c.ids.first())
                if (item != null) Cluster(item, c.ids.size, chosen.firstOrNull()?.key == item.key, Modifier.offset {
                    val v = view ?: return@offset IntOffset.Zero
                    val half = 27.dp.toPx()
                    IntOffset((v.px(c.x, size.width) - half).roundToInt(), (v.py(c.y, size.height) - half).roundToInt())
                }) {
                    chosen = c.ids.mapNotNull { lib.item(it) }
                    val v = view
                    // A group that can still split opens up on the way.
                    if (v != null && c.ids.size > 1) {
                        val inside = c.ids.toSet()
                        val to = fit(points.filter { it.id in inside })
                        if (to.world > v.world * 1.15) flyTo(to) else flyTo(limit(MapView(c.x, c.y, v.world)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Cluster(item: MediaItem, count: Int, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.size(54.dp)) {
        ThumbImage(item, 192, Modifier.fillMaxSize().clip(shape).border(2.5.dp, if (chosen) Ink.accent else Color.White, shape).clickable(onClick = onClick))
        if (count > 1) Text(
            if (count > 999) "999+" else "$count", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).background(Ink.accent, RoundedCornerShape(9.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** The photos of one spot, along the bottom of the map. */
@Composable
private fun PlaceSheet(items: List<MediaItem>, title: String?, onOpen: (Int) -> Unit, onAll: () -> Unit, onMaps: () -> Unit) {
    if (items.isEmpty()) return
    Glass(Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 640.dp).fillMaxWidth(), RoundedCornerShape(26.dp), strong = true) {
        Column(Modifier.padding(vertical = 14.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(title ?: "Here", color = Ink.onGlass, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (items.size == 1) "1 item" else "${items.size} items", color = Ink.muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(items, key = { _, it -> it.key }) { i, item -> AssetTile(item, 256, Modifier.size(84.dp), radius = 12, onClick = { onOpen(i) }) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(Icons.Rounded.GridView, "Show all", Modifier.weight(1f), onClick = onAll)
                Pill(Icons.Rounded.Map, "Open in Maps", Modifier.weight(1f), onClick = onMaps)
            }
        }
    }
}
