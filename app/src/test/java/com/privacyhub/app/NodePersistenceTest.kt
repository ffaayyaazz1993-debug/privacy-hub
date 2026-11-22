package com.privacyhub.app

import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.export.BackupManager
import com.privacyhub.app.domain.model.NodeStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class NodePersistenceTest {
    @Test fun editedNodeKeepsIdentityAndHistory() {
        val original = NodeEntity(id = 42, projectId = 1, parentId = 7, title = "Old",
            description = "d", notes = "n", estimatedSessions = 4, completedSessions = 2,
            totalFocusSeconds = 600, status = NodeStatus.IN_PROGRESS, priority = 2)
        val edited = original.copy(title = "New", description = "d2", notes = "n2",
            colorArgb = 0xFFE3F2FD.toInt(), icon = "S", parentId = 9, updatedAt = original.updatedAt + 1)
        assertEquals(42L, edited.id)
        assertEquals(9L, edited.parentId!!) // hierarchy changes only when explicitly requested
        assertEquals(2, edited.completedSessions)
        assertEquals(600L, edited.totalFocusSeconds)
    }

    @Test fun backupRoundTripKeepsAppearanceAndRelationships() {
        val backup = BackupManager.Backup(
            version = 6,
            nodes = listOf(
                NodeEntity(id = 1, projectId = 1, title = "Root", colorArgb = 0xFFE8F5E9.toInt(), icon = "R"),
                NodeEntity(id = 2, projectId = 1, parentId = 1, title = "Child", description = "line 1\nline 2",
                    notes = "note", colorArgb = 0xFFFFF3E0.toInt(), icon = "C"),
            ),
            sessions = listOf(FocusSessionEntity(id = 9, projectId = 1, nodeId = 2, startTimestamp = 1L,
                plannedDurationSeconds = 1500, accumulatedSeconds = 1500, endTimestamp = 2L,
                actualDurationSeconds = 1500))
        )
        val back = BackupManager.deserialize(BackupManager.serialize(backup))!!
        assertEquals(6, back.version)
        assertEquals(0xFFE8F5E9.toInt(), back.nodes[0].colorArgb)
        assertEquals("R", back.nodes[0].icon)
        assertEquals(1L, back.nodes[1].parentId!!)
        assertEquals("line 1\nline 2", back.nodes[1].description)
        assertEquals(0xFFFFF3E0.toInt(), back.nodes[1].colorArgb)
        assertEquals(9L, back.sessions[0].id)
        assertEquals(2L, back.sessions[0].nodeId)
    }
}
