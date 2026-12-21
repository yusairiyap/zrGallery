package com.zr.zr_gallery.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

/** One photo or video for building albums: when, and where if known. */
class Moment(val id: String, val timeMs: Long, val lat: Double = Double.NaN, val lon: Double = Double.NaN, val place: String? = null, val country: String? = null) {
    val located: Boolean get() = Geo.valid(lat, lon)
}

/** An album the app made up by itself. [kind] is trip, event or place. */
data class AutoAlbum(val id: String, val kind: String, val name: String, val ids: List<String>, val fromMs: Long, val toMs: Long)

/**
 * Builds albums from when and where pictures were taken.
 *
 * - Trips: a run of pictures far from home.
 * - Events: a day with far more pictures than usual.
 * - Places: every picture near one town.
 */
object AutoAlbums {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    const val AWAY_KM = 70.0

    /** The area with pictures on the most different days: home, or close enough to it. */
    fun home(all: List<Moment>, zone: ZoneId): Pair<Double, Double>? {
        val cells = all.filter { it.located }.groupBy { Math.round(it.lat * 4) to Math.round(it.lon * 4) }
        val best = cells.values.maxByOrNull { g -> g.map { day(it.timeMs, zone) }.toSet().size } ?: return null
        return best.map { it.lat }.average() to best.map { it.lon }.average()
    }

    private fun day(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Item ids in each album are newest first, like the rest of the app. */
    fun build(moments: List<Moment>, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): List<AutoAlbum> {
        val all = moments.filter { it.timeMs > 0 }.sortedBy { it.timeMs }
        if (all.isEmpty()) return emptyList()
        val trips = trips(all, zone, locale)
        val used = trips.flatMapTo(HashSet()) { it.ids }
        val events = events(all.filter { it.id !in used }, all, zone, locale)
        return trips.sortedByDescending { it.toMs } + events.sortedByDescending { it.toMs } + places(all)
    }

    fun trips(all: List<Moment>, zone: ZoneId, locale: Locale): List<AutoAlbum> {
        val (hLat, hLon) = home(all, zone) ?: return emptyList()
        val out = ArrayList<AutoAlbum>()
        var run = ArrayList<Moment>()
        var lastAway = 0L
        fun close() {
            // Pictures without a place after the last one far away may be from back home.
            val trip = run.filter { it.timeMs <= lastAway }
            run = ArrayList()
            if (trip.count { it.located } < 5 || trip.size < 8) return
            val from = trip.first(); val to = trip.last()
            out += AutoAlbum(
                "auto:trip:${day(from.timeMs, zone)}", "trip",
                "${placeTitle(trip) ?: "Trip"} · ${span(day(from.timeMs, zone), day(to.timeMs, zone), locale)}",
                trip.map { it.id }.asReversed(), from.timeMs, to.timeMs,
            )
        }
        for (m in all) {
            val away = if (m.located) Geo.km(hLat, hLon, m.lat, m.lon) > AWAY_KM else null
            if (run.isNotEmpty() && (away == false || m.timeMs - lastAway > 3 * DAY)) close()
            if (away == true) { run += m; lastAway = m.timeMs } else if (away == null && run.isNotEmpty()) run += m
        }
        if (run.isNotEmpty()) close()
        return out
    }

    /** "Langkawi", or "Kyoto and Osaka", or the country when there were many stops. */
    private fun placeTitle(trip: List<Moment>): String? {
        val named = trip.filter { it.place != null }
        if (named.isEmpty()) return null
        val towns = named.groupingBy { it.place!! }.eachCount().entries.sortedByDescending { it.value }
        if (towns[0].value >= named.size * 0.6) return towns[0].key
        val countries = named.groupingBy { it.country ?: "" }.eachCount()
        if (towns.size >= 4 && countries.size == 1 && countries.keys.first().isNotEmpty()) return countries.keys.first()
        return towns.take(2).joinToString(" and ") { it.key }
    }

    private fun events(free: List<Moment>, all: List<Moment>, zone: ZoneId, locale: Locale): List<AutoAlbum> {
        val perDay = all.groupingBy { day(it.timeMs, zone) }.eachCount().values.sorted()
        val usual = perDay[perDay.size / 2]
        val need = max(15, usual * 3)
        val out = ArrayList<AutoAlbum>()
        var run = ArrayList<Moment>()
        fun close() {
            val g = run
            run = ArrayList()
            if (g.size < need) return
            val d = day(g.first().timeMs, zone)
            val place = g.filter { it.place != null }.groupingBy { it.place!! }.eachCount().maxByOrNull { it.value }?.key
            out += AutoAlbum(
                "auto:event:${g.first().timeMs / HOUR}", "event",
                listOfNotNull(occasion(d) ?: weekday(d, locale), place).joinToString(" in ") + " · ${span(d, d, locale)}",
                g.map { it.id }.asReversed(), g.first().timeMs, g.last().timeMs,
            )
        }
        for (m in free) {
            if (run.isNotEmpty() && m.timeMs - run.last().timeMs > 6 * HOUR) close()
            run += m
        }
        close()
        return out
    }

    private fun places(all: List<Moment>): List<AutoAlbum> =
        all.filter { it.place != null }.groupBy { it.place!! to (it.country ?: "") }.filter { it.value.size >= 6 }
            .map { (k, g) ->
                AutoAlbum("auto:place:${k.first}|${k.second}", "place", k.first, g.map { it.id }.asReversed(), g.first().timeMs, g.last().timeMs)
            }.sortedByDescending { it.ids.size }

    private fun occasion(d: LocalDate): String? = when {
        d.monthValue == 12 && d.dayOfMonth in 24..25 -> "Christmas"
        d.monthValue == 12 && d.dayOfMonth == 31 -> "New Year's Eve"
        d.monthValue == 1 && d.dayOfMonth == 1 -> "New Year"
        d.monthValue == 2 && d.dayOfMonth == 14 -> "Valentine's Day"
        d.monthValue == 10 && d.dayOfMonth == 31 -> "Halloween"
        else -> null
    }

    private fun weekday(d: LocalDate, l: Locale) = d.dayOfWeek.getDisplayName(TextStyle.FULL, l)

    /** "12 Mar 2024", "12-15 Mar 2024" or "30 Mar - 2 Apr 2024". */
    fun span(a: LocalDate, b: LocalDate, l: Locale): String {
        fun mon(d: LocalDate) = d.month.getDisplayName(TextStyle.SHORT, l)
        return when {
            a == b -> "${a.dayOfMonth} ${mon(a)} ${a.year}"
            a.year == b.year && a.month == b.month -> "${a.dayOfMonth}–${b.dayOfMonth} ${mon(b)} ${b.year}"
            a.year == b.year -> "${a.dayOfMonth} ${mon(a)} – ${b.dayOfMonth} ${mon(b)} ${b.year}"
            else -> "${a.dayOfMonth} ${mon(a)} ${a.year} – ${b.dayOfMonth} ${mon(b)} ${b.year}"
        }
    }
}
