package com.zr.zr_gallery.model

import org.json.JSONObject

/** Which way a split divides its space. */
enum class Axis {
    /** Side by side, like a row. */
    Horizontal,

    /** One above the other, like a column. */
    Vertical;

    val other: Axis get() = if (this == Horizontal) Vertical else Horizontal
}

/**
 * A live collage is a binary tree of splits.
 *
 * A leaf holds one photo or video. A split divides its space between
 * [first] and [second] along [axis], and [ratio] is the share [first]
 * gets. Dragging a divider only changes that number.
 *
 * Nodes are immutable. Edits return a new tree, which Compose can compare.
 */
sealed class CollageNode {
    data class Leaf(val assetId: String) : CollageNode()

    data class Split(
        val axis: Axis,
        val first: CollageNode,
        val second: CollageNode,
        val ratio: Float = 0.5f,
    ) : CollageNode()

    /** Every asset id, from left or top to right or bottom. */
    val ids: List<String>
        get() = when (this) {
            is Leaf -> listOf(assetId)
            is Split -> first.ids + second.ids
        }

    val leafCount: Int
        get() = when (this) {
            is Leaf -> 1
            is Split -> first.leafCount + second.leafCount
        }

    fun toJson(): JSONObject = when (this) {
        is Leaf -> JSONObject().put("id", assetId)
        is Split -> JSONObject()
            .put("axis", if (axis == Axis.Horizontal) "h" else "v")
            .put("ratio", ratio.toDouble())
            .put("a", first.toJson())
            .put("b", second.toJson())
    }

    /** Puts [ids] into the tiles in order, keeping the shape. */
    fun fillWith(ids: List<String>): CollageNode {
        var i = 0
        fun walk(n: CollageNode): CollageNode = when (n) {
            is Leaf -> if (i < ids.size) Leaf(ids[i++]) else n
            is Split -> n.copy(first = walk(n.first), second = walk(n.second))
        }
        return walk(this)
    }

    /** Rotates the layout a quarter turn: every split changes direction. */
    fun rotated(): CollageNode = when (this) {
        is Leaf -> this
        is Split -> copy(axis = axis.other, first = first.rotated(), second = second.rotated())
    }

    companion object {
        fun fromJson(j: JSONObject): CollageNode {
            if (j.has("id")) return Leaf(j.getString("id"))
            return Split(
                axis = if (j.optString("axis") == "h") Axis.Horizontal else Axis.Vertical,
                first = fromJson(j.getJSONObject("a")),
                second = fromJson(j.getJSONObject("b")),
                ratio = j.optDouble("ratio", 0.5).toFloat(),
            )
        }

        /** A balanced layout for [ids], alternating split direction. */
        fun balanced(ids: List<String>, axis: Axis): CollageNode {
            require(ids.isNotEmpty())
            if (ids.size == 1) return Leaf(ids[0])
            val mid = (ids.size + 1) / 2
            return Split(
                axis,
                balanced(ids.subList(0, mid), axis.other),
                balanced(ids.subList(mid, ids.size), axis.other),
                ratio = mid.toFloat() / ids.size,
            )
        }
    }
}

/** Path to a node: false = first, true = second at each split. */
typealias NodePath = List<Boolean>

fun CollageNode.at(path: NodePath): CollageNode? {
    var n: CollageNode = this
    for (step in path) {
        n = (n as? CollageNode.Split)?.let { if (step) it.second else it.first } ?: return null
    }
    return n
}

/** Returns the tree with the node at [path] replaced by [node]. */
fun CollageNode.replace(path: NodePath, node: CollageNode): CollageNode {
    if (path.isEmpty()) return node
    val s = this as? CollageNode.Split ?: return this
    val rest = path.drop(1)
    return if (path[0]) s.copy(second = s.second.replace(rest, node))
    else s.copy(first = s.first.replace(rest, node))
}

/** Sets the ratio of the split at [path]. */
fun CollageNode.withRatio(path: NodePath, ratio: Float): CollageNode {
    val s = at(path) as? CollageNode.Split ?: return this
    return replace(path, s.copy(ratio = ratio.coerceIn(0.08f, 0.92f)))
}

/** Removes the leaf at [path]; its sibling takes the space. Null when empty. */
fun CollageNode.removeAt(path: NodePath): CollageNode? {
    if (path.isEmpty()) return null
    val parentPath = path.dropLast(1)
    val parent = at(parentPath) as? CollageNode.Split ?: return this
    val sibling = if (path.last()) parent.first else parent.second
    return replace(parentPath, sibling)
}

/**
 * Swaps the two sides of the split at [path]: what was left (or above)
 * moves right (or below) and the other way round. The line stays put.
 */
fun CollageNode.swapSides(path: NodePath): CollageNode {
    val s = at(path) as? CollageNode.Split ?: return this
    return replace(path, s.copy(first = s.second, second = s.first))
}

/** Turns one split: side by side becomes one above the other. */
fun CollageNode.turnSplit(path: NodePath): CollageNode {
    val s = at(path) as? CollageNode.Split ?: return this
    return replace(path, s.copy(axis = s.axis.other))
}

/** Swaps the photos in two tiles. */
fun CollageNode.swap(a: NodePath, b: NodePath): CollageNode {
    val la = at(a) as? CollageNode.Leaf ?: return this
    val lb = at(b) as? CollageNode.Leaf ?: return this
    return replace(a, lb).replace(b, la)
}

/** Adds [id] by splitting the shallowest tile, so it gets a fair share. */
fun CollageNode?.add(id: String, rootAxis: Axis): CollageNode {
    if (this == null) return CollageNode.Leaf(id)
    val queue = ArrayDeque<Pair<NodePath, Int>>()
    queue.add(emptyList<Boolean>() to 0)
    while (queue.isNotEmpty()) {
        val (path, depth) = queue.removeFirst()
        when (val n = at(path)) {
            is CollageNode.Leaf -> {
                val axis = if (depth % 2 == 0) rootAxis else rootAxis.other
                return replace(path, CollageNode.Split(axis, n, CollageNode.Leaf(id)))
            }
            is CollageNode.Split -> {
                queue.add(path + false to depth + 1)
                queue.add(path + true to depth + 1)
            }
            null -> Unit
        }
    }
    return this
}

/** Every leaf with its path, in order. */
fun CollageNode.leaves(): List<Pair<NodePath, CollageNode.Leaf>> {
    val out = mutableListOf<Pair<NodePath, CollageNode.Leaf>>()
    fun walk(n: CollageNode, path: NodePath) {
        when (n) {
            is CollageNode.Leaf -> out.add(path to n)
            is CollageNode.Split -> {
                walk(n.first, path + false)
                walk(n.second, path + true)
            }
        }
    }
    walk(this, emptyList())
    return out
}

/** Look of a collage. */
data class CollageStyle(
    /** Space between tiles, in dp. */
    val gap: Float = 6f,
    /** Corner radius of each tile, in dp. */
    val radius: Float = 14f,
    /** Width / height of the canvas. 0 fills the screen. */
    val aspect: Float = 0f,
    /** 0 glass (follows the theme), 1 black, 2 white, 3 accent. */
    val background: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("gap", gap.toDouble())
        .put("radius", radius.toDouble())
        .put("aspect", aspect.toDouble())
        .put("bg", background)

    companion object {
        fun fromJson(j: JSONObject) = CollageStyle(
            gap = j.optDouble("gap", 6.0).toFloat(),
            radius = j.optDouble("radius", 14.0).toFloat(),
            aspect = j.optDouble("aspect", 0.0).toFloat(),
            background = j.optInt("bg", 0),
        )
    }
}

/**
 * How a photo sits in its tile. [zoom] 1 just covers the tile; below 1
 * shows more of the photo, down to all of it. [x] and [y] move the photo
 * from the middle, as a share of its shown width and height.
 */
data class TileCrop(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    val isDefault: Boolean get() = kotlin.math.abs(zoom - 1f) < 0.005f && kotlin.math.abs(x) < 0.001f && kotlin.math.abs(y) < 0.001f
}

/** A saved collage that can be opened again. */
data class CollagePreset(
    val id: String,
    val name: String,
    val root: CollageNode,
    val style: CollageStyle,
    val createdAt: Long,
    val folderId: String? = null,
    /** Tile slot ("assetId#n") to how its photo is zoomed and moved. */
    val crops: Map<String, TileCrop> = emptyMap(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("root", root.toJson())
        .put("style", style.toJson())
        .put("createdAt", createdAt)
        .apply { if (folderId != null) put("folder", folderId) }
        .apply {
            if (crops.isNotEmpty()) {
                val j = JSONObject()
                for ((slot, c) in crops) j.put(slot, org.json.JSONArray().put(c.zoom.toDouble()).put(c.x.toDouble()).put(c.y.toDouble()))
                put("crops", j)
            }
        }

    companion object {
        fun create(name: String, root: CollageNode, style: CollageStyle) = CollagePreset(
            id = newId(),
            name = name,
            root = root,
            style = style,
            createdAt = System.currentTimeMillis(),
        )

        fun fromJson(j: JSONObject) = CollagePreset(
            id = j.getString("id"),
            name = j.getString("name"),
            root = CollageNode.fromJson(j.getJSONObject("root")),
            style = CollageStyle.fromJson(j.getJSONObject("style")),
            createdAt = j.getLong("createdAt"),
            folderId = if (j.has("folder") && !j.isNull("folder")) j.getString("folder") else null,
            crops = j.optJSONObject("crops")?.let { c ->
                c.keys().asSequence().mapNotNull { slot ->
                    val a = c.optJSONArray(slot) ?: return@mapNotNull null
                    slot to TileCrop(a.optDouble(0, 1.0).toFloat(), a.optDouble(1, 0.0).toFloat(), a.optDouble(2, 0.0).toFloat())
                }.toMap()
            } ?: emptyMap(),
        )
    }
}
