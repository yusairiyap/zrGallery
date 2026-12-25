package com.zr.zr_gallery.model

import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Places on the globe, and the flat map they are drawn on. */
object Geo {
    /** Kilometres between two points. */
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = PI / 180
        val a = sin((lat2 - lat1) * r / 2); val b = sin((lon2 - lon1) * r / 2)
        val h = a * a + cos(lat1 * r) * cos(lat2 * r) * b * b
        return 2 * 6371.0 * asin(min(1.0, sqrt(h)))
    }

    /** Longitude to 0..1 across the web map. */
    fun x(lon: Double) = (lon + 180) / 360

    /** Latitude to 0..1 down the web map (Mercator, cut at 85 degrees). */
    fun y(lat: Double): Double {
        val l = lat.coerceIn(-85.05, 85.05) * PI / 180
        return (1 - ln(tan(l) + 1 / cos(l)) / PI) / 2
    }

    fun lon(x: Double) = x * 360 - 180
    fun lat(y: Double) = (2 * atan(exp((1 - 2 * y) * PI)) - PI / 2) * 180 / PI

    /** False for missing or made-up places: cameras write 0,0 when they don't know. */
    fun valid(lat: Double, lon: Double) =
        !lat.isNaN() && !lon.isNaN() && lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)

    /** Reads the "+03.1390+101.6869/" text that phones write into videos. */
    fun parseIso6709(s: String?): Pair<Double, Double>? {
        val m = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""").find(s?.trim() ?: return null) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (valid(lat, lon)) lat to lon else null
    }
}

/** A town or city near a photo. */
data class Place(val name: String, val country: String, val lat: Double, val lon: Double, val km: Double, val index: Int)

/**
 * Towns and cities of 5,000 people or more, read from the app itself, so
 * naming a place never needs the internet (GeoNames, CC BY 4.0).
 */
class PlaceNames(input: InputStream) {
    val lat: IntArray
    val lon: IntArray
    val people: IntArray
    val names: Array<String>
    private val country: ShortArray
    private val countries: Array<String>
    /** Places by whole-degree square. */
    private val cells = HashMap<Int, IntArray>()

    init {
        DataInputStream(GZIPInputStream(input).buffered(1 shl 16)).use { d ->
            countries = Array(d.readInt()) { d.readUTF(); d.readUTF() }
            val n = d.readInt()
            lat = IntArray(n) { d.readInt() }
            lon = IntArray(n) { d.readInt() }
            people = IntArray(n) { d.readInt() }
            country = ShortArray(n) { d.readShort() }
            names = Array(n) { d.readUTF() }
        }
        val tmp = HashMap<Int, ArrayList<Int>>()
        for (i in lat.indices) tmp.getOrPut(cell(floor(lat[i] / 1e4).toInt(), floor(lon[i] / 1e4).toInt())) { ArrayList() } += i
        for ((k, v) in tmp) cells[k] = v.toIntArray()
    }

    private fun cell(la: Int, lo: Int) = (la + 90) * 360 + Math.floorMod(lo + 180, 360)
    fun countryOf(i: Int) = countries[country[i].toInt()]
    val countryNames: List<String> get() = countries.toList()

    /** The nearest town within [maxKm], or null in the middle of nowhere. */
    fun nearest(la: Double, lo: Double, maxKm: Double = 120.0): Place? {
        val a = floor(la).toInt(); val b = floor(lo).toInt()
        // A degree of longitude shrinks towards the poles, so look further sideways there.
        val rows = (maxKm / 111).toInt() + 1
        val cols = min(180, (maxKm / (111 * max(0.05, cos(la * PI / 180)))).toInt() + 1)
        var best = -1; var bestKm = maxKm
        for (ring in 0..max(rows, cols)) {
            for (i in -min(ring, rows)..min(ring, rows)) for (j in -min(ring, cols)..min(ring, cols)) {
                if (max(kotlin.math.abs(i), kotlin.math.abs(j)) != ring || a + i !in -90..89) continue
                for (p in cells[cell(a + i, b + j)] ?: continue) {
                    val d = Geo.km(la, lo, lat[p] / 1e4, lon[p] / 1e4)
                    if (d < bestKm) { bestKm = d; best = p }
                }
            }
            // Nothing further out can be closer than the inner rings already searched.
            if (best >= 0 && ring >= 1 && bestKm < ring * 111 * max(0.05, cos(la * PI / 180))) break
        }
        return if (best < 0) null else Place(names[best], countryOf(best), lat[best] / 1e4, lon[best] / 1e4, bestKm, best)
    }
}

/** Coastlines and borders as flat-map lines, each x,y pair 0..1 (Natural Earth, public domain). */
class WorldShapes(input: InputStream) {
    val land: List<FloatArray>
    val borders: List<FloatArray>

    init {
        DataInputStream(GZIPInputStream(input).buffered(1 shl 16)).use { d ->
            fun group() = List(d.readInt()) {
                val n = d.readInt()
                FloatArray(n * 2).also { a ->
                    for (i in 0 until n) {
                        a[2 * i] = Geo.x(d.readShort() / 32767.0 * 180).toFloat()
                        a[2 * i + 1] = Geo.y(d.readShort() / 32767.0 * 90).toFloat()
                    }
                }
            }
            land = group()
            borders = group()
        }
    }
}

/** A photo on the flat map. */
class MapPoint(val id: String, val x: Double, val y: Double)

/** Photos that sit close together at the current zoom. */
class MapCluster(val x: Double, val y: Double, val ids: List<String>)

/**
 * Groups [points] (newest first) into squares of [cell] map units, so each
 * group shows one thumbnail with a count. Groups that end up closer than a
 * square apart are joined.
 */
fun clusterPoints(points: List<MapPoint>, cell: Double): List<MapCluster> {
    class Acc(var x: Double, var y: Double, val ids: ArrayList<String>)
    val grid = LinkedHashMap<Long, Acc>()
    for (p in points) {
        val k = (floor(p.x / cell).toLong() shl 32) xor (floor(p.y / cell).toLong() and 0xFFFFFFFFL)
        val a = grid.getOrPut(k) { Acc(0.0, 0.0, ArrayList()) }
        a.x += p.x; a.y += p.y; a.ids += p.id
    }
    val out = ArrayList<Acc>()
    for (a in grid.values.sortedByDescending { it.ids.size }) {
        val cx = a.x / a.ids.size; val cy = a.y / a.ids.size
        val near = out.firstOrNull { kotlin.math.abs(it.x - cx) < cell * 0.8 && kotlin.math.abs(it.y - cy) < cell * 0.8 }
        if (near != null) near.ids += a.ids else out += Acc(cx, cy, a.ids)
    }
    return out.map { MapCluster(it.x, it.y, it.ids) }
}

/** Heat colours: clear, blue, green, yellow, red. [v] is 0..1; returns premultiplied-free ARGB. */
fun heatColor(v: Float): Int {
    if (v <= 0.02f) return 0
    val stops = floatArrayOf(0f, 0.3f, 0.55f, 0.78f, 1f)
    val cols = intArrayOf(0x3B4CC0, 0x2EC4F1, 0x3DDC84, 0xFFD93D, 0xFF3B30)
    val x = v.coerceAtMost(1f)
    var i = 0
    while (i < 3 && x > stops[i + 1]) i++
    val t = (x - stops[i]) / (stops[i + 1] - stops[i])
    fun mix(s: Int): Int { val a = (cols[i] shr s) and 255; val b = (cols[i + 1] shr s) and 255; return (a + (b - a) * t).toInt() }
    val alpha = (min(1f, x * 2.2f) * 190).toInt()
    return (alpha shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/**
 * A heat picture [w] x [h]: every (x, y) pair in [at] adds a soft round
 * spot of [radius] pixels. Busy places are flattened a little so one
 * crowded spot doesn't hide the rest.
 */
fun heatMap(at: FloatArray, w: Int, h: Int, radius: Int): IntArray {
    val sum = FloatArray(w * h)
    val r2 = (radius * radius).toFloat()
    for (i in 0 until at.size / 2) {
        val cx = at[2 * i]; val cy = at[2 * i + 1]
        for (y in max(0, (cy - radius).toInt())..min(h - 1, (cy + radius).toInt())) {
            for (x in max(0, (cx - radius).toInt())..min(w - 1, (cx + radius).toInt())) {
                val d = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / r2
                if (d < 1f) sum[y * w + x] += (1 - d) * (1 - d)
            }
        }
    }
    val top = ln(1f + (sum.maxOrNull() ?: 0f))
    // One lone photo should glow, not look like a hot spot.
    val scale = 1f / max(top, ln(1f + 6f))
    return IntArray(w * h) { heatColor(if (sum[it] <= 0f) 0f else max(ln(1f + sum[it]) * scale, min(sum[it], 1f) * 0.28f)) }
}
