package com.zr.zr_gallery.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.BatteryManager
import android.util.Log
import androidx.compose.runtime.Immutable
import com.zr.zr_gallery.model.AutoAlbum
import com.zr.zr_gallery.model.AutoAlbums
import com.zr.zr_gallery.model.CREATIVE_BAR
import com.zr.zr_gallery.model.Geo
import com.zr.zr_gallery.model.Insight
import com.zr.zr_gallery.model.MapPoint
import com.zr.zr_gallery.model.Moment
import com.zr.zr_gallery.model.Place
import com.zr.zr_gallery.model.PlaceNames
import com.zr.zr_gallery.model.categoriesOf
import com.zr.zr_gallery.model.creativeScore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Screenshots live in a folder with that name on every phone brand. */
val MediaItem.isScreenshot: Boolean get() = bucketName.contains("screenshot", ignoreCase = true)

/** Changes when the file does, so an edited photo is looked at again. */
val MediaItem.stamp: Long get() = modifiedSec * 31 + size

/** Everything worked out from the saved insights, rebuilt a few seconds after they change. */
@Immutable
class SmartIndex(
    val insights: Map<String, Insight> = emptyMap(),
    /** Item id to its category ids. */
    val categories: Map<String, Set<String>> = emptyMap(),
    /** Category id to its item ids. */
    val members: Map<String, Set<String>> = emptyMap(),
    val creative: Set<String> = emptySet(),
    val auto: List<AutoAlbum> = emptyList(),
    /** Every photo with a known place, newest first. */
    val points: List<MapPoint> = emptyList(),
    val places: Map<String, Place> = emptyMap(),
) {
    val autoById: Map<String, AutoAlbum> by lazy { auto.associateBy { it.id } }
}

/** How far the look through the library is. */
@Immutable
data class ScanProgress(
    val running: Boolean = false, val done: Int = 0, val total: Int = 0, val waiting: String? = null,
    /** A guess at the minutes left, or -1 while it is too early to say. */
    val minutes: Int = -1,
) {
    /** "57 of 9767 · about 40 min left" */
    fun text(): String = if (total == 0) "Getting ready" else "$done of $total" + when {
        minutes < 0 || !running -> ""
        minutes < 2 -> " · almost done"
        minutes < 90 -> " · about $minutes min left"
        else -> " · about ${(minutes + 30) / 60} hours left"
    }
}

/** The insights in a small database of their own. Never backed up or sent anywhere. */
private class InsightDb(context: Context) : SQLiteOpenHelper(context, "insights.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE insight (id TEXT PRIMARY KEY, stamp INTEGER, done INTEGER, labels TEXT, words TEXT, faces INTEGER, " +
                "face_share REAL, smile REAL, lat REAL, lon REAL, hash INTEGER, sharp REAL, colourful REAL, bright REAL, colours INTEGER)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        db.execSQL("DROP TABLE IF EXISTS insight")
        onCreate(db)
    }

    fun save(i: Insight) {
        val v = ContentValues().apply {
            put("id", i.id); put("stamp", i.stamp); put("done", i.done)
            put("labels", i.labels.entries.joinToString("|") { "${it.key}=${it.value}" })
            put("words", i.text); put("faces", i.faces); put("face_share", i.faceShare); put("smile", i.smile)
            // SQLite has no NaN: unknown places are stored as null.
            if (i.hasPlace) { put("lat", i.lat); put("lon", i.lon) } else { putNull("lat"); putNull("lon") }
            put("hash", i.hash); put("sharp", i.sharp); put("colourful", i.colourful); put("bright", i.bright); put("colours", i.colours)
        }
        writableDatabase.insertWithOnConflict("insight", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun all(): List<Insight> {
        val out = ArrayList<Insight>()
        readableDatabase.rawQuery("SELECT id,stamp,done,labels,words,faces,face_share,smile,lat,lon,hash,sharp,colourful,bright,colours FROM insight", null).use { c ->
            while (c.moveToNext()) {
                out += Insight(
                    id = c.getString(0), stamp = c.getLong(1), done = c.getInt(2),
                    labels = c.getString(3).orEmpty().split('|').mapNotNull { p ->
                        val at = p.lastIndexOf('=')
                        if (at <= 0) null else p.substring(0, at) to (p.substring(at + 1).toFloatOrNull() ?: return@mapNotNull null)
                    }.toMap(),
                    text = c.getString(4).orEmpty(), faces = c.getInt(5), faceShare = c.getFloat(6), smile = c.getFloat(7),
                    lat = if (c.isNull(8)) Double.NaN else c.getDouble(8), lon = if (c.isNull(9)) Double.NaN else c.getDouble(9),
                    hash = c.getLong(10), sharp = c.getFloat(11), colourful = c.getFloat(12), bright = c.getFloat(13), colours = c.getInt(14),
                )
            }
        }
        return out
    }

    fun delete(ids: Collection<String>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) db.delete("insight", "id=?", arrayOf(id))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear() = writableDatabase.delete("insight", null, null)
}

/**
 * The app's own smart index: looks at each photo and video once, on the
 * phone, and remembers what is in it.
 *
 * Nothing runs until it is turned on in Settings or on the Smart tab. The
 * work happens on one low-priority thread while the app is open, and in
 * [SmartScanJob] while the phone charges. It can stop at any moment and
 * carries on where it was. Vault folders and items are never looked at.
 */
class Insights(private val context: Context, private val repo: MediaRepository, private val settings: AppSettings) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db = InsightDb(context)
    private val all = ConcurrentHashMap<String, Insight>()
    private val sorted = ConcurrentHashMap<String, Pair<Insight, Set<String>>>()
    private val nearby = ConcurrentHashMap<Long, Place>()
    private val dirty = Channel<Unit>(Channel.CONFLATED)
    private val loaded = MutableStateFlow(false)
    private var job: Job? = null
    private val oneAtATime = kotlinx.coroutines.sync.Mutex()

    /** One thread that gives way to everything else the phone does. */
    private val quiet = Executors.newSingleThreadExecutor { r ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "smart-scan")
    }.asCoroutineDispatcher()

    private val _index = MutableStateFlow(SmartIndex())
    val index: StateFlow<SmartIndex> = _index
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress

    /** Towns of the world, read from the app's own files the first time they are needed. */
    val placeNames: PlaceNames by lazy { PlaceNames(context.assets.open("map/places.bin")) }

    /** True while the app is on screen. */
    @Volatile var onScreen = false
        private set
    val isBusy: Boolean get() = job?.isActive == true

    init {
        scope.launch {
            withContext(Dispatchers.IO) {
                try { db.all().forEach { all[it.id] = it } } catch (e: Exception) { Log.w(TAG, "Can't read insights", e) }
            }
            loaded.value = true
            touch()
            for (x in dirty) {
                try { rebuild() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "Rebuild failed", e) }
                // While scanning, insights change many times a second.
                delay(if (_progress.value.running) 4000 else 150)
            }
        }
        scope.launch {
            repo.library.collect { lib ->
                if (!lib.loaded) return@collect
                touch()
                if (onScreen) start()
            }
        }
    }

    /** Work out albums again soon, after a setting or insight changed. */
    fun touch() { dirty.trySend(Unit) }

    fun screenOn() { onScreen = true; start() }
    fun screenOff() { onScreen = false; if (ScanService.running == null) stop() }

    /** Settings changed: apply them now. */
    fun settingsChanged() {
        touch()
        stop()
        val on = (settings.smartOn || settings.smartPlace) && settings.smartHold.isEmpty()
        if (onScreen || ScanService.running != null || settings.smartHold == "paused") start()
        if (on || settings.smartHold == "stopped" || !settings.smartOn && !settings.smartPlace) {
            if (ScanService.running == null) ScanService.clear(context)
        }
        SmartScanJob.schedule(context, on)
    }

    fun hasPlacePermission() =
        context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Asks for the photo location permission if needed, then turns places on. False if it was refused. */
    suspend fun turnOnPlaces(): Boolean {
        if (!ActivityBridge.requestPermission(Manifest.permission.ACCESS_MEDIA_LOCATION)) return false
        settings.setSmartPlace(true)
        return true
    }

    fun stop() {
        job?.cancel()
        job = null
        _progress.value = _progress.value.copy(running = false)
    }

    /** Forgets everything found so far. */
    suspend fun clear() {
        val old = job
        stop()
        old?.join()
        withContext(Dispatchers.IO) { db.clear() }
        all.clear(); sorted.clear()
        _progress.value = ScanProgress()
        touch()
    }

    /** Starts looking through new photos, if it is turned on and not already going. */
    fun start() {
        if (job?.isActive == true) return
        if (!settings.smartOn && !settings.smartPlace) return
        if (settings.smartHold.isNotEmpty()) {
            // Only count, so the screen can say where it was left.
            if (settings.smartHold == "paused") scope.launch {
                val p = plan() ?: return@launch
                if (settings.smartHold == "paused") _progress.value = ScanProgress(done = p.before, total = p.before + p.left)
            }
            return
        }
        job = scope.launch(quiet) {
            try {
                // Let the app open smoothly first.
                delay(1500)
                scan()
            } finally {
                _progress.value = _progress.value.copy(running = false)
                touch()
            }
        }
    }

    private fun wanted(): Int {
        var w = 0
        if (settings.smartOn) {
            w = Insight.LOOK or Insight.LABELS
            if (settings.smartText) w = w or Insight.TEXT
            if (settings.smartFaces) w = w or Insight.FACES
        }
        if (settings.smartPlace && hasPlacePermission()) w = w or Insight.PLACE
        return w
    }

    private fun charging() = (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).isCharging

    private fun known(item: MediaItem): Insight =
        all[item.key]?.takeIf { it.stamp == item.stamp } ?: Insight(item.key, item.stamp)

    private fun keep(i: Insight) {
        all[i.id] = i
        try { db.save(i) } catch (e: Exception) { Log.w(TAG, "Can't save an insight", e) }
        touch()
    }

    /** Looks at everything not looked at yet. Returns when done; safe to cancel. */
    suspend fun scan() = oneAtATime.withLock { scanAll() }

    private class Plan(val places: List<MediaItem>, val pictures: List<MediaItem>, val look: Int, items: Int) {
        val left = (places.map { it.key } + pictures.map { it.key }).toHashSet().size
        /** Already looked at. */
        val before = items - left
    }

    /** What is still to look at, or null while nothing is turned on. */
    private suspend fun plan(): Plan? {
        loaded.first { it }
        val lib = repo.library.first { it.loaded }
        val want = wanted()
        if (want == 0) return null
        val vault = settings.hiddenAlbums; val hidden = settings.hiddenAssets
        val items = lib.all.filterNot { it.bucketId in vault || it.key in hidden }
        val look = want and Insight.PLACE.inv()
        val places = if (want and Insight.PLACE != 0) items.filter { known(it).done and Insight.PLACE == 0 } else emptyList()
        val pictures = if (look != 0) items.filter { known(it).done and look != look } else emptyList()
        return Plan(places, pictures, look, items.size)
    }

    private suspend fun scanAll() {
        if (settings.smartHold.isNotEmpty()) return
        loaded.first { it }
        val lib = repo.library.first { it.loaded }
        // Files that are gone. An empty library more likely means no access right now.
        if (lib.all.isNotEmpty()) {
            val gone = all.keys.filter { it !in lib.byId }
            if (gone.isNotEmpty()) {
                db.delete(gone)
                gone.forEach { all.remove(it); sorted.remove(it) }
            }
        }
        val plan = plan() ?: return
        val look = plan.look
        val total = plan.before + plan.left
        if (plan.left == 0) { _progress.value = ScanProgress(done = total, total = total); return }
        val slow = plan.pictures.mapTo(HashSet()) { it.key }
        var done = plan.before
        var pace = 0.0
        var timed = 0
        fun report(waiting: String? = null) {
            // The average so far says little until a few dozen are done.
            val minutes = if (timed < 25) -1 else (pace * (total - done) / 60_000).toInt()
            _progress.value = ScanProgress(waiting == null, done, total, waiting, minutes)
        }
        report()
        if (plan.left > LONG && onScreen) ScanService.start(context)

        // Places are quick to read, so the map fills up first.
        for ((n, item) in plan.places.withIndex()) {
            val at = readPlace(context, item)
            val i = known(item)
            keep(i.copy(done = i.done or Insight.PLACE, lat = at?.first ?: Double.NaN, lon = at?.second ?: Double.NaN))
            // Photos that still get the slower look are counted then.
            if (item.key !in slow) done++
            if (n % 20 == 0) report()
            if (!kotlin.coroutines.coroutineContext.isActive) throw CancellationException()
        }
        report()
        if (plan.pictures.isEmpty()) return
        val eyes = PhotoEyes(context)
        try {
            for (item in plan.pictures) {
                while (true) {
                    report(waitFor() ?: break)
                    delay(20_000)
                    if (waitFor() == null && total - done > LONG && onScreen) ScanService.start(context)
                }
                val began = System.nanoTime()
                val i = known(item)
                keep(eyes.look(item, i, look and i.done.inv()))
                done++
                // A short breath keeps the phone cool and the app smooth.
                delay(15)
                val took = (System.nanoTime() - began) / 1e6
                timed++
                pace += (took - pace) / minOf(timed, 200)
                report()
            }
        } finally {
            eyes.close()
        }
    }

    /** Why not to go on right now, or null. */
    private fun waitFor(): String? {
        if (charging()) return null
        if (settings.smartCharging) return "Waiting for the charger"
        val level = (context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (level in 1..14) "Battery low, waiting for the charger" else null
    }

    private fun placeOf(i: Insight): Place? {
        if (!i.hasPlace) return null
        val key = (Math.round(i.lat * 100) shl 32) xor (Math.round(i.lon * 100) and 0xFFFFFFFFL)
        return nearby[key] ?: placeNames.nearest(i.lat, i.lon)?.also { nearby[key] = it }
    }

    private suspend fun rebuild() {
        val lib = repo.library.first { it.loaded }
        val smart = settings.smartOn; val places = settings.smartPlace
        val insights = HashMap<String, Insight>()
        val cats = HashMap<String, Set<String>>()
        val members = HashMap<String, HashSet<String>>()
        val creative = HashSet<String>()
        val points = ArrayList<MapPoint>()
        val towns = HashMap<String, Place>()
        val vault = settings.hiddenAlbums; val off = settings.listHiddenAlbums; val hidden = settings.hiddenAssets
        val moments = ArrayList<Moment>(lib.all.size)
        for (item in lib.all) {
            if (item.bucketId in vault || item.bucketId in off || item.key in hidden) continue
            val i = if (smart || places) all[item.key]?.takeIf { it.stamp == item.stamp } else null
            var town: Place? = null
            if (i != null) {
                insights[item.key] = i
                if (places && i.hasPlace) {
                    points += MapPoint(item.key, Geo.x(i.lon), Geo.y(i.lat))
                    town = placeOf(i)
                    if (town != null) towns[item.key] = town
                }
                if (smart) {
                    val old = sorted[item.key]
                    val c = if (old?.first === i) old.second else categoriesOf(i, item.isScreenshot).also { sorted[item.key] = i to it }
                    if (c.isNotEmpty()) { cats[item.key] = c; for (k in c) members.getOrPut(k) { HashSet() } += item.key }
                    if (settings.creativePicks && creativeScore(i, c, item.isScreenshot, minOf(item.width, item.height)) >= CREATIVE_BAR) creative += item.key
                }
            }
            // Screenshots and downloads say nothing about where you were or what you did.
            if (item.takenMs > 0 && !item.isScreenshot) {
                moments += if (places && i != null && i.hasPlace) Moment(item.key, item.takenMs, i.lat, i.lon, town?.name, town?.country) else Moment(item.key, item.takenMs)
            }
        }
        val auto = if (settings.autoAlbums) AutoAlbums.build(moments) else emptyList()
        _index.value = SmartIndex(insights, cats, members, creative, auto, points, towns)
    }

    /** Space the notes take on the phone, in bytes. */
    fun size(): Long = listOf("insights.db", "insights.db-wal", "insights.db-journal").sumOf { context.getDatabasePath(it).length() }

    companion object {
        private const val TAG = "Insights"
        /** With more than this many to go, the look goes on in the background with a notification. */
        const val LONG = 40
    }
}
