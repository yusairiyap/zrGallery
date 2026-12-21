package com.zr.zr_gallery.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zr.zr_gallery.model.CollageFolder
import com.zr.zr_gallery.model.CollagePreset
import com.zr.zr_gallery.model.CustomAlbum
import com.zr.zr_gallery.model.moved
import org.json.JSONArray
import org.json.JSONObject

/** A search kept as an album. */
data class SavedSearch(val id: String, val name: String, val query: String)

/**
 * Everything the user can change, saved on the phone.
 *
 * Each value is Compose state, so screens that read it redraw when it
 * changes. Keys and value formats are the same as the Flutter build's, so
 * the first start migrates its settings and old backups still restore.
 */
class AppSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("zrgallery", Context.MODE_PRIVATE)

    init {
        FlutterMigration.migrate(context, prefs)
    }

    /** 0 follows the phone, 1 light, 2 dark. */
    var themeMode by mutableStateOf(0); private set
    var masonry by mutableStateOf(false); private set
    /** "glass" (rounded tiles with gaps) or "flat" (edge to edge). */
    var gridStyle by mutableStateOf("glass"); private set
    val flatGrid: Boolean get() = gridStyle == "flat"
    var showVaultButton by mutableStateOf(false); private set
    var columns by mutableStateOf(3); private set
    /** Album card columns. 0 picks from the screen width. */
    var albumColumns by mutableStateOf(0); private set
    /** Card columns on the Smart tab, kept apart from the Albums tab. 0 picks from the screen width. */
    var smartColumns by mutableStateOf(0); private set
    var itemSort by mutableStateOf("newest"); private set
    var albumSort by mutableStateOf("custom"); private set
    var collageSort by mutableStateOf("newest"); private set
    var uiSize by mutableStateOf("medium"); private set
    val uiScale: Float
        get() = when (uiSize) {
            "small" -> 0.86f
            "large" -> 1.25f
            else -> 1f
        }
    var slideSeconds by mutableStateOf(4.0); private set
    var kenBurns by mutableStateOf(true); private set
    var highRefresh by mutableStateOf(true); private set
    var musicId by mutableStateOf<String?>(null); private set
    var musicTitle by mutableStateOf<String?>(null); private set

    /** Album id to the asset id used as its background. */
    var backgrounds by mutableStateOf<Map<String, String>>(emptyMap()); private set
    var favorites by mutableStateOf<Set<String>>(emptySet()); private set
    /** Folders in the vault. */
    var hiddenAlbums by mutableStateOf<Set<String>>(emptySet()); private set
    /** Single items in the vault. */
    var hiddenAssets by mutableStateOf<Set<String>>(emptySet()); private set
    var collages by mutableStateOf<List<CollagePreset>>(emptyList()); private set
    var customAlbums by mutableStateOf<List<CustomAlbum>>(emptyList()); private set
    var collageFolders by mutableStateOf<List<CollageFolder>>(emptyList()); private set
    /** Albums hidden from the list, without a lock. */
    var listHiddenAlbums by mutableStateOf<Set<String>>(emptySet()); private set
    var folderOrder by mutableStateOf<List<String>>(emptyList()); private set
    var myOrder by mutableStateOf<List<String>>(emptyList()); private set
    /** Phone folders shown under My albums. */
    var myFolders by mutableStateOf<List<String>>(emptyList()); private set
    var pinnedAlbums by mutableStateOf<List<String>>(emptyList()); private set
    var glassBlur by mutableStateOf(true); private set
    /** Photos and albums fade out softly at the top and bottom while scrolling. */
    var softEdges by mutableStateOf(true); private set
    /** With Glass blur on: drop the blur around a playing video, bring it back on pause. */
    var videoNoBlur by mutableStateOf(true); private set
    var hqBackgrounds by mutableStateOf(true); private set
    var tileRadius by mutableStateOf(12); private set
    var tileSpacing by mutableStateOf(4); private set
    var collageFolderId by mutableStateOf<String?>(null); private set
    var snapFolderId by mutableStateOf<String?>(null); private set
    var albumPaneWidth by mutableStateOf(420.0); private set
    /** Accent as ARGB, or null for the built-in violet. */
    var accentColor by mutableStateOf<Long?>(null); private set
    /** default, grad:NAME, color:ARGB or asset:ID. */
    var appBackground by mutableStateOf("default"); private set
    var videoSwipeCloses by mutableStateOf(false); private set
    var videoSwipePages by mutableStateOf(true); private set
    /** Font for the whole app, an id from appFonts. */
    var font by mutableStateOf("outfit"); private set
    /** Show the Folders group on the Albums tab. Off shows My albums only. */
    var showFolders by mutableStateOf(true); private set

    // ---- Smart features: everything here works on the phone only ----
    /** Look at photos and videos to sort and search them by what is in them. */
    var smartOn by mutableStateOf(false); private set
    /** Read words in photos (documents, receipts, signs). */
    var smartText by mutableStateOf(true); private set
    /** Count faces (people, selfies, groups). It never works out who somebody is. */
    var smartFaces by mutableStateOf(true); private set
    /** Read where photos were taken, for the map and places. */
    var smartPlace by mutableStateOf(false); private set
    /** Only look at photos while the phone charges. */
    var smartCharging by mutableStateOf(false); private set
    /** "" while the phone may look through photos, "paused", or "stopped" until started again in Settings. */
    var smartHold by mutableStateOf(""); private set
    /** True once asked for the notification of a long look. */
    var askedNotify = false; private set
    /** Make albums for trips, busy days and places. */
    var autoAlbums by mutableStateOf(true); private set
    /** Pick the photos and videos that suit collages and frames best. */
    var creativePicks by mutableStateOf(true); private set
    /** Searches kept as albums that fill themselves. */
    var savedSearches by mutableStateOf<List<SavedSearch>>(emptyList()); private set
    var recentSearches by mutableStateOf<List<String>>(emptyList()); private set
    /** Smart album id to the items the user said don't belong in it. */
    var notIn by mutableStateOf<Map<String, Set<String>>>(emptyMap()); private set
    /** Made-up albums the user doesn't want to see. */
    var hiddenAuto by mutableStateOf<Set<String>>(emptySet()); private set

    init {
        read()
    }

    // ---- Reading and writing the store ----

    private fun bool(key: String, def: Boolean) = Store.get(prefs, key) as? Boolean ?: def
    private fun int(key: String, def: Int) = (Store.get(prefs, key) as? Number)?.toInt() ?: def
    private fun long(key: String) = (Store.get(prefs, key) as? Number)?.toLong()
    private fun double(key: String, def: Double) = (Store.get(prefs, key) as? Number)?.toDouble() ?: def
    private fun string(key: String) = Store.get(prefs, key) as? String
    @Suppress("UNCHECKED_CAST")
    private fun list(key: String) = (Store.get(prefs, key) as? List<String>) ?: emptyList()

    private fun put(key: String, value: Any?) = Store.put(prefs, key, value)

    private fun pick(value: String?, allowed: List<String>, fallback: String) =
        if (value != null && value in allowed) value else fallback

    private fun read() {
        themeMode = int("themeMode", 0).coerceIn(0, 2)
        masonry = bool("masonry", false)
        gridStyle = if (string("gridStyle") == "flat") "flat" else "glass"
        showVaultButton = bool("showVaultButton", false)
        columns = int("columns", 3).coerceIn(1, 8)
        albumColumns = int("albumColumns", 0).coerceIn(0, 10)
        smartColumns = int("smartColumns", 0).coerceIn(0, 10)
        itemSort = pick(string("itemSort"), itemSorts, "newest")
        albumSort = pick(string("albumSort"), albumSorts, "custom")
        collageSort = pick(string("collageSort"), collageSorts, "newest")
        uiSize = pick(string("uiSize"), uiSizes, "medium")
        slideSeconds = double("slideSeconds", 4.0)
        kenBurns = bool("kenBurns", true)
        highRefresh = bool("highRefresh", true)
        musicId = string("musicId")
        musicTitle = string("musicTitle")
        backgrounds = try {
            val j = JSONObject(string("backgrounds") ?: "{}")
            j.keys().asSequence().associateWith { j.get(it).toString() }
        } catch (_: Exception) {
            emptyMap()
        }
        favorites = list("favorites").toSet()
        hiddenAlbums = list("hiddenAlbums").toSet()
        hiddenAssets = list("hiddenAssets").toSet()
        collages = jsonList("collages") { CollagePreset.fromJson(it) }
        customAlbums = jsonList("customAlbums") { CustomAlbum.fromJson(it) }
        collageFolders = jsonList("collageFolders") { CollageFolder.fromJson(it) }
        listHiddenAlbums = list("listHiddenAlbums").toSet()
        folderOrder = list("folderOrder")
        myOrder = list("myOrder")
        myFolders = list("myFolders")
        pinnedAlbums = list("pinnedAlbums")
        glassBlur = bool("glassBlur", true)
        softEdges = bool("softEdges", true)
        videoNoBlur = bool("videoNoBlur", true)
        hqBackgrounds = bool("hqBackgrounds", true)
        tileRadius = int("tileRadius", 12).coerceIn(0, 28)
        tileSpacing = int("tileSpacing", 4).coerceIn(0, 16)
        collageFolderId = string("collageFolderId")
        snapFolderId = string("snapFolderId")
        albumPaneWidth = double("albumPaneWidth", 420.0)
        accentColor = long("accentColor")
        appBackground = string("appBackground") ?: "default"
        videoSwipeCloses = bool("videoSwipeCloses", false)
        videoSwipePages = bool("videoSwipePages", true)
        font = string("font") ?: "outfit"
        showFolders = bool("showFolders", true)
        smartOn = bool("smartOn", false)
        smartText = bool("smartText", true)
        smartFaces = bool("smartFaces", true)
        smartPlace = bool("smartPlace", false)
        smartCharging = bool("smartCharging", false)
        smartHold = prefs.getString("smartHold", null) ?: ""
        askedNotify = bool("askedNotify", false)
        autoAlbums = bool("autoAlbums", true)
        creativePicks = bool("creativePicks", true)
        savedSearches = jsonList("savedSearches") { SavedSearch(it.getString("id"), it.getString("name"), it.getString("query")) }
        recentSearches = list("recentSearches")
        notIn = try {
            val j = JSONObject(string("notIn") ?: "{}")
            j.keys().asSequence().associateWith { k -> j.getJSONArray(k).let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } } }
        } catch (_: Exception) {
            emptyMap()
        }
        hiddenAuto = list("hiddenAuto").toSet()
    }

    private fun <T> jsonList(key: String, parse: (JSONObject) -> T): List<T> {
        val out = mutableListOf<T>()
        try {
            val arr = JSONArray(string(key) ?: "[]")
            for (i in 0 until arr.length()) {
                // Skip one damaged entry instead of losing them all.
                try {
                    out += parse(arr.getJSONObject(i))
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    // ---- Simple values ----

    @JvmName("changeThemeMode")

    fun setThemeMode(v: Int) { themeMode = v; put("themeMode", v) }
    @JvmName("changeMasonry")
    fun setMasonry(v: Boolean) { masonry = v; put("masonry", v) }
    @JvmName("changeGridStyle")
    fun setGridStyle(v: String) { gridStyle = if (v == "flat") "flat" else "glass"; put("gridStyle", gridStyle) }
    @JvmName("changeShowVaultButton")
    fun setShowVaultButton(v: Boolean) { showVaultButton = v; put("showVaultButton", v) }
    @JvmName("changeColumns")
    fun setColumns(v: Int) { columns = v.coerceIn(1, 8); put("columns", columns) }
    @JvmName("changeAlbumColumns")
    fun setAlbumColumns(v: Int) { albumColumns = v.coerceIn(0, 10); put("albumColumns", albumColumns) }
    @JvmName("changeSmartColumns")
    fun setSmartColumns(v: Int) { smartColumns = v.coerceIn(0, 10); put("smartColumns", smartColumns) }
    @JvmName("changeItemSort")
    fun setItemSort(v: String) { itemSort = pick(v, itemSorts, "newest"); put("itemSort", itemSort) }
    @JvmName("changeAlbumSort")
    fun setAlbumSort(v: String) { albumSort = pick(v, albumSorts, "custom"); put("albumSort", albumSort) }
    @JvmName("changeCollageSort")
    fun setCollageSort(v: String) { collageSort = pick(v, collageSorts, "newest"); put("collageSort", collageSort) }
    @JvmName("changeUiSize")
    fun setUiSize(v: String) { uiSize = pick(v, uiSizes, "medium"); put("uiSize", uiSize) }
    @JvmName("changeSlideSeconds")
    fun setSlideSeconds(v: Double) { slideSeconds = v; put("slideSeconds", v) }
    @JvmName("changeKenBurns")
    fun setKenBurns(v: Boolean) { kenBurns = v; put("kenBurns", v) }
    @JvmName("changeHighRefresh")
    fun setHighRefresh(v: Boolean) { highRefresh = v; put("highRefresh", v) }
    @JvmName("changeGlassBlur")
    fun setGlassBlur(v: Boolean) { glassBlur = v; put("glassBlur", v) }
    @JvmName("changeVideoNoBlur")
    fun setVideoNoBlur(v: Boolean) { videoNoBlur = v; put("videoNoBlur", v) }
    @JvmName("changeHqBackgrounds")
    fun setHqBackgrounds(v: Boolean) { hqBackgrounds = v; put("hqBackgrounds", v) }
    @JvmName("changeTileRadius")
    fun setTileRadius(v: Int) { tileRadius = v.coerceIn(0, 28); put("tileRadius", tileRadius) }
    @JvmName("changeTileSpacing")
    fun setTileSpacing(v: Int) { tileSpacing = v.coerceIn(0, 16); put("tileSpacing", tileSpacing) }
    /** Gap between photos in the Rounded look (Edge to edge keeps a hairline). */
    val photoGap: Int get() = tileSpacing
    /** Gap between album cards; 10dp at the default spacing. */
    val albumGap: Int get() = 4 + (tileSpacing * 3) / 2
    @JvmName("changeSoftEdges")
    fun setSoftEdges(v: Boolean) { softEdges = v; put("softEdges", v) }
    @JvmName("changeAppBackground")
    fun setAppBackground(v: String) { appBackground = v; put("appBackground", v) }
    @JvmName("changeVideoSwipeCloses")
    fun setVideoSwipeCloses(v: Boolean) { videoSwipeCloses = v; put("videoSwipeCloses", v) }
    @JvmName("changeVideoSwipePages")
    fun setVideoSwipePages(v: Boolean) { videoSwipePages = v; put("videoSwipePages", v) }
    @JvmName("changeFont")
    fun setFont(v: String) { font = v; put("font", v) }
    @JvmName("changeShowFolders")
    fun setShowFolders(v: Boolean) { showFolders = v; put("showFolders", v) }
    @JvmName("changeAlbumPaneWidth")
    fun setAlbumPaneWidth(v: Double) { albumPaneWidth = v; put("albumPaneWidth", v) }

    @JvmName("changeAccentColor")

    fun setAccentColor(argb: Long?) { accentColor = argb; put("accentColor", argb) }

    fun setMusic(id: String?, title: String?) {
        musicId = id
        musicTitle = if (id == null) null else title ?: "Music"
        put("musicId", musicId)
        put("musicTitle", musicTitle)
    }

    // ---- Backgrounds, favourites, hidden ----

    fun backgroundFor(albumId: String): String? = backgrounds[albumId]

    fun setBackground(albumId: String, assetId: String?) {
        backgrounds = if (assetId == null) backgrounds - albumId else backgrounds + (albumId to assetId)
        saveBackgrounds()
    }

    private fun saveBackgrounds() = put("backgrounds", JSONObject(backgrounds).toString())

    fun isFavorite(id: String) = id in favorites
    fun toggleFavorite(id: String) = setFavorites(listOf(id), !isFavorite(id))
    @JvmName("changeFavorites")
    fun setFavorites(ids: Collection<String>, favorite: Boolean) {
        favorites = if (favorite) favorites + ids else favorites - ids.toSet()
        put("favorites", favorites.toList())
    }

    fun setAssetsHidden(ids: Collection<String>, hidden: Boolean) {
        hiddenAssets = if (hidden) hiddenAssets + ids else hiddenAssets - ids.toSet()
        put("hiddenAssets", hiddenAssets.toList())
    }

    fun setAlbumHidden(albumId: String, hidden: Boolean) {
        hiddenAlbums = if (hidden) hiddenAlbums + albumId else hiddenAlbums - albumId
        put("hiddenAlbums", hiddenAlbums.toList())
    }

    fun isListHidden(albumId: String) = albumId in listHiddenAlbums
    fun setListHidden(albumId: String, hidden: Boolean) {
        listHiddenAlbums = if (hidden) listHiddenAlbums + albumId else listHiddenAlbums - albumId
        put("listHiddenAlbums", listHiddenAlbums.toList())
    }

    // ---- Collages ----

    fun saveCollage(preset: CollagePreset) {
        val i = collages.indexOfFirst { it.id == preset.id }
        collages = if (i >= 0) collages.toMutableList().also { it[i] = preset } else listOf(preset) + collages
        saveCollages()
    }

    fun deleteCollage(id: String) {
        collages = collages.filterNot { it.id == id }
        saveCollages()
    }

    fun moveCollageToFolder(presetId: String, folderId: String?) {
        collages = collages.map { if (it.id == presetId) it.copy(folderId = folderId) else it }
        saveCollages()
    }

    fun renameCollage(presetId: String, name: String) {
        collages = collages.map { if (it.id == presetId) it.copy(name = name) else it }
        saveCollages()
    }

    private fun saveCollages() = put("collages", JSONArray(collages.map { it.toJson() }).toString())

    fun createCollageFolder(name: String): CollageFolder {
        val f = CollageFolder.create(name)
        collageFolders = collageFolders + f
        saveCollageFolders()
        return f
    }

    fun renameCollageFolder(id: String, name: String) {
        collageFolders = collageFolders.map { if (it.id == id) it.copy(name = name) else it }
        saveCollageFolders()
    }

    /** Deletes the folder; its collages move back to the top level. */
    fun deleteCollageFolder(id: String) {
        collageFolders = collageFolders.filterNot { it.id == id }
        collages = collages.map { if (it.folderId == id) it.copy(folderId = null) else it }
        saveCollageFolders()
        saveCollages()
    }

    private fun saveCollageFolders() =
        put("collageFolders", JSONArray(collageFolders.map { it.toJson() }).toString())

    // ---- Custom albums ----

    fun customAlbum(id: String): CustomAlbum? = customAlbums.firstOrNull { it.id == id }

    fun createAlbum(name: String, ids: List<String> = emptyList()): CustomAlbum {
        val a = CustomAlbum.create(name, ids.distinct())
        customAlbums = customAlbums + a
        saveAlbums()
        return a
    }

    fun renameAlbum(id: String, name: String) = updateAlbum(id) { it.copy(name = name) }

    fun deleteAlbum(id: String) {
        customAlbums = customAlbums.filterNot { it.id == id }
        backgrounds = backgrounds - "custom:$id"
        listHiddenAlbums = listHiddenAlbums - "custom:$id"
        saveBackgrounds()
        put("listHiddenAlbums", listHiddenAlbums.toList())
        saveAlbums()
    }

    /** Adds to the end of an album, skipping ones in it. Returns how many were added. */
    fun addToAlbum(id: String, ids: List<String>): Int {
        var added = 0
        updateAlbum(id) { a ->
            val fresh = ids.filterNot { it in a.assetIds }.distinct()
            added = fresh.size
            a.copy(assetIds = a.assetIds + fresh)
        }
        return added
    }

    fun removeFromAlbum(id: String, ids: Collection<String>) {
        val remove = ids.toSet()
        updateAlbum(id) { a -> a.copy(assetIds = a.assetIds.filterNot { it in remove }) }
    }

    fun setAlbumItems(id: String, ids: List<String>) = updateAlbum(id) { it.copy(assetIds = ids) }

    private fun updateAlbum(id: String, change: (CustomAlbum) -> CustomAlbum) {
        customAlbums = customAlbums.map { if (it.id == id) change(it) else it }
        saveAlbums()
    }

    private fun saveAlbums() = put("customAlbums", JSONArray(customAlbums.map { it.toJson() }).toString())

    // ---- Album order, pins, My albums ----

    /**
     * [items] in the saved order (myOrder or folderOrder). Items not in it
     * keep their own order after those. Pinned ones come first.
     */
    fun <T> sortByOrder(items: List<T>, id: (T) -> String, mine: Boolean): List<T> {
        val order = if (mine) myOrder else folderOrder
        val rank = order.withIndex().associate { it.value to it.index }
        return items.withIndex().sortedBy { (i, item) ->
            val key = id(item)
            val r = rank[key] ?: (order.size + i)
            if (isPinned(key)) r - 1_000_000 else r
        }.map { it.value }
    }

    /** Moves album [fromId] to where [toId] is. [shownIds] is the section as shown. */
    fun moveInSection(shownIds: List<String>, fromId: String, toId: String, mine: Boolean) {
        val from = shownIds.indexOf(fromId)
        val to = shownIds.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return
        setSectionOrder(shownIds.moved(from, to), mine)
    }

    /** Saves a whole section order, keeping the place of albums not shown now. */
    fun setSectionOrder(shownIds: List<String>, mine: Boolean) {
        val old = if (mine) myOrder else folderOrder
        val merged = shownIds + old.filterNot { it in shownIds }
        if (mine) {
            myOrder = merged
            put("myOrder", merged)
        } else {
            folderOrder = merged
            put("folderOrder", merged)
        }
    }

    fun isPinned(albumId: String) = albumId in pinnedAlbums
    fun setPinned(albumId: String, pinned: Boolean) {
        pinnedAlbums = pinnedAlbums.filterNot { it == albumId } + if (pinned) listOf(albumId) else emptyList()
        put("pinnedAlbums", pinnedAlbums)
    }

    fun isInMyAlbums(folderId: String) = folderId in myFolders
    fun setInMyAlbums(folderId: String, mine: Boolean) {
        myFolders = myFolders.filterNot { it == folderId } + if (mine) listOf(folderId) else emptyList()
        put("myFolders", myFolders)
    }

    /**
     * Remembers the folder collages or video snaps are saved into. The first
     * time it is found it also shows under My albums.
     */
    fun setOwnFolder(collage: Boolean, id: String) {
        val old = if (collage) collageFolderId else snapFolderId
        if (old == id) return
        if (collage) {
            collageFolderId = id
            put("collageFolderId", id)
        } else {
            snapFolderId = id
            put("snapFolderId", id)
        }
        if (id !in myFolders) {
            myFolders = myFolders + id
            put("myFolders", myFolders)
        }
    }

    // ---- Smart features ----

    @JvmName("changeSmartOn")
    fun setSmartOn(v: Boolean) { smartOn = v; put("smartOn", v); if (v) letGo(); smartChanged() }
    @JvmName("changeSmartText")
    fun setSmartText(v: Boolean) { smartText = v; put("smartText", v); smartChanged() }
    @JvmName("changeSmartFaces")
    fun setSmartFaces(v: Boolean) { smartFaces = v; put("smartFaces", v); smartChanged() }
    @JvmName("changeSmartPlace")
    fun setSmartPlace(v: Boolean) { smartPlace = v; put("smartPlace", v); if (v) letGo(); smartChanged() }
    /** Turning a feature on means go, even after a pause or stop. */
    private fun letGo() { smartHold = ""; put("smartHold", "") }
    /** Pauses ("paused"), stops ("stopped") or goes on (""). What was found stays. */
    fun changeSmartHold(v: String) { smartHold = v; put("smartHold", v); smartChanged() }
    fun noteAskedNotify() { askedNotify = true; put("askedNotify", true) }
    @JvmName("changeSmartCharging")
    fun setSmartCharging(v: Boolean) { smartCharging = v; put("smartCharging", v); smartChanged() }
    @JvmName("changeAutoAlbums")
    fun setAutoAlbums(v: Boolean) { autoAlbums = v; put("autoAlbums", v); smartChanged() }
    @JvmName("changeCreativePicks")
    fun setCreativePicks(v: Boolean) { creativePicks = v; put("creativePicks", v); smartChanged() }

    private fun smartChanged() = com.zr.zr_gallery.ZrApp.instance.insights.settingsChanged()

    fun saveSearch(name: String, query: String): SavedSearch {
        val s = SavedSearch(System.currentTimeMillis().toString(36), name, query)
        savedSearches = savedSearches + s
        saveSearches()
        return s
    }

    fun renameSearch(id: String, name: String) {
        savedSearches = savedSearches.map { if (it.id == id) it.copy(name = name) else it }
        saveSearches()
    }

    fun deleteSearch(id: String) {
        savedSearches = savedSearches.filterNot { it.id == id }
        saveSearches()
    }

    private fun saveSearches() =
        put("savedSearches", JSONArray(savedSearches.map { JSONObject().put("id", it.id).put("name", it.name).put("query", it.query) }).toString())

    fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        recentSearches = (listOf(q) + recentSearches.filterNot { it.equals(q, ignoreCase = true) }).take(10)
        put("recentSearches", recentSearches)
    }

    fun clearRecentSearches() { recentSearches = emptyList(); put("recentSearches", recentSearches) }

    /** Takes [ids] out of a smart album for good, or puts them back. */
    fun setNotIn(albumId: String, ids: Collection<String>, out: Boolean) {
        val old = notIn[albumId].orEmpty()
        val now = if (out) old + ids else old - ids.toSet()
        notIn = if (now.isEmpty()) notIn - albumId else notIn + (albumId to now)
        put("notIn", JSONObject(notIn.mapValues { JSONArray(it.value.toList()) }).toString())
    }

    fun setAutoHidden(albumId: String, hidden: Boolean) {
        hiddenAuto = if (hidden) hiddenAuto + albumId else hiddenAuto - albumId
        put("hiddenAuto", hiddenAuto.toList())
    }

    fun showAllAuto() { hiddenAuto = emptySet(); put("hiddenAuto", emptyList<String>()) }

    // ---- Backup ----

    /** Every saved setting, ready for JSON. */
    fun exportValues(): Map<String, Any?> = backupKeys.mapNotNull { key ->
        Store.get(prefs, key)?.let { key to it }
    }.toMap()

    /** Replaces the saved settings with backup [values], then reloads. */
    fun importValues(values: Map<String, Any?>) {
        for (key in backupKeys) {
            val v = values[key]
            when {
                v == null -> put(key, null)
                (key == "slideSeconds" || key == "albumPaneWidth") && v is Number -> put(key, v.toDouble())
                v is Int -> put(key, v.toLong())
                else -> put(key, v)
            }
        }
        read()
        smartChanged()
    }

    companion object {
        val itemSorts = listOf("newest", "oldest", "edited", "name")
        val albumSorts = listOf("custom", "name", "count", "newest")
        val collageSorts = listOf("newest", "oldest", "name")
        val uiSizes = listOf("small", "medium", "large")

        val backupKeys = listOf(
            "themeMode", "masonry", "gridStyle", "showVaultButton", "columns",
            "albumColumns", "smartColumns", "itemSort", "albumSort", "collageSort", "uiSize",
            "slideSeconds", "kenBurns", "highRefresh", "musicId", "musicTitle",
            "backgrounds", "favorites", "hiddenAlbums", "hiddenAssets", "collages",
            "customAlbums", "collageFolders", "listHiddenAlbums", "folderOrder",
            "myOrder", "myFolders", "pinnedAlbums", "glassBlur", "softEdges", "videoNoBlur", "hqBackgrounds", "tileRadius", "tileSpacing", "collageFolderId",
            "snapFolderId", "albumPaneWidth", "accentColor", "appBackground",
            "videoSwipeCloses", "videoSwipePages", "font", "showFolders",
            "smartOn", "smartText", "smartFaces", "smartPlace", "smartCharging", "autoAlbums", "creativePicks",
            "savedSearches", "recentSearches", "notIn", "hiddenAuto",
        )
    }
}
