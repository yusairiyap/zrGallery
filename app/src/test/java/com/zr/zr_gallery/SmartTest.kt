package com.zr.zr_gallery

import com.zr.zr_gallery.model.AutoAlbums
import com.zr.zr_gallery.model.Documents
import com.zr.zr_gallery.model.Geo
import com.zr.zr_gallery.model.Insight
import com.zr.zr_gallery.model.Look
import com.zr.zr_gallery.model.MapPoint
import com.zr.zr_gallery.model.Moment
import com.zr.zr_gallery.model.PlaceNames
import com.zr.zr_gallery.model.Shot
import com.zr.zr_gallery.model.WorldShapes
import com.zr.zr_gallery.model.CREATIVE_BAR
import com.zr.zr_gallery.model.categoriesOf
import com.zr.zr_gallery.model.clusterPoints
import com.zr.zr_gallery.model.creativeScore
import com.zr.zr_gallery.model.heatMap
import com.zr.zr_gallery.model.similarGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.Random

class SmartTest {
    private fun asset(name: String) = listOf("src/main/assets/map/$name", "app/src/main/assets/map/$name").map(::File).first { it.exists() }.inputStream()
    private val places by lazy { PlaceNames(asset("places.bin")) }
    private fun ms(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    // Where ---------------------------------------------------------------------------------------

    @Test fun mapMathsGoesThereAndBack() {
        assertEquals(3.139, Geo.lat(Geo.y(3.139)), 1e-9)
        assertEquals(101.6869, Geo.lon(Geo.x(101.6869)), 1e-9)
        assertEquals(0.5, Geo.y(0.0), 1e-9)
        assertEquals(309.0, Geo.km(3.139, 101.6869, 1.3521, 103.8198), 10.0)
    }

    @Test fun readsVideoLocationText() {
        assertEquals(3.139 to 101.6869, Geo.parseIso6709("+03.1390+101.6869/"))
        assertEquals(-33.8688 to 151.2093, Geo.parseIso6709("-33.8688+151.2093+012.3/"))
        assertNull(Geo.parseIso6709("+00.0000+000.0000/"))
        assertNull(Geo.parseIso6709("nonsense"))
    }

    @Test fun namesPlacesOffline() {
        assertEquals("Tokyo" to "Japan", places.nearest(35.6895, 139.6917)!!.let { it.name to it.country })
        assertEquals("Malaysia", places.nearest(6.33, 99.73)!!.country)
        // Both sides of the date line and close to the pole must not break.
        places.nearest(-16.8, 179.99); places.nearest(-16.8, -179.99); places.nearest(78.2, 15.6)
        assertNull(places.nearest(-45.0, -120.0))
    }

    @Test fun nearestPlaceIsReallyTheNearest() {
        val r = Random(4)
        repeat(60) {
            val la = r.nextDouble() * 130 - 60; val lo = r.nextDouble() * 360 - 180
            var best = 120.0
            for (i in places.lat.indices) best = minOf(best, Geo.km(la, lo, places.lat[i] / 1e4, places.lon[i] / 1e4))
            assertEquals(best, places.nearest(la, lo)?.km ?: 120.0, 1e-6)
        }
    }

    @Test fun worldMapLoads() {
        val w = WorldShapes(asset("world.bin"))
        assertTrue(w.land.size > 1000 && w.borders.size > 200)
        assertTrue(w.land.all { a -> a.all { it in 0f..1f } })
    }

    @Test fun clustersKeepEveryPhotoOnce() {
        val r = Random(1)
        val pts = List(500) { MapPoint("$it", r.nextDouble(), r.nextDouble()) }
        val c = clusterPoints(pts, 0.1)
        assertEquals(500, c.flatMap { it.ids }.toSet().size)
        assertEquals(500, c.sumOf { it.ids.size })
        assertTrue(c.size < 130)
    }

    @Test fun heatIsHottestWhereMostPhotosAre() {
        val at = floatArrayOf(20f, 20f) + FloatArray(80) { 70f }
        val px = heatMap(at, 100, 100, 12)
        assertEquals(0, px[5 * 100 + 95])
        assertTrue((px[70 * 100 + 70] ushr 24) > (px[20 * 100 + 20] ushr 24))
        assertTrue(px[20 * 100 + 20] ushr 24 > 0)
    }

    // Albums --------------------------------------------------------------------------------------

    private fun library(): List<Moment> {
        val out = ArrayList<Moment>()
        // Two pictures a day at home for four months.
        for (k in 0 until 120) for (j in 0..1) out += Moment("h$k-$j", ms(2024, 1, 1, 9 + j * 4) + k * 86_400_000L, 3.14, 101.69, "Kuala Lumpur", "Malaysia")
        // Three days in Langkawi, some without a place.
        for (d in 5..7) for (j in 0 until 6) out += Moment("t$d-$j", ms(2024, 3, d, 10 + j), if (j == 3) Double.NaN else 6.35, if (j == 3) Double.NaN else 99.8, if (j == 3) null else "Kuah", "Malaysia")
        // A big day at home.
        for (j in 0 until 30) out += Moment("e$j", ms(2024, 4, 13, 18, j), 3.14, 101.69, "Kuala Lumpur", "Malaysia")
        // The home pictures "taken" while away would be odd, so drop those days.
        return out.filterNot { it.id.startsWith("h") && it.timeMs in ms(2024, 3, 5, 0)..ms(2024, 3, 8, 0) }
    }

    @Test fun makesTripsEventsAndPlaces() {
        val a = AutoAlbums.build(library().shuffled(Random(3)), ZoneOffset.UTC, Locale.ENGLISH)
        val trip = a.single { it.kind == "trip" }
        assertEquals("Kuah · 5–7 Mar 2024", trip.name)
        assertEquals(18, trip.ids.size)
        assertEquals("t7-5", trip.ids.first())
        val event = a.single { it.kind == "event" }
        assertEquals("Saturday in Kuala Lumpur · 13 Apr 2024", event.name)
        assertEquals(setOf("Kuala Lumpur", "Kuah"), a.filter { it.kind == "place" }.map { it.name }.toSet())
        assertEquals(a.size, a.map { it.id }.toSet().size)
    }

    @Test fun noPlacesMeansNoTrips() {
        assertTrue(AutoAlbums.build(emptyList()).isEmpty())
        val a = AutoAlbums.build(List(40) { Moment("$it", ms(2024, 1, 1, 8) + it * 86_400_000L) }, ZoneOffset.UTC, Locale.ENGLISH)
        assertTrue(a.isEmpty())
    }

    // Kinds ---------------------------------------------------------------------------------------

    @Test fun tellsPaperApart() {
        val receipt = "KEDAI MAKAN ALI\nNasi lemak 6.50\nTeh tarik 2.20\nSubtotal 8.70\nTax 0.52\nTotal RM 9.22\nCash 10.00"
        assertEquals("receipts", Documents.kind(receipt, emptyMap(), false))
        assertEquals("ids", Documents.kind("PASSPORT Malaysia Surname TAN Nationality MALAYSIAN Date of birth 01 JAN 1990", emptyMap(), false))
        assertEquals("documents", Documents.kind("lorem ipsum dolor ".repeat(25), emptyMap(), false))
        assertNull(Documents.kind("lorem ipsum dolor ".repeat(25), emptyMap(), true))
        assertNull(Documents.kind("STOP", emptyMap(), false))
        // "change" and "total" inside other words don't make a receipt.
        assertNull(Documents.kind("exchanged totally different idea 12.50 13.50", emptyMap(), false))
    }

    @Test fun sortsByLabelsAndFaces() {
        val i = Insight("1", 1, done = 31, labels = mapOf("car" to 0.8f, "sky" to 0.55f), faces = 4, faceShare = 0.02f, sharp = 0.5f, bright = 0.5f)
        assertEquals(setOf("vehicles", "people", "groups"), categoriesOf(i, false))
        assertEquals(setOf("vehicles"), categoriesOf(i, true))
    }

    @Test fun creativePicksLikeCrispColourfulPhotos() {
        val good = Insight("1", 1, done = 31, labels = mapOf("beach" to 0.9f, "sunset" to 0.9f), sharp = 0.8f, colourful = 0.6f, bright = 0.5f)
        val dull = good.copy(sharp = 0.1f, colourful = 0.05f, bright = 0.1f, labels = emptyMap())
        assertTrue(creativeScore(good, categoriesOf(good, false), false, 3000) >= CREATIVE_BAR)
        assertTrue(creativeScore(dull, categoriesOf(dull, false), false, 3000) < CREATIVE_BAR)
        assertEquals(0f, creativeScore(good, categoriesOf(good, true), true, 3000), 0f)
    }

    // Look ----------------------------------------------------------------------------------------

    private fun picture(seed: Int, w: Int = 96, h: Int = 96): IntArray {
        val r = Random(seed.toLong())
        val blobs = List(7) { floatArrayOf(r.nextFloat() * w, r.nextFloat() * h, 10 + r.nextFloat() * 25, r.nextInt(0xFFFFFF).toFloat()) }
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val b = blobs.lastOrNull { Math.hypot((x - it[0]).toDouble(), (y - it[1]).toDouble()) < it[2] }
            (255 shl 24) or (b?.get(3)?.toInt() ?: (x * 2 shl 8))
        }
    }

    @Test fun sameLookSurvivesSmallChanges() {
        val a = picture(1)
        val brighter = IntArray(a.size) { val c = a[it]; val up = { s: Int -> (((c shr s) and 255) + 12).coerceAtMost(255) shl s }; (255 shl 24) or up(16) or up(8) or up(0) }
        val h = Look.of(a, 96, 96).hash
        assertTrue(Look.distance(h, Look.of(brighter, 96, 96).hash) <= 6)
        assertTrue(Look.distance(h, Look.of(picture(2), 96, 96).hash) > 12)
    }

    @Test fun blurLowersSharpness() {
        val a = picture(3)
        val soft = a.copyOf()
        repeat(6) { for (i in 97 until soft.size - 97) { val m = { s: Int -> (listOf(i - 1, i, i + 1, i - 96, i + 96).sumOf { (soft[it] shr s) and 255 } / 5) shl s }; soft[i] = (255 shl 24) or m(16) or m(8) or m(0) } }
        assertTrue(Look.of(soft, 96, 96).sharp < Look.of(a, 96, 96).sharp * 0.7f)
    }

    @Test fun groupsBurstsAndCopiesOnly() {
        val h = 0x0F0F33CC55AA0FF0L
        val shots = listOf(
            Shot("a", 1000, h, 0.3f, 10, 5), Shot("b", 2000, h xor 3, 0.9f, 10, 5), // a burst
            Shot("c", 9_000_000_000, h xor 5, 0.5f, 10, 5), // alike but years apart
            Shot("d", 5000, h.inv(), 0.5f, 10, 5),
            Shot("e", 7_000_000_000, h.inv(), 0.5f, 20, 5), // an exact copy
            Shot("f", 1000, 0, 0.5f, 10, 5), Shot("g", 1500, 0, 0.5f, 10, 5), // blank pictures
        )
        val g = similarGroups(shots).map { s -> s.map { it.id } }.toSet()
        assertEquals(setOf(listOf("b", "a"), listOf("e", "d")), g)
        assertFalse(Look.telling(0))
    }
}
