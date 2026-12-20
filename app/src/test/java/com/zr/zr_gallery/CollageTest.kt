package com.zr.zr_gallery

import com.zr.zr_gallery.model.Axis
import com.zr.zr_gallery.model.CollageLayouts
import com.zr.zr_gallery.model.CollageNode
import com.zr.zr_gallery.model.CollagePreset
import com.zr.zr_gallery.model.CollageStyle
import com.zr.zr_gallery.model.add
import com.zr.zr_gallery.model.leaves
import com.zr.zr_gallery.model.moved
import com.zr.zr_gallery.model.removeAt
import com.zr.zr_gallery.model.swap
import com.zr.zr_gallery.model.withRatio
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollageTest {
    private val ids = listOf("1", "2", "3", "4", "5")

    @Test
    fun balancedKeepsEveryItemInOrder() {
        val tree = CollageNode.balanced(ids, Axis.Vertical)
        assertEquals(ids, tree.ids)
        assertEquals(5, tree.leafCount)
    }

    @Test
    fun jsonRoundTripMatchesFlutterFormat() {
        val tree = CollageNode.balanced(ids, Axis.Horizontal).withRatio(listOf(), 0.3f)
        val json = tree.toJson()
        assertEquals("h", json.getString("axis"))
        assertTrue(json.getJSONObject("a").has("axis") || json.getJSONObject("a").has("id"))
        assertEquals(tree, CollageNode.fromJson(JSONObject(json.toString())))
    }

    @Test
    fun presetReadsFlutterJson() {
        val flutter = """{"id":"9","name":"Trip","root":{"axis":"v","ratio":0.5,
            "a":{"id":"1"},"b":{"id":"2"}},"style":{"gap":6,"radius":14,"aspect":0,"bg":0},
            "createdAt":1700000000000,"folder":null}"""
        val p = CollagePreset.fromJson(JSONObject(flutter))
        assertEquals(listOf("1", "2"), p.root.ids)
        assertEquals(CollageStyle(), p.style)
        assertNull(p.folderId)
    }

    @Test
    fun addRemoveSwap() {
        var tree: CollageNode? = null
        for (id in ids) tree = tree.add(id, Axis.Vertical)
        assertEquals(ids.toSet(), tree!!.ids.toSet())
        val first = tree.leaves().first().first
        val last = tree.leaves().last().first
        val swapped = tree.swap(first, last)
        assertEquals(tree.ids.last(), swapped.ids.first())
        val removed = tree.removeAt(first)!!
        assertEquals(4, removed.leafCount)
        assertNull(CollageNode.Leaf("x").removeAt(emptyList()))
    }

    @Test
    fun layoutsAreUniqueAndComplete() {
        for (n in 1..9) {
            val list = ids.take(n.coerceAtMost(5)) + (6..n).map { it.toString() }
            val layouts = CollageLayouts.forItems(list)
            assertTrue(layouts.isNotEmpty())
            layouts.forEach { assertEquals(list.toSet(), it.ids.toSet()); assertEquals(list.size, it.leafCount) }
            assertEquals(layouts.size, layouts.map { it.toJson().toString() }.toSet().size)
        }
    }

    @Test
    fun movedReorders() {
        assertEquals(listOf("2", "3", "1"), listOf("1", "2", "3").moved(0, 2))
        assertEquals(listOf("3", "1", "2"), listOf("1", "2", "3").moved(2, 0))
    }
}
