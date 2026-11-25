package com.privacyhub.app

import androidx.compose.ui.geometry.Offset
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.RelationshipConnector
import com.privacyhub.app.data.export.BackupManager
import com.privacyhub.app.domain.layout.ConnectorGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectorTest {
    private fun node(id: Long, x: Float, y: Float) = NodeEntity(
        id = id, projectId = 1, title = "N$id", positionX = x, positionY = y)
    private val a = node(1, 0f, 0f)
    private val b = node(2, 500f, 100f)
    private val c = RelationshipConnector(id = 1, projectId = 1, sourceNodeId = 1, targetNodeId = 2,
        label = "Influences")

    @Test fun rejectsSelfAndInvalidIds() {
        assertFalse(ConnectorGeometry.validEndpoints(1, 1))
        assertFalse(ConnectorGeometry.validEndpoints(0, 2))
        assertTrue(ConnectorGeometry.validEndpoints(1, 2))
    }

    @Test fun anchorsFaceTheOtherNode() {
        val pa = ConnectorGeometry.anchor(a, b, 0.5f)
        val pb = ConnectorGeometry.anchor(b, a, 0.5f)
        assertTrue(pa.x > pb.x - 1000f) // source attaches on its right side
        assertTrue(pa.x > a.positionX)
        assertTrue(pb.x < b.positionX)
    }

    @Test fun shapesProduceExpectedPaths() {
        assertEquals(2, ConnectorGeometry.points("straight", Offset.Zero, Offset(10f, 10f),
            Offset.Zero).size)
        assertEquals(3, ConnectorGeometry.points("angled", Offset.Zero, Offset(10f, 10f),
            Offset.Zero).size)
        assertTrue(ConnectorGeometry.points("curved", Offset.Zero, Offset(10f, 10f),
            Offset(3f, 7f)).size > 3)
    }

    @Test fun labelPositionInterpolatesAlongPath() {
        val start = Offset(0f, 0f); val end = Offset(100f, 100f)
        val mid = ConnectorGeometry.labelPoint("straight", start, end, Offset.Zero, 0.5f)
        assertEquals(50f, mid.x, 0.01f)
        assertEquals(50f, mid.y, 0.01f)
    }

    @Test fun hitDistanceMatchesPolyline() {
        val pts = listOf(Offset(0f, 0f), Offset(100f, 0f))
        assertEquals(5f, ConnectorGeometry.distance(pts, Offset(50f, 5f)), 0.01f)
    }

    @Test fun autoControlIsDeterministic() {
        val p = ConnectorGeometry.autoControl(Offset.Zero, Offset(100f, 0f))
        assertEquals(50f, p.x, 0.01f)
        assertTrue(p.y != 0f)
    }

    @Test fun backupRoundTripPreservesConnectorStyle() {
        val backup = BackupManager.Backup(connectors = listOf(c.copy(label = "Controls",
            lineShape = "angled", lineColor = 123, endArrow = "arrow")))
        val json = BackupManager.serialize(backup)
        val restored = BackupManager.deserialize(json)
        assertNotNull(restored)
        val loaded = restored!!.connectors.first()
        assertEquals("Controls", loaded.label)
        assertEquals("angled", loaded.lineShape)
        assertEquals(123, loaded.lineColor)
        assertEquals("arrow", loaded.endArrow)
    }
}
