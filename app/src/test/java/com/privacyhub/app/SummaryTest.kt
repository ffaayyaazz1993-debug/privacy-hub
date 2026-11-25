package com.privacyhub.app

import com.privacyhub.app.data.db.MindMapSummary
import com.privacyhub.app.data.export.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTest {
    private val summary = MindMapSummary(id = 7, projectId = 1, parentNodeId = 2,
        topicNodeId = 9, memberIds = "3,4,5").copy(
        bracketShape = "angled", bracketColor = 123, bracketWidth = 4f, bold = true)

    @Test fun memberIdsParseInOrder() {
        assertEquals(listOf(3L, 4L, 5L), summary.members)
        assertTrue(summary.copy(memberIds = "").members.isEmpty())
    }

    @Test fun backupRoundTripPreservesSummary() {
        val json = BackupManager.serialize(BackupManager.Backup(summaries = listOf(summary)))
        val restored = BackupManager.deserialize(json)
        assertNotNull(restored)
        val s = restored!!.summaries.first()
        assertEquals(listOf(3L, 4L, 5L), s.members)
        assertEquals("angled", s.bracketShape)
        assertEquals(123, s.bracketColor)
        assertTrue(s.bold)
    }

    @Test fun olderBackupsStillLoadWithoutSummaries() {
        val json = """{"version":8,"projects":[],"nodes":[]}"""
        val restored = BackupManager.deserialize(json)
        assertNotNull(restored)
        assertTrue(restored!!.summaries.isEmpty())
    }
}
