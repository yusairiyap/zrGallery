package com.zr.zr_gallery.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zr.zr_gallery.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A sticker made in the sticker maker: a transparent PNG kept inside the app. Animated ones also have a WebP that moves. */
data class Sticker(
    val id: String,
    val name: String,
    val createdAt: Long,
    val width: Int,
    val height: Int,
    val animated: Boolean = false,
) {
    /** Height / width, used to size the sticker from its width. */
    val aspect: Float get() = if (width > 0 && height > 0) height.toFloat() / width else 1f

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("createdAt", createdAt)
        .put("w", width).put("h", height).put("animated", animated)

    companion object {
        fun fromJson(j: JSONObject) = Sticker(
            id = j.getString("id"),
            name = j.optString("name", "Sticker"),
            createdAt = j.optLong("createdAt", 0L),
            width = j.optInt("w", 0),
            height = j.optInt("h", 0),
            animated = j.optBoolean("animated", false),
        )
    }
}

/**
 * One sticker stuck somewhere in the app.
 *
 * [surface] says where: "album:<albumId>" is an album or folder page,
 * "card:<albumId>" its card on the Albums tab, "tab:albums" the Albums tab
 * itself. [x] and [y] are the sticker's centre as a share of the surface's
 * width and height, so it keeps its place when the surface changes size.
 * They may go below 0 or above 1: a sticker can hang over the edge.
 * [size] is the sticker's width as a share of the surface's width.
 */
data class StickerPlacement(
    val id: String,
    val stickerId: String,
    val surface: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = DEFAULT_SIZE,
    val rotation: Float = 0f,
    val flip: Boolean = false,
    val z: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("sticker", stickerId).put("surface", surface)
        .put("x", x.toDouble()).put("y", y.toDouble()).put("size", size.toDouble())
        .put("rot", rotation.toDouble()).put("flip", flip).put("z", z)

    /** Back to the middle, at the starting size, upright and not flipped. */
    fun reset(defaultSize: Float = DEFAULT_SIZE) = copy(x = 0.5f, y = 0.5f, size = defaultSize, rotation = 0f, flip = false)

    companion object {
        const val DEFAULT_SIZE = 0.34f
        const val MIN_SIZE = 0.05f
        const val MAX_SIZE = 2.5f

        fun fromJson(j: JSONObject) = StickerPlacement(
            id = j.getString("id"),
            stickerId = j.getString("sticker"),
            surface = j.getString("surface"),
            x = j.optDouble("x", 0.5).toFloat(),
            y = j.optDouble("y", 0.5).toFloat(),
            size = j.optDouble("size", DEFAULT_SIZE.toDouble()).toFloat(),
            rotation = j.optDouble("rot", 0.0).toFloat(),
            flip = j.optBoolean("flip", false),
            z = j.optInt("z", 0),
        )
    }
}

/** Starting size for a new sticker: smaller on a full page, bigger on a card. */
fun defaultStickerSize(surface: String) = if (surface.startsWith("card:")) 0.5f else StickerPlacement.DEFAULT_SIZE

/**
 * The page a surface belongs to. A sticker dragged on that page can be
 * dropped onto any photo or card of it ("tile:<album>|<photo>",
 * "card:<album>"), or onto the page itself, where it stays put.
 */
fun stickerGroupOf(surface: String): String? = when {
    surface.startsWith("album:") -> surface
    surface.startsWith("tile:") -> "album:" + surface.removePrefix("tile:").substringBefore('|')
    surface == "tab:albums" || surface.startsWith("card:") -> "tab:albums"
    else -> null
}

/** The surface of one photo's thumbnail on one album page. */
fun tileSurface(albumId: String, assetKey: String) = "tile:$albumId|$assetKey"


/**
 * The sticker library and every placed sticker, plus the sticker settings.
 * Saved in the same preferences as the rest of the app, PNG files in the
 * app's own storage so they stay even if the copy in Pictures is deleted.
 */
class StickerStore(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("zrgallery", Context.MODE_PRIVATE)
    private val dir: File get() = File(context.filesDir, "stickers").apply { mkdirs() }

    var library by mutableStateOf<List<Sticker>>(emptyList()); private set
    var placements by mutableStateOf<List<StickerPlacement>>(emptyList()); private set

    /** Show placed stickers at all. */
    var show by mutableStateOf(true); private set
    /** Let stickers hang over the edge of a card or page. */
    var overEdges by mutableStateOf(true); private set
    /** Page stickers sit over the photos (true) or behind them, on the background. */
    var inFront by mutableStateOf(true); private set
    /** A soft shadow under every sticker. */
    var shadow by mutableStateOf(true); private set
    /** 0.3 to 1. */
    var opacity by mutableStateOf(1f); private set
    /** Sticker maker: start with "Keep the main subject only" on. */
    var keepLargest by mutableStateOf(true); private set
    /** Sticker maker: white outline around new stickers, like a die-cut sticker. */
    var defaultOutline by mutableStateOf(true); private set
    /** Sticker maker: also save a copy to Pictures/zrGallery/Stickers. */
    var saveCopy by mutableStateOf(true); private set

    init {
        read()
    }

    private fun read() {
        library = parse("stickerLib") { Sticker.fromJson(it) }.filter { file(it.id).exists() }
        val ids = library.map { it.id }.toSet()
        placements = parse("stickerPlacements") { StickerPlacement.fromJson(it) }.filter { it.stickerId in ids }
        show = Store.get(prefs, "stickerShow") as? Boolean ?: true
        overEdges = Store.get(prefs, "stickerOverEdges") as? Boolean ?: true
        inFront = Store.get(prefs, "stickerInFront") as? Boolean ?: true
        shadow = Store.get(prefs, "stickerShadow") as? Boolean ?: true
        opacity = ((Store.get(prefs, "stickerOpacity") as? Number)?.toFloat() ?: 1f).coerceIn(0.3f, 1f)
        keepLargest = Store.get(prefs, "stickerKeepLargest") as? Boolean ?: true
        defaultOutline = Store.get(prefs, "stickerOutline") as? Boolean ?: true
        saveCopy = Store.get(prefs, "stickerSaveCopy") as? Boolean ?: true
    }

    private fun <T> parse(key: String, f: (JSONObject) -> T): List<T> {
        val out = mutableListOf<T>()
        try {
            val arr = JSONArray(Store.get(prefs, key) as? String ?: "[]")
            for (i in 0 until arr.length()) {
                try { out += f(arr.getJSONObject(i)) } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        return out
    }

    private fun saveLibrary() = Store.put(prefs, "stickerLib", JSONArray(library.map { it.toJson() }).toString())
    private fun savePlacements() = Store.put(prefs, "stickerPlacements", JSONArray(placements.map { it.toJson() }).toString())

    fun file(id: String) = File(dir, "$id.png")
    /** The moving picture of an animated sticker, ready for WhatsApp. */
    fun animatedFile(id: String) = File(dir, "$id.webp")
    fun sticker(id: String) = library.firstOrNull { it.id == id }

    // ---- Settings ----

    @JvmName("changeShow") fun setShow(v: Boolean) { show = v; Store.put(prefs, "stickerShow", v) }
    @JvmName("changeOverEdges") fun setOverEdges(v: Boolean) { overEdges = v; Store.put(prefs, "stickerOverEdges", v) }
    @JvmName("changeInFront") fun setInFront(v: Boolean) { inFront = v; Store.put(prefs, "stickerInFront", v) }
    @JvmName("changeShadow") fun setShadow(v: Boolean) { shadow = v; Store.put(prefs, "stickerShadow", v) }
    @JvmName("changeOpacity") fun setOpacity(v: Float) { opacity = v.coerceIn(0.3f, 1f); Store.put(prefs, "stickerOpacity", opacity.toDouble()) }
    @JvmName("changeKeepLargest") fun setKeepLargest(v: Boolean) { keepLargest = v; Store.put(prefs, "stickerKeepLargest", v) }
    @JvmName("changeDefaultOutline") fun setDefaultOutline(v: Boolean) { defaultOutline = v; Store.put(prefs, "stickerOutline", v) }
    @JvmName("changeSaveCopy") fun setSaveCopy(v: Boolean) { saveCopy = v; Store.put(prefs, "stickerSaveCopy", v) }

    // ---- Library ----

    /** Keeps [png] as a new sticker and returns it. */
    suspend fun add(png: ByteArray, name: String, width: Int, height: Int): Sticker = withContext(Dispatchers.IO) {
        val s = Sticker(newId(), name, System.currentTimeMillis(), width, height)
        file(s.id).writeBytes(png)
        withContext(Dispatchers.Main) {
            library = listOf(s) + library
            saveLibrary()
        }
        s
    }

    /** Keeps an animated sticker: [webp] moves, [poster] is the still for places that can't. */
    suspend fun addAnimated(webp: ByteArray, poster: ByteArray, name: String, width: Int, height: Int): Sticker = withContext(Dispatchers.IO) {
        val s = Sticker(newId(), name, System.currentTimeMillis(), width, height, animated = true)
        animatedFile(s.id).writeBytes(webp)
        file(s.id).writeBytes(poster)
        withContext(Dispatchers.Main) {
            library = listOf(s) + library
            saveLibrary()
        }
        s
    }

    /** Saves a new picture for an existing sticker, after it was edited. */
    suspend fun replace(id: String, png: ByteArray, width: Int, height: Int) = withContext(Dispatchers.IO) {
        file(id).writeBytes(png)
        withContext(Dispatchers.Main) {
            StickerBitmaps.forget(id)
            library = library.map { if (it.id == id) it.copy(width = width, height = height) else it }
            saveLibrary()
            version++
        }
    }

    /** Goes up whenever a sticker's picture changes, so screens reload it. */
    var version by mutableStateOf(0); private set

    fun projectDir(id: String) = File(dir, "$id.project").apply { mkdirs() }
    fun hasProject(id: String) = File(dir, "$id.project/meta.json").exists()

    fun rename(id: String, name: String) {
        library = library.map { if (it.id == id) it.copy(name = name) else it }
        saveLibrary()
    }

    /** Deletes the sticker and takes it off everywhere it was placed. */
    fun delete(id: String) {
        library = library.filterNot { it.id == id }
        placements = placements.filterNot { it.stickerId == id }
        saveLibrary(); savePlacements()
        StickerBitmaps.forget(id)
        try { file(id).delete(); animatedFile(id).delete() } catch (_: Exception) {}
        try { File(dir, "$id.project").deleteRecursively() } catch (_: Exception) {}
    }

    // ---- Placements ----

    fun on(surface: String) = placements.filter { it.surface == surface }.sortedBy { it.z }
    fun count(surface: String) = placements.count { it.surface == surface }
    /** Stickers on a page and on every photo or card of it. */
    fun countInGroup(group: String) = placements.count { stickerGroupOf(it.surface) == group }

    /** Every sticker of a page, its photos and cards included, back to the page middle. */
    fun resetGroup(group: String) {
        placements = placements.map { p ->
            if (stickerGroupOf(p.surface) == group) p.reset(defaultStickerSize(group)).copy(surface = group) else p
        }
        savePlacements()
    }

    fun clearGroup(group: String) {
        placements = placements.filterNot { stickerGroupOf(it.surface) == group }
        savePlacements()
    }

    fun place(stickerId: String, surface: String): StickerPlacement {
        val top = placements.filter { it.surface == surface }.maxOfOrNull { it.z } ?: 0
        // Each new one lands a little off the last, so they don't stack exactly.
        val n = count(surface)
        val off = ((n % 5) - 2) * 0.06f
        val p = StickerPlacement(newId(), stickerId, surface, 0.5f + off, 0.5f + off, defaultStickerSize(surface), z = top + 1)
        placements = placements + p
        savePlacements()
        return p
    }

    fun update(p: StickerPlacement) {
        placements = placements.map { if (it.id == p.id) p else it }
        savePlacements()
    }

    fun remove(id: String) {
        placements = placements.filterNot { it.id == id }
        savePlacements()
    }

    fun toFront(id: String) {
        val p = placements.firstOrNull { it.id == id } ?: return
        val top = placements.filter { it.surface == p.surface }.maxOf { it.z }
        if (p.z < top) update(p.copy(z = top + 1))
    }

    fun toBack(id: String) {
        val p = placements.firstOrNull { it.id == id } ?: return
        val low = placements.filter { it.surface == p.surface }.minOf { it.z }
        if (p.z > low) update(p.copy(z = low - 1))
    }

    /** Puts every sticker on [surface] back in the middle at its starting size. */
    fun resetSurface(surface: String) {
        val size = defaultStickerSize(surface)
        placements = placements.map { if (it.surface == surface) it.reset(size) else it }
        savePlacements()
    }

    fun clearSurface(surface: String) {
        placements = placements.filterNot { it.surface == surface }
        savePlacements()
    }

    fun clearAll() {
        placements = emptyList()
        savePlacements()
    }
}

/** Sticker pictures, decoded once at a size that suits the screen. */
object StickerBitmaps {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun cached(id: String): ImageBitmap? = cache.get(id)

    suspend fun load(store: StickerStore, id: String, maxPx: Int = 768): ImageBitmap? = cache.get(id) ?: withContext(Dispatchers.IO) {
        try {
            val f = store.file(id)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxPx || bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
            val bmp: Bitmap = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@withContext null
            bmp.asImageBitmap().also { cache.put(id, it) }
        } catch (_: Exception) {
            null
        }
    }

    fun forget(id: String) { cache.remove(id) }
}
