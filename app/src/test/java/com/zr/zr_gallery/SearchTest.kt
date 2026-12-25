package com.zr.zr_gallery

import com.zr.zr_gallery.model.SearchDoc
import com.zr.zr_gallery.model.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SearchTest {
    private val now = LocalDate.of(2024, 6, 12) // A Wednesday.

    private val car = SearchDoc("car", LocalDateTime.of(2023, 3, 12, 14, 0), "img_1.jpg", "camera",
        categories = setOf("vehicles"), labels = mapOf("car" to 0.9f, "bumper" to 0.7f), place = "kuala lumpur", country = "malaysia", colours = 1)
    private val beach = SearchDoc("beach", LocalDateTime.of(2024, 5, 4, 18, 30), "vid_2.mp4", "camera", isVideo = true, durationMs = 90_000, size = 80L shl 20,
        categories = setOf("beach", "people"), labels = mapOf("beach" to 0.95f), place = "langkawi", country = "malaysia")
    private val receipt = SearchDoc("receipt", LocalDateTime.of(2024, 6, 11, 9, 0), "scan.png", "documents",
        categories = setOf("documents", "receipts", "text"), text = "kedai kopi total rm 12.50 cash")
    private val dog = SearchDoc("dog", LocalDateTime.of(2022, 12, 25, 10, 0), "dog.gif", "download", isGif = true, isFavorite = true,
        categories = setOf("pets"), labels = mapOf("dog" to 0.8f))
    private val cat = SearchDoc("cat", LocalDateTime.of(2022, 12, 26, 10, 0), "x.jpg", "camera", categories = setOf("pets"), labels = mapOf("cat" to 0.8f))
    private val all = listOf(car, beach, receipt, dog, cat)

    private fun find(q: String): List<String> {
        val query = SearchQuery.parse(q, now, setOf("langkawi", "malaysia", "kuala lumpur", "bumper"))
        return all.map { it.id to query.score(it) }.filter { it.second > 0f }.sortedByDescending { it.second }.map { it.first }
    }

    @Test fun findsThingsAndTheirOtherNames() {
        assertEquals(listOf("car"), find("cars"))
        assertEquals(listOf("car"), find("vehicle"))
        assertEquals(listOf("beach"), find("beaches"))
        assertEquals(setOf("dog", "cat"), find("pets").toSet())
    }

    @Test fun aNarrowWordDoesNotBringTheWholeGroup() = assertEquals(listOf("dog"), find("dog"))

    @Test fun placesAndCountries() {
        assertEquals(listOf("beach"), find("langkawi"))
        assertEquals(setOf("car", "beach"), find("in malaysia").toSet())
        assertEquals(listOf("car"), find("kuala lumpur"))
    }

    @Test fun dates() {
        assertEquals(listOf("car"), find("2023"))
        assertEquals(listOf("car"), find("march 2023"))
        assertEquals(listOf("car"), find("12 march"))
        assertEquals(listOf("receipt"), find("yesterday"))
        assertEquals(listOf("receipt"), find("this week"))
        assertEquals(listOf("beach"), find("last month"))
        assertEquals(setOf("dog", "cat"), find("december 2022").toSet())
        assertEquals(listOf("beach"), find("evening"))
    }

    @Test fun manyPartsAtOnce() {
        assertEquals(listOf("beach"), find("beach in langkawi 2024 video"))
        assertEquals(emptyList<String>(), find("beach in langkawi 2023"))
        assertEquals(setOf("car", "beach"), find("car or beach").toSet())
        assertEquals(listOf("cat"), find("pets -dog"))
    }

    @Test fun kindsColoursAndSizes() {
        assertEquals(listOf("beach"), find("videos"))
        assertEquals(listOf("dog"), find("favourite gif"))
        assertEquals(listOf("car"), find("red car"))
        assertEquals(listOf("beach"), find(">50mb"))
        assertEquals(listOf("beach"), find(">1min"))
    }

    @Test fun wordsInsidePictures() {
        assertEquals(listOf("receipt"), find("kopi"))
        assertEquals(listOf("receipt"), find("\"total rm 12.50\""))
    }

    @Test fun typingSlips() {
        assertEquals(listOf("beach"), find("baech"))
        val q = SearchQuery.parse("vehcile", now)
        assertEquals(listOf("vehicle?"), q.understood)
        assertTrue(SearchQuery.oneOff("flower", "flowr"))
        assertFalse(SearchQuery.oneOff("flower", "tower"))
    }

    @Test fun halfTypedInputNeverBreaks() {
        for (s in listOf("", " ", "-", "\"", "-\"", "or", " or ", "|", "last", ">", "2023-13", "2023-02-31", "31", "-in", "()[]*")) {
            SearchQuery.parse(s, now).let { q -> all.forEach { q.score(it) }; q.understood }
        }
        assertTrue(SearchQuery.parse("  ", now).isEmpty)
    }
}
