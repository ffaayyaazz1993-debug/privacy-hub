package com.privacyhub.app.domain.layout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.privacyhub.app.data.db.NodeEntity

/** Tidy two-sided mind-map layout: root centred, branches alternate left/right. */
object MindMapLayout {
    const val NODE_H = 52f
    const val LINE_H = 18f
    const val H_GAP = 520f
    const val V_GAP = 22f
    private const val CHARS_PER_LINE = 24
    private const val CHAR_W = 20f
    private const val MAX_NODE_W = 520f
    private const val ROOT_GAP = 240f

    fun nodeLabel(n: NodeEntity): String =
        if (n.icon.isBlank()) n.title else n.icon.take(1) + "  " + n.title

    fun nodeLines(label: String): Int = ((label.length + CHARS_PER_LINE - 1) / CHARS_PER_LINE).coerceAtLeast(1)

    fun nodeWidth(label: String): Float =
        (kotlin.math.min(label.length, CHARS_PER_LINE) * CHAR_W + 40f).coerceIn(160f, 520f)

    fun nodeHeight(label: String): Float = NODE_H + (nodeLines(label) - 1) * LINE_H

    fun nodeRect(n: NodeEntity): Rect {
        val label = nodeLabel(n)
        val w = nodeWidth(label)
        val h = nodeHeight(label)
        return Rect(n.positionX - w / 2, n.positionY - h / 2, n.positionX + w / 2, n.positionY + h / 2)
    }

    fun arrange(nodes: List<NodeEntity>): Map<Long, Offset> {
        if (nodes.isEmpty()) return emptyMap()
        val byId = nodes.associateBy { it.id }
        val byParent = nodes.groupBy { it.parentId }
        val pos = HashMap<Long, Offset>()

        fun height(id: Long): Float {
            val n = byId[id] ?: return NODE_H + V_GAP
            val kids = byParent[id].orEmpty()
            if (kids.isEmpty() || n.collapsed) return NODE_H + V_GAP
            return kids.sumOf { height(it.id).toDouble() }.toFloat()
        }
        fun depth(id: Long, level: Int): Int {
            val n = byId[id] ?: return level
            val kids = byParent[id].orEmpty()
            if (kids.isEmpty() || n.collapsed) return level
            return kids.maxOf { depth(it.id, level + 1) }
        }
        fun place(id: Long, x: Float, cy: Float, dir: Int) {
            pos[id] = Offset(x, cy)
            val n = byId[id] ?: return
            if (n.collapsed) return
            val kids = byParent[id].orEmpty()
            val total = kids.sumOf { height(it.id).toDouble() }.toFloat()
            var y = cy - total / 2
            for (k in kids) {
                val h = height(k.id)
                place(k.id, x + dir * H_GAP, y + h / 2, dir)
                y += h
            }
        }
        fun placeRootChildren(root: NodeEntity, x: Float, cy: Float) {
            if (root.collapsed) return
            val kids = byParent[root.id].orEmpty()
            val right = kids.filterIndexed { i, _ -> i % 2 == 0 }
            val left = kids.filterIndexed { i, _ -> i % 2 == 1 }
            var y = -right.sumOf { height(it.id).toDouble() }.toFloat() / 2
            for (k in right) { val h = height(k.id); place(k.id, x + H_GAP, cy + y + h / 2, +1); y += h }
            y = -left.sumOf { height(it.id).toDouble() }.toFloat() / 2
            for (k in left) { val h = height(k.id); place(k.id, x - H_GAP, cy + y + h / 2, -1); y += h }
        }

        val roots = nodes.filter { it.parentId == null }
        if (roots.isEmpty()) {
            // Degenerate data (cycle in parentId): lay the first node out as a single root.
            val fallback = nodes.first()
            pos[fallback.id] = Offset(0f, 0f)
            placeRootChildren(fallback, 0f, 0f)
            return pos
        }
        if (roots.size == 1) {
            val root = roots.first()
            pos[root.id] = Offset(0f, 0f)
            placeRootChildren(root, 0f, 0f)
            return pos
        }
        // Multiple roots (possible after untying a node): place each tree side by side,
        // horizontally centred as a group so fit-to-screen keeps everything visible.
        val widths = roots.map { H_GAP * depth(it.id, 0) + MAX_NODE_W + ROOT_GAP }
        val total = widths.sum()
        var cursor = -total / 2
        for ((i, root) in roots.withIndex()) {
            val x = cursor + widths[i] / 2
            pos[root.id] = Offset(x, 0f)
            placeRootChildren(root, x, 0f)
            cursor += widths[i]
        }
        return pos
    }

    fun bounds(nodes: List<NodeEntity>): Rect? {
        if (nodes.isEmpty()) return null
        var r = nodeRect(nodes.first())
        for (n in nodes.drop(1)) {
            val nr = nodeRect(n)
            r = Rect(minOf(r.left, nr.left), minOf(r.top, nr.top), maxOf(r.right, nr.right), maxOf(r.bottom, nr.bottom))
        }
        return r
    }
}
