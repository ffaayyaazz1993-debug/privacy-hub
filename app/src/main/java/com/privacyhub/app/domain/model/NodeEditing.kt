package com.privacyhub.app.domain.model

import com.privacyhub.app.data.db.NodeEntity

/** Pure node-tree rules used by the editor. No Android or Room dependencies. */
object NodeEditing {
    fun descendantIds(nodes: List<NodeEntity>, rootId: Long): Set<Long> {
        val byParent = nodes.groupBy { it.parentId }
        val found = linkedSetOf<Long>()
        val queue = ArrayDeque<Long>().also { it.add(rootId) }
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            byParent[id].orEmpty().forEach { child ->
                if (found.add(child.id)) queue.add(child.id)
            }
        }
        return found
    }

    /** Null = root. Excludes the node itself and all its descendants (no cycles). */
    fun candidateParents(nodes: List<NodeEntity>, nodeId: Long): List<Long?> {
        val node = nodes.firstOrNull { it.id == nodeId } ?: return listOf(null)
        val banned = descendantIds(nodes, nodeId) + nodeId
        val sameProject = nodes.filter { it.projectId == node.projectId && it.id !in banned }
        return listOf(null) + sameProject.map { it.id }
    }

    fun validTitle(title: String): String? = title.trim().takeIf { it.isNotEmpty() }
}
