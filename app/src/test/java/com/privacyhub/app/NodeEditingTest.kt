package com.privacyhub.app

import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.model.NodeEditing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class NodeEditingTest {
    private fun node(id: Long, parent: Long? = null) = NodeEntity(id = id, projectId = 1, parentId = parent, title = "N$id")

    @Test fun descendantsFoundRecursively() {
        val nodes = listOf(node(1), node(2, 1), node(3, 2), node(4, 3), node(5))
        assertEquals(setOf(2L, 3L, 4L), NodeEditing.descendantIds(nodes, 1))
    }

    @Test fun parentCandidatesExcludeSelfAndDescendants() {
        val nodes = listOf(node(1), node(2, 1), node(3, 2), node(4))
        val candidates = NodeEditing.candidateParents(nodes, 2)
        assertFalse(candidates.contains(2L))
        assertFalse(candidates.contains(3L))
        assertEquals(listOf(null, 1L, 4L), candidates)
    }

    @Test fun titleValidationRejectsBlank() {
        assertNull(NodeEditing.validTitle("   "))
        assertEquals("Study", NodeEditing.validTitle("  Study  "))
    }
}
