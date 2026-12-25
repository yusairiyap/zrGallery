package com.zr.zr_gallery.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Everything searchable about one photo or video. Texts are lower case. */
class SearchDoc(
    val id: String,
    val time: LocalDateTime,
    val name: String,
    val folder: String,
    val isVideo: Boolean = false,
    val isGif: Boolean = false,
    val isScreenshot: Boolean = false,
    val isFavorite: Boolean = false,
    val size: Long = 0,
    val durationMs: Long = 0,
    val categories: Set<String> = emptySet(),
    val labels: Map<String, Float> = emptyMap(),
    val text: String = "",
    val place: String = "",
    val country: String = "",
    val colours: Int = 0,
    val faces: Int = 0,
)

/**
 * A search like "beach langkawi 2023 video -selfie", understood in parts:
 * things, places, dates, kinds, colours, sizes, words in quotes, "or"
 * between choices and a minus to leave things out.
 */
class SearchQuery private constructor(private val choices: List<Part>) {
    private class Word(val text: String, val category: Set<String>, val labels: Set<String>, val phrase: Boolean)
    private class Rule(val not: Boolean, val label: String, val score: (SearchDoc) -> Float)
    private class Part(val rules: List<Rule>)

    val isEmpty: Boolean get() = choices.all { it.rules.isEmpty() }

    /** Short names of what was understood, for chips under the search box. */
    val understood: List<String> get() = choices.flatMap { p -> p.rules.map { (if (it.not) "not " else "") + it.label } }.distinct()

    /** 0 when [d] doesn't match, else higher for a better match. */
    fun score(d: SearchDoc): Float = choices.maxOf { p ->
        var total = 1f
        for (r in p.rules) {
            val s = r.score(d)
            if (r.not) { if (s > 0f) return@maxOf 0f } else { if (s <= 0f) return@maxOf 0f; total += s }
        }
        if (p.rules.isEmpty()) 0f else total
    }

    companion object {
        private val skip = setOf("in", "at", "of", "with", "the", "my", "from", "on", "and", "a", "an", "near", "taken", "all", "me", "show", "find", "during", "for", "to", "by")
        private val months: Map<String, Int> = buildMap {
            for (m in Month.entries) {
                put(m.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase(), m.value)
                put(m.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase().trimEnd('.'), m.value)
            }
            put("sept", 9)
        }
        private val days: Map<String, DayOfWeek> = DayOfWeek.entries.associateBy { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() }

        /** "flowers" -> "flower", "cities" -> "city", "beaches" -> "beach". */
        fun stem(w: String): String = when {
            w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
            w.length > 4 && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes")) -> w.dropLast(2)
            w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") -> w.dropLast(1)
            else -> w
        }

        /** True when one letter was missed, added, changed or swapped. */
        fun oneOff(a: String, b: String): Boolean {
            if (a == b) return true
            if (kotlin.math.abs(a.length - b.length) > 1) return false
            var i = 0
            while (i < a.length && i < b.length && a[i] == b[i]) i++
            var x = a.length; var y = b.length
            while (x > i && y > i && a[x - 1] == b[y - 1]) { x--; y-- }
            if (x - i <= 1 && y - i <= 1) return true
            return a.length == b.length && x - i == 2 && a[i] == b[i + 1] && a[i + 1] == b[i]
        }

        /** Words an unknown word may be a typing slip of. */
        private val known: Set<String> by lazy { categories.flatMapTo(HashSet()) { it.also + it.labels }.filterTo(HashSet()) { ' ' !in it } }

        /**
         * [vocabulary] is every label and place in the library, so a real
         * word is never "corrected" to something else.
         */
        fun parse(input: String, now: LocalDate = LocalDate.now(), vocabulary: Set<String> = emptySet()): SearchQuery {
            val parts = input.trim().split(Regex("""\s+or\s+|\s*\|\s*""", RegexOption.IGNORE_CASE)).filter { it.isNotBlank() }
            return SearchQuery(parts.map { Part(rules(it, now, vocabulary)) }.ifEmpty { listOf(Part(emptyList())) })
        }

        private fun rules(input: String, now: LocalDate, vocabulary: Set<String>): List<Rule> {
            val out = ArrayList<Rule>()
            val tokens = Regex("""-?"[^"]*"?|\S+""").findAll(input.lowercase()).map { it.value.trimEnd(',', ';', '?', '!') }.filter { it.isNotEmpty() && it != "-" }.toList()
            var i = 0
            while (i < tokens.size) {
                var t = tokens[i]
                val not = t.length > 1 && t[0] == '-'
                if (not) t = t.substring(1)
                if (t.startsWith("\"")) {
                    val p = t.trim('"').trim()
                    if (p.isNotEmpty()) out += Rule(not, "\"$p\"") { d -> if (d.text.contains(p) || d.name.contains(p) || d.folder.contains(p)) 3f else 0f }
                    i++; continue
                }
                fun at(k: Int) = tokens.getOrNull(i + k)?.takeIf { !it.startsWith("\"") && !it.startsWith("-") }

                val date = date(t, at(1), at(2), now)
                if (date != null) {
                    val (used, name, test) = date
                    out += Rule(not, name) { d -> if (test(d.time)) 1f else 0f }
                    i += used; continue
                }
                val measure = measure(t)
                if (measure != null) { out += Rule(not, t) { d -> if (measure(d)) 1f else 0f }; i++; continue }

                // Two-word names of things come before single words ("living room").
                val two = at(1)?.let { "$t $it" }
                if (two != null) {
                    val two1 = stem(two)
                    val known2 = categories.any { two in it.also || two1 in it.also || two in it.labels || two1 in it.labels } || two in vocabulary
                    if (known2) { out += word(two, not, vocabulary); i += 2; continue }
                }
                if (t in skip && tokens.size > 1) { i++; continue }
                out += kind(t, not) ?: word(t, not, vocabulary)
                i++
            }
            return out
        }

        private fun kind(t: String, not: Boolean): Rule? {
            val s = stem(t)
            val test: (SearchDoc) -> Boolean = when (s) {
                "photo", "picture", "image", "pic" -> { d -> !d.isVideo }
                "video", "movie", "clip" -> { d -> d.isVideo }
                "gif" -> { d -> d.isGif }
                "screenshot" -> { d -> d.isScreenshot }
                "favourite", "favorite", "liked" -> { d -> d.isFavorite }
                else -> {
                    val c = colourNames.indexOf(if (s == "gray") "grey" else s)
                    // "orange" and "rose" are also things, so a label match counts as well.
                    if (c >= 0) return Rule(not, s) { d -> if (d.colours and (1 shl c) != 0) 1f else if (wordHit(d.labels, s) > 0f) 1.5f else 0f }
                    return null
                }
            }
            return Rule(not, s) { d -> if (test(d)) 1f else 0f }
        }

        private fun measure(t: String): ((SearchDoc) -> Boolean)? {
            val m = Regex("""([<>])(\d+(?:\.\d+)?)(kb|mb|gb|s|sec|min|m)""").matchEntire(t) ?: return null
            val v = m.groupValues[2].toDouble()
            val more = m.groupValues[1] == ">"
            val bytes = when (m.groupValues[3]) { "kb" -> 1024.0; "mb" -> 1048576.0; "gb" -> 1073741824.0; else -> 0.0 }
            if (bytes > 0) return { d -> if (more) d.size > v * bytes else d.size < v * bytes }
            val ms = v * if (m.groupValues[3].startsWith("m")) 60_000 else 1000
            return { d -> d.isVideo && if (more) d.durationMs > ms else d.durationMs < ms }
        }

        private fun range(name: String, used: Int, a: LocalDate, b: LocalDate) =
            Triple<Int, String, (LocalDateTime) -> Boolean>(used, name) { t -> t.toLocalDate().let { !it.isBefore(a) && it.isBefore(b) } }

        private fun date(t: String, n1: String?, n2: String?, now: LocalDate): Triple<Int, String, (LocalDateTime) -> Boolean>? {
            fun year(s: String?) = s?.toIntOrNull()?.takeIf { it in 1970..now.year + 1 }
            when (t) {
                "today" -> return range(t, 1, now, now.plusDays(1))
                "yesterday" -> return range(t, 1, now.minusDays(1), now)
                "weekend", "weekends" -> return Triple(1, "weekend") { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
                "morning", "mornings" -> return Triple(1, "morning") { it.hour in 5..11 }
                "afternoon", "afternoons" -> return Triple(1, "afternoon") { it.hour in 12..16 }
                "evening", "evenings" -> return Triple(1, "evening") { it.hour in 17..20 }
            }
            if ((t == "last" || t == "this") && n1 != null) {
                val back = if (t == "last") 1L else 0L
                val monday = now.with(DayOfWeek.MONDAY)
                when (n1) {
                    "week" -> return monday.minusWeeks(back).let { range("$t week", 2, it, it.plusWeeks(1)) }
                    "month" -> return now.withDayOfMonth(1).minusMonths(back).let { range("$t month", 2, it, it.plusMonths(1)) }
                    "year" -> return now.withDayOfYear(1).minusYears(back).let { range("$t year", 2, it, it.plusYears(1)) }
                }
                val m = months[n1]
                if (m != null) {
                    var d = LocalDate.of(now.year, m, 1)
                    if (d.isAfter(now)) d = d.minusYears(1)
                    if (t == "last" && d.month == now.month && d.year == now.year) d = d.minusYears(1)
                    return range("$t $n1", 2, d, d.plusMonths(1))
                }
            }
            year(t)?.let { return range(t, 1, LocalDate.of(it, 1, 1), LocalDate.of(it + 1, 1, 1)) }
            Regex("""(\d{4})-(\d{1,2})(?:-(\d{1,2}))?""").matchEntire(t)?.let { m ->
                val d = try { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 1) } catch (_: Exception) { return null }
                return range(t, 1, d, if (m.groupValues[3].isEmpty()) d.plusMonths(1) else d.plusDays(1))
            }
            // "12 march 2023", "12 march"
            val dom = t.toIntOrNull()?.takeIf { it in 1..31 }
            val m1 = months[n1]
            if (dom != null && m1 != null) {
                val y = year(n2)
                return Triple(if (y != null) 3 else 2, listOfNotNull(t, n1, n2?.takeIf { y != null }).joinToString(" ")) {
                    it.dayOfMonth == dom && it.monthValue == m1 && (y == null || it.year == y)
                }
            }
            // "march 12 2023", "march 2023", "march". "may" and "mar" alone are fine: this box is for photos.
            val m0 = months[t]
            if (m0 != null) {
                val y = year(n1)
                if (y != null) return LocalDate.of(y, m0, 1).let { range("$t $n1", 2, it, it.plusMonths(1)) }
                val d = n1?.toIntOrNull()?.takeIf { it in 1..31 }
                if (d != null) {
                    val y2 = year(n2)
                    return Triple(if (y2 != null) 3 else 2, "$t $n1" + if (y2 != null) " $n2" else "") {
                        it.dayOfMonth == d && it.monthValue == m0 && (y2 == null || it.year == y2)
                    }
                }
                return Triple(1, t) { it.monthValue == m0 }
            }
            days[t.removeSuffix("s")]?.let { d -> return Triple(1, t) { it.dayOfWeek == d } }
            return null
        }

        /** Best score of a label that has [w] as one of its words. */
        private fun wordHit(labels: Map<String, Float>, w: String): Float {
            var best = labels[w] ?: 0f
            if (best == 0f) for ((k, v) in labels) if (v > best && (' ' in k) && k.split(' ').any { it == w }) best = v
            return best
        }

        /** True when [w] starts a word somewhere in [text]. */
        fun startsWord(text: String, w: String): Boolean {
            var i = text.indexOf(w)
            while (i >= 0) {
                if (i == 0 || !text[i - 1].isLetterOrDigit()) return true
                i = text.indexOf(w, i + 1)
            }
            return false
        }

        private fun word(raw: String, not: Boolean, vocabulary: Set<String>): Rule {
            var w = stem(raw)
            val isKnown = w in known || raw in known || w in vocabulary || raw in vocabulary || categories.any { w in it.also || raw in it.also }
            var fixed: String? = null
            if (!isKnown && w.length >= 5) fixed = known.firstOrNull { it.length >= 4 && oneOff(it, w) }
            if (fixed != null) w = fixed
            val named = categories.filter { w in it.also || raw in it.also || it.name.lowercase() == raw }
            // A narrow word ("dog") should not bring in the whole group ("Pets") when a label says it better.
            // The group's own name ("vehicle", "pets") does mean all of it; "beach" is the exception, that group has lakes too.
            val broad = named.filter { (w !in it.labels && raw !in it.labels) || (stem(it.id) == w && it.id != "beach") }.map { it.id }.toSet()
            val label = if (fixed != null) "$w?" else raw
            return Rule(not, label) { d ->
                var s = 0f
                if (broad.any { it in d.categories }) s = 2f
                val hit = kotlin.math.max(wordHit(d.labels, w), wordHit(d.labels, raw))
                if (hit > 0f) s = kotlin.math.max(s, 1f + 1.5f * hit)
                if (d.place == raw || d.country == raw || startsWord(d.place, raw) || startsWord(d.country, raw)) s += 2.5f
                if (startsWord(d.text, raw)) s += 1.5f
                if (startsWord(d.folder, raw)) s += 1.2f
                if (startsWord(d.name, raw)) s += 1f
                // Typing "lang" already finds Langkawi's pictures, but a short start shouldn't match everything.
                s
            }
        }
    }
}

fun localTime(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)
