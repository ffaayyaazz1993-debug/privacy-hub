package com.privacyhub.app

import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.layout.MindMapLayout
import com.privacyhub.app.domain.model.NodeEditing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Relationship feature = node parent assignment. These tests lock its rules. */
class RelationshipTest {
    private fun node(id: Long, parentId: Long?, projectId: Long = 1, title: String = "N$id") =
        NodeEntity(id = id, projectId = projectId, parentId = parentId, title = title,
            positionX = 0f, positionY = 0f)

    private val tree = listOf(
        node(1, null),            // central
        node(2, 1), node(3, 2),   // chain 1 -> 2 -> 3
        node(4, 1), node(5, 4),
        node(6, null),            // second root (untied node)
        node(7, 6, projectId = 2) // other project
    )

    @Test fun descendantsAreRecursive() {
        assertEquals(setOf(2L, 3L, 4L, 5L), NodeEditing.descendantIds(tree, 1))
        assertEquals(setOf(3L), NodeEditing.descendantIds(tree, 2))
    }

    @Test fun candidatesExcludeSelfAndDescendants() {
        val candidates = NodeEditing.candidateParents(tree, 2)
        assertFalse(2L in candidates)
        assertFalse(3L in candidates)          // descendant cannot become its own ancestor
        assertTrue(1L in candidates)
        assertTrue(4L in candidates)
        assertNull(candidates.first())          // null = "No parent (root)" is always offered
    }

    @Test fun candidatesStayInsideProject() {
        val candidates = NodeEditing.candidateParents(tree, 1)
        assertFalse(7L in candidates)          // other project
    }

    @Test fun missingNodeOffersOnlyRootOption() {
        assertEquals(listOf(null), NodeEditing.candidateParents(tree, 999))
    }

    @Test fun untieIsRepresentedByNullParent() {
        // Untying is valid for every node; after it the node is a second root.
        val candidates = NodeEditing.candidateParents(tree, 5)
        assertNull(candidates.first())
        val pos = MindMapLayout.arrange(tree)
        assertNotNull(pos[1]); assertNotNull(pos[6])
    }

    @Test fun layoutKeepsEveryNodeForMultipleRoots() {
        val pos = MindMapLayout.arrange(tree)
        tree.forEach { n -> assertNotNull("missing ${n.id}", pos[n.id]) }
    }

    @Test fun layoutSingleRootUnchanged() {
        val pos = MindMapLayout.arrange(listOf(node(1, null), node(2, 1)))
        assertEquals(0f, pos[1]!!.x, 0.001f)
        assertEquals(0f, pos[1]!!.y, 0.001f)
        assertTrue(pos[2]!!.x > 0f)
    }
}
