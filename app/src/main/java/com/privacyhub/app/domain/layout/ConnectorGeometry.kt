package com.privacyhub.app.domain.layout

import androidx.compose.ui.geometry.Offset
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.RelationshipConnector
import kotlin.math.abs
import kotlin.math.hypot

/** Pure geometry for relationship connectors. No Android view or Compose UI dependencies. */
object ConnectorGeometry {
    /** Attachment point on a node boundary facing the other endpoint. Anchor in 0..1. */
    fun anchor(source: NodeEntity, other: NodeEntity, anchor: Float): Offset {
        val r = MindMapLayout.nodeRect(source)
        val o = MindMapLayout.nodeRect(other)
        val t = anchor.coerceIn(0f, 1f)
        val dx = o.center.x - r.center.x
        val dy = o.center.y - r.center.y
        return if (abs(dx) >= abs(dy)) {
            val x = if (dx >= 0) r.right else r.left
            Offset(x, r.top + r.height * t)
        } else {
            val y = if (dy >= 0) r.bottom else r.top
            Offset(r.left + r.width * t, y)
        }
    }

    /** Automatic curved control offset: perpendicular to the endpoint line, world-space. */
    fun autoControl(a: Offset, b: Offset): Offset {
        val mx = (a.x + b.x) / 2
        val my = (a.y + b.y) / 2
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        return Offset(mx - dy / len * 70f, my + dx / len * 70f)
    }

    fun control(a: Offset, b: Offset, c: RelationshipConnector): Offset {
        val auto = autoControl(a, b)
        return if (c.controlDx == 0f && c.controlDy == 0f) auto
        else Offset(auto.x + c.controlDx, auto.y + c.controlDy)
    }

    /** Sampled path points (world coordinates) used for drawing and hit-testing. */
    fun points(shape: String, a: Offset, b: Offset, control: Offset, samples: Int = 24): List<Offset> {
        return when (shape) {
            "straight" -> listOf(a, b)
            "angled" -> listOf(a, Offset(b.x, a.y), b)
            else -> (0..samples).map { i ->
                val t = i / samples.toFloat()
                val u = 1f - t
                Offset(
                    u * u * a.x + 2 * u * t * control.x + t * t * b.x,
                    u * u * a.y + 2 * u * t * control.y + t * t * b.y
                )
            }
        }
    }

    fun labelPoint(shape: String, a: Offset, b: Offset, control: Offset, position: Float): Offset {
        val pts = points(shape, a, b, control)
        val i = (pts.size - 1) * position.coerceIn(0f, 1f)
        val lo = i.toInt()
        val hi = (lo + 1).coerceAtMost(pts.size - 1)
        val f = i - lo
        return Offset(pts[lo].x + (pts[hi].x - pts[lo].x) * f,
            pts[lo].y + (pts[hi].y - pts[lo].y) * f)
    }

    /** Shortest distance from p to the polyline; used for connector tap selection. */
    fun distance(points: List<Offset>, p: Offset): Float {
        var best = Float.MAX_VALUE
        for (i in 1 until points.size) {
            val a = points[i - 1]; val b = points[i]
            val vx = b.x - a.x; val vy = b.y - a.y
            val len2 = vx * vx + vy * vy
            val t = if (len2 == 0f) 0f else ((p.x - a.x) * vx + (p.y - a.y) * vy) / len2
            val tt = t.coerceIn(0f, 1f)
            best = minOf(best, hypot(p.x - (a.x + vx * tt), p.y - (a.y + vy * tt)))
        }
        return best
    }

    fun validEndpoints(a: Long, b: Long): Boolean = a != b && a > 0 && b > 0
}
