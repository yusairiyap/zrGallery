package com.zr.zr_gallery.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

fun newId(): String = "${System.currentTimeMillis() * 1000}${Random.nextInt(9999)}"

/**
 * An album made inside zrGallery. It only lists photo and video ids in the
 * order you chose, so making one or adding to it never moves files.
 */
data class CustomAlbum(
    val id: String,
    val name: String,
    val assetIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** Id used for backgrounds and "hide from list", next to folder ids. */
    val sourceId: String get() = "custom:$id"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("items", JSONArray(assetIds))
        .put("createdAt", createdAt)

    companion object {
        fun create(name: String, ids: List<String> = emptyList()) =
            CustomAlbum(id = newId(), name = name, assetIds = ids)

        fun fromJson(j: JSONObject): CustomAlbum {
            val items = j.optJSONArray("items") ?: JSONArray()
            return CustomAlbum(
                id = j.getString("id"),
                name = j.getString("name"),
                assetIds = List(items.length()) { items.getString(it) },
                createdAt = j.optLong("createdAt", 0L),
            )
        }
    }
}

/** A folder on the Collages tab that groups saved collages. */
data class CollageFolder(val id: String, val name: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name)

    companion object {
        fun create(name: String) = CollageFolder(newId(), name)
        fun fromJson(j: JSONObject) = CollageFolder(j.getString("id"), j.getString("name"))
    }
}

/** Moves the item at [from] to the slot [to], like dragging a card. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to || from !in indices) return this
    val out = toMutableList()
    val item = out.removeAt(from)
    out.add(to.coerceIn(0, out.size), item)
    return out
}
