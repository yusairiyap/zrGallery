package com.zr.zr_gallery.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What happened during a restore, for the message shown afterwards. */
data class RestoreReport(val items: Int, val missing: Int)

class NotABackupException : Exception("This file is not a zrGallery backup.")

/**
 * Saves zrGallery's own data (albums, collages, backgrounds, favourites,
 * vault list and settings) to a JSON file, and reads it back. Photos and
 * videos are not in the file.
 *
 * Each photo or video it mentions is saved with a short fingerprint (name,
 * size and date), so on a new phone restore can find it again even though
 * its id changed. The format is the same as the Flutter build's.
 */
class Backup(private val context: Context, private val settings: AppSettings) {

    fun backupName(now: Date = Date()): String =
        "zrGallery-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(now) + ".json"

    /** Writes a backup. Returns false when the user cancelled. */
    suspend fun export(lib: Library): Boolean {
        val uri = ActivityBridge.createDocument(backupName()) ?: return false
        val text = build(lib).toString(2)
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            ?: return false
        return true
    }

    fun build(lib: Library): JSONObject {
        val values = settings.exportValues()
        val prints = JSONObject()
        for (id in referencedIds(values)) {
            lib.item(id)?.let { prints.put(id, fingerprint(it)) }
        }
        val jv = JSONObject()
        for ((k, v) in values) jv.put(k, if (v is List<*>) JSONArray(v) else v)
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("createdAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
            .put("values", jv)
            .put("assets", prints)
    }

    /** Null when cancelled. Throws [NotABackupException] for other files. */
    suspend fun restore(lib: Library): RestoreReport? {
        val uri = ActivityBridge.openDocument() ?: return null
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw NotABackupException()
        return restoreText(text, lib)
    }

    fun restoreText(text: String, lib: Library): RestoreReport {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw NotABackupException()
        }
        if (root.optString("format") != FORMAT) throw NotABackupException()
        val jv = root.getJSONObject("values")
        val values = mutableMapOf<String, Any?>()
        for (k in jv.keys()) {
            values[k] = when (val v = jv.get(k)) {
                is JSONArray -> List(v.length()) { v.get(it).toString() }
                JSONObject.NULL -> null
                else -> v
            }
        }
        val prints = root.optJSONObject("assets") ?: JSONObject()
        val ids = referencedIds(values)
        val remap = mutableMapOf<String, String>()
        var index: Map<String, String>? = null
        var missing = 0
        for (id in ids) {
            val want = if (prints.has(id)) prints.getString(id) else null
            val here = lib.item(id)
            // Same item, same id. The date part is left out of this check
            // because the Flutter build read dates slightly differently.
            if (here != null && (want == null || sameFile(fingerprint(here), want))) continue
            if (want == null) {
                missing++
                continue
            }
            if (index == null) index = buildIndex(lib)
            val found = index[want] ?: index[want.substringBeforeLast('|')]
            if (found == null) missing++ else remap[id] = found
        }
        if (remap.isNotEmpty()) applyRemap(values, remap)
        settings.importValues(values)
        return RestoreReport(ids.size, missing)
    }

    private fun sameFile(a: String, b: String) = a.substringBeforeLast('|') == b.substringBeforeLast('|')

    private fun buildIndex(lib: Library): Map<String, String> {
        val out = HashMap<String, String>()
        for (item in lib.all) {
            val p = fingerprint(item)
            out.putIfAbsent(p, item.key)
            out.putIfAbsent(p.substringBeforeLast('|'), item.key)
        }
        return out
    }

    companion object {
        const val FORMAT = "zrGallery-backup"

        fun fingerprint(a: MediaItem) = "${a.name}|${a.width}x${a.height}|${a.dateMs / 1000}"

        @Suppress("UNCHECKED_CAST")
        private fun stringList(v: Any?): List<String> = (v as? List<Any?>)?.map { it.toString() } ?: emptyList()

        private fun decodeObject(v: Any?): JSONObject = try {
            JSONObject(v as String)
        } catch (_: Exception) {
            JSONObject()
        }

        private fun decodeArray(v: Any?): JSONArray = try {
            JSONArray(v as String)
        } catch (_: Exception) {
            JSONArray()
        }

        fun referencedIds(v: Map<String, Any?>): Set<String> {
            val ids = linkedSetOf<String>()
            ids += stringList(v["favorites"])
            ids += stringList(v["hiddenAssets"])
            val bg = decodeObject(v["backgrounds"])
            for (k in bg.keys()) ids += bg.get(k).toString()
            val albums = decodeArray(v["customAlbums"])
            for (i in 0 until albums.length()) {
                val items = albums.getJSONObject(i).optJSONArray("items") ?: continue
                for (j in 0 until items.length()) ids += items.get(j).toString()
            }
            val presets = decodeArray(v["collages"])
            for (i in 0 until presets.length()) treeIds(presets.getJSONObject(i).optJSONObject("root"), ids)
            return ids
        }

        fun applyRemap(v: MutableMap<String, Any?>, remap: Map<String, String>) {
            fun m(id: Any?) = remap[id.toString()] ?: id.toString()
            for (key in listOf("favorites", "hiddenAssets")) {
                if (v[key] != null) v[key] = stringList(v[key]).map(::m)
            }
            if (v["backgrounds"] != null) {
                val bg = decodeObject(v["backgrounds"])
                val out = JSONObject()
                for (k in bg.keys()) out.put(k, m(bg.get(k)))
                v["backgrounds"] = out.toString()
            }
            if (v["customAlbums"] != null) {
                val albums = decodeArray(v["customAlbums"])
                for (i in 0 until albums.length()) {
                    val a = albums.getJSONObject(i)
                    val items = a.optJSONArray("items") ?: JSONArray()
                    a.put("items", JSONArray(List(items.length()) { m(items.get(it)) }))
                }
                v["customAlbums"] = albums.toString()
            }
            if (v["collages"] != null) {
                val presets = decodeArray(v["collages"])
                for (i in 0 until presets.length()) treeRemap(presets.getJSONObject(i).optJSONObject("root"), ::m)
                v["collages"] = presets.toString()
            }
        }

        private fun treeIds(node: JSONObject?, out: MutableSet<String>) {
            if (node == null) return
            if (node.has("id")) out += node.get("id").toString() else {
                treeIds(node.optJSONObject("a"), out)
                treeIds(node.optJSONObject("b"), out)
            }
        }

        private fun treeRemap(node: JSONObject?, m: (Any?) -> String) {
            if (node == null) return
            if (node.has("id")) node.put("id", m(node.get("id"))) else {
                treeRemap(node.optJSONObject("a"), m)
                treeRemap(node.optJSONObject("b"), m)
            }
        }
    }
}
