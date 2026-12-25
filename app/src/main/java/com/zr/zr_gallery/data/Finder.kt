package com.zr.zr_gallery.data

import com.zr.zr_gallery.model.SearchDoc
import com.zr.zr_gallery.model.SearchQuery
import com.zr.zr_gallery.model.categoryById
import com.zr.zr_gallery.model.localTime
import com.zr.zr_gallery.model.likeness

/**
 * Searches the library in memory. Names, folders and dates always work;
 * things, words and places join in once the smart index knows them.
 */
object Finder {
    private class Prepared(val lib: Library, val index: SmartIndex, val settingsKey: Any, val docs: List<SearchDoc>, val vocabulary: Set<String>)

    @Volatile private var ready: Prepared? = null
    private val answers = LinkedHashMap<String, Set<String>>()
    private var answersFor: Prepared? = null

    private fun prepare(lib: Library, index: SmartIndex, s: AppSettings): Prepared {
        val key = listOf(s.favorites, s.hiddenAlbums, s.listHiddenAlbums, s.hiddenAssets)
        ready?.let { if (it.lib === lib && it.index === index && it.settingsKey == key) return it }
        val docs = ArrayList<SearchDoc>(lib.all.size)
        val words = HashSet<String>()
        for (item in AlbumSource.visible(lib, s)) {
            if (item.key in s.hiddenAssets) continue
            val i = index.insights[item.key]
            val town = index.places[item.key]
            val place = town?.name?.lowercase().orEmpty(); val country = town?.country?.lowercase().orEmpty()
            if (place.isNotEmpty()) words += place
            if (country.isNotEmpty()) words += country
            if (i != null) words += i.labels.keys
            docs += SearchDoc(
                id = item.key, time = localTime(item.dateMs), name = item.name.lowercase(), folder = item.bucketName.lowercase(),
                isVideo = item.isVideo, isGif = item.isGif, isScreenshot = item.isScreenshot, isFavorite = item.key in s.favorites,
                size = item.size, durationMs = item.durationMs, categories = index.categories[item.key].orEmpty(),
                labels = i?.labels.orEmpty(), text = i?.text?.lowercase().orEmpty(), place = place, country = country,
                colours = i?.colours ?: 0, faces = i?.faces ?: 0,
            )
        }
        return Prepared(lib, index, key, docs, words).also { ready = it }
    }

    class Found(val items: List<MediaItem>, val understood: List<String>)

    /** Best matches first; equally good ones newest first. */
    fun find(query: String, lib: Library, index: SmartIndex, s: AppSettings): Found {
        val p = prepare(lib, index, s)
        val q = SearchQuery.parse(query, vocabulary = p.vocabulary)
        if (q.isEmpty) return Found(emptyList(), emptyList())
        // Scores in steps, so a tiny difference in a label's certainty doesn't shuffle the dates.
        val hits = p.docs.mapNotNull { d -> q.score(d).let { if (it > 0f) d to (it * 2).toInt() else null } }
        return Found(hits.sortedByDescending { it.second }.mapNotNull { lib.item(it.first.id) }, q.understood)
    }

    /** The items of a search kept as an album, newest first. */
    @Synchronized
    fun ids(query: String, lib: Library, index: SmartIndex, s: AppSettings): Set<String> {
        val p = prepare(lib, index, s)
        if (answersFor !== p) { answers.clear(); answersFor = p }
        // "last week" means something else tomorrow.
        return answers.getOrPut("${java.time.LocalDate.now()}|$query") {
            val q = SearchQuery.parse(query, vocabulary = p.vocabulary)
            if (q.isEmpty) emptySet() else p.docs.filter { q.score(it) > 0f }.mapTo(HashSet()) { it.id }
        }
    }

    /** Ways to finish the last word of [typed]: categories, places and things that are really in the library. */
    fun suggestions(typed: String, lib: Library, index: SmartIndex, s: AppSettings): List<String> {
        val last = typed.substringAfterLast(' ').lowercase().removePrefix("-")
        if (last.length < 2) return emptyList()
        val start = typed.dropLast(typed.substringAfterLast(' ').length) + if (typed.substringAfterLast(' ').startsWith("-")) "-" else ""
        val p = prepare(lib, index, s)
        val groups = index.members.entries.sortedByDescending { it.value.size }.mapNotNull { categoryById(it.key) }
            .flatMap { c -> c.also.filter { it.startsWith(last) }.take(1) }
        val rest = p.vocabulary.filter { it.startsWith(last) }.sortedBy { it.length }
        return (groups + rest).distinct().filter { it != last }.take(8).map { start + it }
    }

    /** Pictures most like [item], best first. */
    fun like(item: MediaItem, lib: Library, index: SmartIndex, s: AppSettings, count: Int = 60): List<MediaItem> {
        val me = index.insights[item.key] ?: return emptyList()
        return AlbumSource.visible(lib, s).asSequence()
            .filter { it.key != item.key && it.key !in s.hiddenAssets }
            .mapNotNull { o -> index.insights[o.key]?.let { o to likeness(me, it) } }
            .filter { it.second >= 0.42f }
            .sortedByDescending { it.second }.take(count).map { it.first }.toList()
    }
}
