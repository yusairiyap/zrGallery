package com.zr.zr_gallery.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.ObjectInputStream

/**
 * Typed values in SharedPreferences. Each value is saved as text with a
 * one-letter type in front (b, i, d, s or l), so a backup can tell a
 * whole number from a decimal and a list from a string, like the Flutter
 * build's backups do.
 */
object Store {
    fun get(prefs: SharedPreferences, key: String): Any? {
        val raw = prefs.getString(key, null) ?: return null
        if (raw.length < 2 || raw[1] != ':') return null
        val body = raw.substring(2)
        return try {
            when (raw[0]) {
                'b' -> body == "true"
                'i' -> body.toLong()
                'd' -> body.toDouble()
                's' -> body
                'l' -> JSONArray(body).let { a -> List(a.length()) { a.get(it).toString() } }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun put(prefs: SharedPreferences, key: String, value: Any?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, encode(value))
        }.apply()
    }

    fun encode(value: Any): String = when (value) {
        is Boolean -> "b:$value"
        is Int, is Long -> "i:$value"
        is Float, is Double -> "d:${(value as Number).toDouble()}"
        is Collection<*> -> "l:" + JSONArray(value.map { it.toString() }).toString()
        is JSONArray -> "l:" + JSONArray(List(value.length()) { value.get(it).toString() }).toString()
        else -> "s:$value"
    }
}

/**
 * Brings settings over from the Flutter build on first start.
 *
 * Flutter's shared_preferences plugin kept them in "FlutterSharedPreferences"
 * with a "flutter." prefix. Decimals and string lists were saved as text
 * behind fixed base64 markers, lists either as JSON after "!" (newer
 * versions) or as a Java-serialised list (older ones).
 */
object FlutterMigration {
    private const val LIST = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu"
    private const val DOUBLE = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"
    private const val BIG_INT = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBCaWdJbnRlZ2Vy"
    private const val DONE = "_migratedFromFlutter"

    fun migrate(context: Context, target: SharedPreferences) {
        if (target.contains(DONE)) return
        val old = context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)
        val edit = target.edit()
        for ((fullKey, value) in old.all) {
            if (!fullKey.startsWith("flutter.")) continue
            val key = fullKey.removePrefix("flutter.")
            val decoded = decode(value) ?: continue
            edit.putString(key, Store.encode(decoded))
        }
        edit.putString(DONE, "b:true").apply()
    }

    /** One Flutter value as Boolean, Long, Double, String or List<String>. */
    fun decode(value: Any?): Any? = when (value) {
        is Boolean -> value
        is Int -> value.toLong()
        is Long -> value
        is Float -> value.toDouble()
        is String -> when {
            value.startsWith(LIST) -> decodeList(value.removePrefix(LIST))
            value.startsWith(DOUBLE) -> value.removePrefix(DOUBLE).toDoubleOrNull()
            value.startsWith(BIG_INT) -> null
            else -> value
        }
        is Set<*> -> value.map { it.toString() }
        else -> null
    }

    fun decodeList(body: String): List<String>? = try {
        if (body.startsWith("!")) {
            val a = JSONArray(body.substring(1))
            List(a.length()) { a.get(it).toString() }
        } else {
            val bytes = Base64.decode(body, Base64.DEFAULT)
            ObjectInputStream(ByteArrayInputStream(bytes)).use { s ->
                (s.readObject() as? List<*>)?.map { it.toString() }
            }
        }
    } catch (_: Exception) {
        null
    }
}
