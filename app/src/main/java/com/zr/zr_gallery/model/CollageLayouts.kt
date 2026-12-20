package com.zr.zr_gallery.model

/**
 * Ready-made collage layouts for a number of items, like the layout picker
 * in phone gallery apps. Each one is a normal tree, so after picking a
 * layout the dividers can still be dragged.
 */
object CollageLayouts {
    fun forItems(ids: List<String>): List<CollageNode> {
        require(ids.isNotEmpty())
        val n = ids.size
        if (n == 1) return listOf(CollageNode.Leaf(ids[0]))
        val leaves = { list: List<String> -> list.map { CollageNode.Leaf(it) } }
        val candidates = buildList<() -> CollageNode> {
            add { chain(Axis.Horizontal, leaves(ids)) }
            add { chain(Axis.Vertical, leaves(ids)) }
            add { hero(ids, Axis.Horizontal, first = true) }
            add { hero(ids, Axis.Vertical, first = true) }
            add { hero(ids, Axis.Horizontal, first = false) }
            add { hero(ids, Axis.Vertical, first = false) }
            if (n >= 4) {
                add { grid(ids, 2, Axis.Vertical) }
                add { grid(ids, 2, Axis.Horizontal) }
            }
            if (n >= 5) {
                add { grid(ids, 3, Axis.Vertical) }
                add { grid(ids, 3, Axis.Horizontal) }
                add { heroGrid(ids, Axis.Horizontal) }
                add { heroGrid(ids, Axis.Vertical) }
            }
            add { CollageNode.balanced(ids, Axis.Vertical) }
            add { CollageNode.balanced(ids, Axis.Horizontal) }
        }
        val seen = HashSet<String>()
        return candidates.map { it() }.filter { seen.add(it.toJson().toString()) }
    }

    /** Equal shares along [axis]. */
    fun chain(axis: Axis, nodes: List<CollageNode>): CollageNode {
        if (nodes.size == 1) return nodes[0]
        return CollageNode.Split(
            axis, nodes[0], chain(axis, nodes.drop(1)), ratio = 1f / nodes.size,
        )
    }

    /** One big tile (60%) next to the others stacked the other way. */
    private fun hero(ids: List<String>, axis: Axis, first: Boolean): CollageNode {
        val big = CollageNode.Leaf(ids[0])
        val rest = chain(axis.other, ids.drop(1).map { CollageNode.Leaf(it) })
        return if (first) CollageNode.Split(axis, big, rest, 0.6f)
        else CollageNode.Split(axis, rest, big, 0.4f)
    }

    /** Lines of [per] items. With [lines] vertical the lines are rows. */
    private fun grid(ids: List<String>, per: Int, lines: Axis): CollageNode {
        val groups = ids.chunked(per).map { group ->
            chain(lines.other, group.map { CollageNode.Leaf(it) })
        }
        return chain(lines, groups)
    }

    private fun heroGrid(ids: List<String>, axis: Axis): CollageNode = CollageNode.Split(
        axis, CollageNode.Leaf(ids[0]), grid(ids.drop(1), 2, axis.other), 0.5f,
    )
}
