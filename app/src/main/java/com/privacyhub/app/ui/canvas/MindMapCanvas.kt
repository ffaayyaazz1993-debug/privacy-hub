package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.abs
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.RelationshipConnector
import com.privacyhub.app.data.db.MindMapSummary
import com.privacyhub.app.domain.layout.ConnectorGeometry
import com.privacyhub.app.domain.layout.MindMapLayout
import com.privacyhub.app.domain.layout.ZoomMath
import com.google.gson.JsonParser

private const val TOUCH_SLOP = 20f
private const val DOUBLE_TAP_MS = 320L

private fun attachmentCount(n: NodeEntity): Int {
    val raw = n.attachments.trim()
    if (raw.isEmpty() || raw == "[]") return 0
    return try { JsonParser.parseString(raw).asJsonArray.size() } catch (_: Exception) { 0 }
}

private fun hitTest(screen: Offset, nodes: List<NodeEntity>, offset: Offset, scale: Float): Long? {
    val world = (screen - offset) / scale
    for (n in nodes.asReversed()) {
        if (MindMapLayout.nodeRect(n).contains(world)) return n.id
    }
    return null
}

private data class SummaryBracket(val rect: Rect, val sideRight: Boolean,
                                   val start: Offset, val end: Offset)

private fun summaryBracket(s: MindMapSummary, byId: Map<Long, com.privacyhub.app.data.db.NodeEntity>,
                           all: List<com.privacyhub.app.data.db.NodeEntity>,
                           offset: Offset, scale: Float): SummaryBracket? {
    val rects = s.members.mapNotNull { byId[it] }.map { screenRectLocal(it, offset, scale) }
    if (rects.isEmpty()) return null
    val padY = 18f * scale
    val rect = Rect(rects.minOf { it.left }, rects.minOf { it.top } - padY,
        rects.maxOf { it.right }, rects.maxOf { it.bottom } + padY)
    val parent = byId[s.parentNodeId]
    val parentCx = parent?.let { MindMapLayout.nodeRect(it).center.x * scale + offset.x } ?: rect.center.x
    val right = rect.center.x >= parentCx
    val gap = s.bracketGap * scale
    val x = if (right) rect.right + gap else rect.left - gap
    return SummaryBracket(rect, right, Offset(x, rect.top), Offset(x, rect.bottom))
}

private fun screenRectLocal(n: com.privacyhub.app.data.db.NodeEntity, offset: Offset, scale: Float): Rect {
    val r = MindMapLayout.nodeRect(n)
    return Rect(r.left * scale + offset.x, r.top * scale + offset.y,
        r.right * scale + offset.x, r.bottom * scale + offset.y)
}

private data class ConnectorHit(val id: Long, val kind: String) // source | target | control | line

private fun connectorScreenPoints(c: RelationshipConnector, byId: Map<Long, com.privacyhub.app.data.db.NodeEntity>,
                                  offset: Offset, scale: Float): List<Offset>? {
    val a = byId[c.sourceNodeId] ?: return null
    val b = byId[c.targetNodeId] ?: return null
    val p1 = ConnectorGeometry.anchor(a, b, c.sourceAnchor)
    val p2 = ConnectorGeometry.anchor(b, a, c.targetAnchor)
    val cp = ConnectorGeometry.control(p1, p2, c)
    return ConnectorGeometry.points(c.lineShape, p1, p2, cp).map { it * scale + offset }
}

private fun hitConnector(screen: Offset, connectors: List<RelationshipConnector>,
                         byId: Map<Long, com.privacyhub.app.data.db.NodeEntity>,
                         offset: Offset, scale: Float, selectedOnly: Boolean): ConnectorHit? {
    val ordered = if (selectedOnly) connectors.sortedByDescending { it.id } else connectors.asReversed()
    for (c in ordered) {
        if (selectedOnly && c.id != selectedOnlyId) continue
        val pts = connectorScreenPoints(c, byId, offset, scale) ?: continue
        if (selectedOnly) {
            if ((pts.first() - screen).getDistance() < 16f) return ConnectorHit(c.id, "source")
            if ((pts.last() - screen).getDistance() < 16f) return ConnectorHit(c.id, "target")
            val mid = pts[pts.size / 2]
            if ((mid - screen).getDistance() < 16f) return ConnectorHit(c.id, "control")
        }
        if (ConnectorGeometry.distance(pts, screen) < 14f) return ConnectorHit(c.id, "line")
    }
    return null
}

private var selectedOnlyId: Long = -1L

@Composable
fun MindMapCanvas(vm: CanvasViewModel, onNodeLongPress: (Long) -> Unit = {},
                  onNodeDoubleTap: (Long) -> Unit = {},
                  onConnectorDoubleTap: (Long) -> Unit = {},
                  onSummaryDoubleTap: (Long) -> Unit = {},
                  boundaryResizeTarget: Long? = null,
                  modifier: Modifier = Modifier) {
    val nodes by vm.nodes.collectAsStateWithLifecycle()
    val connectors by vm.connectors.collectAsStateWithLifecycle()
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val textMeasurer = rememberTextMeasurer()
    val nodeFill = MaterialTheme.colorScheme.surfaceVariant
    val summarySurface = MaterialTheme.colorScheme.surface
    val summaryOutline = MaterialTheme.colorScheme.outline
    val nodeText = MaterialTheme.colorScheme.onSurface
    val border = MaterialTheme.colorScheme.outline
    val selection = MaterialTheme.colorScheme.primary
    val edgeColor = MaterialTheme.colorScheme.outlineVariant
    val rootFill = MaterialTheme.colorScheme.primaryContainer
    val rootText = MaterialTheme.colorScheme.onPrimaryContainer
    val connectorColor = MaterialTheme.colorScheme.tertiary
    val labelBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val activeConnectorId = vm.selectedConnectorId
    val relMode = vm.relationshipMode
    val highlightedConnectors = vm.highlightedConnectorIds
    val highlightedNodes = vm.highlightedNodeIds
    val activeSummaryId = vm.selectedSummaryId
    val inSummaryMode = vm.summaryMode
    val inMultiSelectMode = vm.multiSelectMode
    val multiSelectedIds = vm.multiSelectedIds
    val summarySelectionIds = vm.summarySelection

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var fitted by remember { mutableStateOf(false) }
    var boundaryResizePreview by remember { mutableFloatStateOf(0f) }
    var boundaryHighlightId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(vm.loaded, viewport) {
        if (vm.loaded && !fitted && viewport != IntSize.Zero && nodes.isNotEmpty()) {
            vm.fitToScreen(viewport); fitted = true
        }
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { viewport = it; vm.viewportSize = it }
            .pointerInput(Unit) {
                var lastTapTime = 0L
                var lastTapNodeId = -1L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    selectedOnlyId = vm.selectedConnectorId ?: -1L
                    val byIdDown = vm.nodes.value.associateBy { it.id }
                    val connHit = hitConnector(down.position, vm.connectors.value, byIdDown,
                        vm.offset, vm.scale, vm.selectedConnectorId != null)
                    val activeSummary = vm.summaries.value.firstOrNull { it.id == vm.selectedSummaryId }
                    val activeBracket = activeSummary?.let {
                        summaryBracket(it, byIdDown, vm.nodes.value, vm.offset, vm.scale)
                    }
                    var scopeDrag: Pair<Long, String>? = when {
                        activeBracket != null && (activeBracket.start - down.position).getDistance() < 18f ->
                            activeSummary!!.id to "start"
                        activeBracket != null && (activeBracket.end - down.position).getDistance() < 18f ->
                            activeSummary!!.id to "end"
                        else -> null
                    }
                    var summaryHitId: Long? = null
                    if (scopeDrag == null) {
                        summaryHitId = vm.summaries.value.firstOrNull { sum ->
                            val b = summaryBracket(sum, byIdDown, vm.nodes.value, vm.offset, vm.scale)
                            b != null && down.position.y in b.rect.top - 12f..b.rect.bottom + 12f &&
                                abs(down.position.x - b.start.x) < 16f
                        }?.id
                    }
                    var handleDrag: ConnectorHit? = if (summaryHitId == null)
                        connHit?.takeIf { it.kind != "line" } else null
                    var boundaryResizeCorner: Pair<Long, Int>? = null
                    var boundaryStartPadding = 0f
                    val resizeNode = (boundaryResizeTarget ?: boundaryHighlightId)?.let { byIdDown[it] }
                    if (resizeNode != null && resizeNode.boundaryNote.isNotBlank() &&
                        connHit == null && scopeDrag == null && summaryHitId == null) {
                        boundaryStartPadding = resizeNode.boundaryPadding
                        boundaryResizePreview = boundaryStartPadding
                        val nr = screenRectLocal(resizeNode, vm.offset, vm.scale)
                        val pad = boundaryResizePreview * vm.scale
                        val br = Rect(nr.left - pad, nr.top - pad, nr.right + pad, nr.bottom + pad)
                        val corners = listOf(br.topLeft, br.topRight, br.bottomLeft, br.bottomRight)
                        val idx = corners.indexOfFirst { (it - down.position).getDistance() < 16f }
                        if (idx >= 0) boundaryResizeCorner = resizeNode.id to idx
                    }
                    var boundaryClickId: Long? = null
                    if (boundaryResizeCorner == null) {
                        boundaryClickId = byIdDown.values.firstOrNull { n ->
                            if (n.boundaryNote.isBlank()) false else {
                                val nr = screenRectLocal(n, vm.offset, vm.scale)
                                val pad = n.boundaryPadding * vm.scale
                                val br = Rect(nr.left - pad, nr.top - pad,
                                    nr.right + pad, nr.bottom + pad)
                                br.contains(down.position) && !nr.contains(down.position)
                            }
                        }?.id
                        if (boundaryClickId != null) {
                            boundaryResizePreview = byIdDown[boundaryClickId]?.boundaryPadding ?: 14f
                        }
                        boundaryHighlightId = boundaryClickId
                    }
                    var handleStart = down.position
                    var handleStartControl: Offset? = connHit?.let { hit ->
                        vm.connectors.value.firstOrNull { it.id == hit.id }?.let { Offset(it.controlDx, it.controlDy) }
                    }
                    var draggingId: Long? = if (connHit == null && summaryHitId == null &&
                        scopeDrag == null && boundaryResizeCorner == null &&
                        boundaryClickId == null) {
                        val hit = hitTest(down.position, vm.nodes.value, vm.offset, vm.scale)
                        if (vm.summaries.value.none { it.topicNodeId == hit }) hit else null
                    } else null
                    var startedNodeMove = false
                    var isDragging = false
                    var totalMove = 0f
                    var lastSingle = down.position
                    var longPressFired = false
                    var multiTouchActive = false
                    val prev = HashMap<PointerId, Offset>()
                    prev[down.id] = down.position
                    while (true) {
                        val event = withTimeoutOrNull(450L) { awaitPointerEvent() }
                        if (event == null) {
                            val id = draggingId
                            if (id != null && !isDragging && !longPressFired) {
                                if (vm.summaries.value.none { it.topicNodeId == id }) onNodeLongPress(id)
                                longPressFired = true
                            }
                            continue
                        }
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            multiTouchActive = true
                            val a = pressed[0]; val b = pressed[1]
                            val pa = prev[a.id]; val pb = prev[b.id]
                            if (pa != null && pb != null) {
                                val prevDist = (pb - pa).getDistance()
                                val curDist = (b.position - a.position).getDistance()
                                val zoom = if (prevDist > 1f) curDist / prevDist else 1f
                                val prevC = (pa + pb) / 2f
                                val curC = (a.position + b.position) / 2f
                                val old = vm.scale
                                val newScale = (old * zoom).coerceIn(0.2f, 3f)
                                val actual = newScale / old
                                vm.offset = ZoomMath.zoomOffset(curC, prevC, vm.offset, actual)
                                vm.scale = newScale
                            }
                            prev[a.id] = a.position; prev[b.id] = b.position
                            if (!startedNodeMove) draggingId = null
                            isDragging = true
                            pressed.forEach { it.consume() }
                        } else {
                            val c = pressed.first()
                            if (multiTouchActive) {
                                // One finger lifted after a pinch: restart the pan baseline at
                                // the remaining finger so the view does not jump on release.
                                multiTouchActive = false
                                lastSingle = c.position
                                prev[c.id] = c.position
                                c.consume()
                                continue
                            }
                            if (boundaryClickId != null) {
                                c.consume()
                                continue
                            }
                            if (boundaryResizeCorner != null) {
                                val corner = boundaryResizeCorner!!.second
                                val sx = if (corner == 0 || corner == 2) -1f else 1f
                                val sy = if (corner == 0 || corner == 1) -1f else 1f
                                val d = c.position - handleStart
                                val amount = (sx * d.x + sy * d.y) / (2f * vm.scale)
                                boundaryResizePreview = (boundaryStartPadding + amount).coerceIn(8f, 28f)
                                totalMove += d.getDistance()
                                isDragging = true
                                c.consume()
                                continue
                            }
                            if (scopeDrag != null) {
                                totalMove += (c.position - lastSingle).getDistance()
                                isDragging = true
                                lastSingle = c.position
                                c.consume()
                                continue
                            }
                            if (handleDrag != null) {
                                totalMove += (c.position - lastSingle).getDistance()
                                isDragging = true
                                lastSingle = c.position
                                c.consume()
                                continue
                            }
                            val delta = c.position - lastSingle
                            totalMove += delta.getDistance()
                            if (totalMove > TOUCH_SLOP) {
                                if (!isDragging) {
                                    isDragging = true
                                    if (draggingId != null) { vm.beginMove(); startedNodeMove = true }
                                }
                                val id = draggingId
                                if (id != null) vm.moveNode(id, delta / vm.scale)
                                else vm.offset = vm.offset + delta
                                c.consume()
                            }
                            lastSingle = c.position
                            prev[c.id] = c.position
                        }
                    }
                    if (boundaryResizeCorner != null) {
                        val id = boundaryResizeCorner!!.first
                        val node = vm.nodes.value.firstOrNull { it.id == id }
                        if (node != null) vm.updateNode(node.copy(boundaryPadding = boundaryResizePreview))
                        boundaryResizeCorner = null
                    }
                    if (startedNodeMove) draggingId?.let { vm.endMove(it) }
                    val scope = scopeDrag
                    if (scope != null && totalMove > TOUCH_SLOP) {
                        val steps = ((lastSingle.y - down.position.y) / (24f * vm.scale)).toInt()
                        if (steps != 0) vm.adjustSummaryScope(scope.first, scope.second, steps)
                    }
                    val handle = handleDrag
                    if (handle != null && totalMove > TOUCH_SLOP) {
                        val target = vm.connectors.value.firstOrNull { it.id == handle.id }
                        if (target != null) {
                            when (handle.kind) {
                                "source", "target" -> {
                                    val nodeId = hitTest(lastSingle, vm.nodes.value, vm.offset, vm.scale)
                                    if (nodeId != null && ConnectorGeometry.validEndpoints(
                                            if (handle.kind == "source") nodeId else target.sourceNodeId,
                                            if (handle.kind == "source") target.targetNodeId else nodeId)) {
                                        vm.updateConnector(if (handle.kind == "source")
                                            target.copy(sourceNodeId = nodeId) else target.copy(targetNodeId = nodeId))
                                    }
                                }
                                "control" -> {
                                    val start = handleStartControl ?: Offset.Zero
                                    val dx = (lastSingle.x - handleStart.x) / vm.scale
                                    val dy = (lastSingle.y - handleStart.y) / vm.scale
                                    vm.updateConnector(target.copy(controlDx = start.x + dx, controlDy = start.y + dy))
                                }
                            }
                        }
                    }
                    if (!isDragging && !longPressFired) {
                        val now = System.currentTimeMillis()
                        // Any fresh canvas tap clears the previous Summary selection;
                        // the branches below re-select it when the tap is on a Summary.
                        vm.selectedSummaryId = null
                        vm.summaryPanelOpen = false
                        if (summaryHitId != null) {
                            vm.selectedId = null
                            vm.selectedConnectorId = null
                            vm.selectedSummaryId = summaryHitId
                            vm.summaryPanelOpen = false
                        } else if (vm.multiSelectMode && !isDragging && !longPressFired) {
                            val nodeId = hitTest(down.position, vm.nodes.value, vm.offset, vm.scale)
                            if (nodeId != null) vm.toggleMultiSelected(nodeId)
                        } else if (vm.summaryMode && !isDragging && !longPressFired) {
                            val nodeId = hitTest(down.position, vm.nodes.value, vm.offset, vm.scale)
                            if (nodeId != null) vm.toggleSummarySelection(nodeId)
                        } else if (connHit != null) {
                            vm.selectedId = null
                            // Tap only selects/highlights the connector. Label editing and the
                            // relationship panel are reached through Edit, never directly here.
                            vm.selectedId = null
                            vm.selectedConnectorId = connHit.id
                            vm.summaryPanelOpen = false
                            vm.selectedSummaryId = null
                            lastTapNodeId = -connHit.id
                            lastTapTime = now
                        } else {
                            val id = hitTest(down.position, vm.nodes.value, vm.offset, vm.scale)
                            vm.selectedConnectorId = null
                            val sumAtNode = vm.summaries.value.firstOrNull { it.topicNodeId == id }
                            if (id != null && sumAtNode != null && id == lastTapNodeId &&
                                now - lastTapTime <= DOUBLE_TAP_MS) {
                                lastTapNodeId = -1L; lastTapTime = 0L
                                onSummaryDoubleTap(sumAtNode.id)
                            } else if (id != null && sumAtNode != null && !vm.connectMode) {
                                // Summary tap goes straight to its control panel.
                                vm.multiSelectMode = false
                                vm.summaryMode = false
                                vm.selectedId = null
                                vm.selectedConnectorId = null
                                vm.selectedSummaryId = sumAtNode.id
                                vm.summaryPanelOpen = false
                                lastTapNodeId = id; lastTapTime = now
                            } else if (id != null && vm.connectMode) {
                                vm.onCanvasNodeTap(id)
                            } else if (id != null && id == lastTapNodeId && now - lastTapTime <= DOUBLE_TAP_MS) {
                                lastTapNodeId = -1L; lastTapTime = 0L
                                onNodeDoubleTap(id)
                            } else {
                                lastTapNodeId = id ?: -1L
                                lastTapTime = now
                                vm.selectedId = id
                            }
                        }
                    } else {
                        lastTapNodeId = -1L; lastTapTime = 0L
                    }
                }
            }
    ) {
        val offset = vm.offset
        val scale = vm.scale
        val selectedId = vm.selectedId
        val byId = nodes.associateBy { it.id }
        val viewRect = Rect(0f, 0f, size.width, size.height)

        fun screenRect(n: NodeEntity): Rect {
            val r = MindMapLayout.nodeRect(n)
            return Rect(r.left * scale + offset.x, r.top * scale + offset.y, r.right * scale + offset.x, r.bottom * scale + offset.y)
        }
        fun visible(r: Rect): Boolean = r.overlaps(viewRect)

        // Summary brackets: grouped sibling topics, behind nodes and connector lines.
        for (sum in summaries) {
            val b = summaryBracket(sum, byId, nodes, offset, scale) ?: continue
            val dir = if (b.sideRight) 1f else -1f
            val midY = (b.start.y + b.end.y) / 2f
            val tip = 14f * scale
            val inward = 9f * scale
            val path = Path().apply {
                moveTo(b.start.x + dir * tip, b.start.y)
                cubicTo(b.start.x - dir * inward, b.start.y,
                    b.start.x - dir * inward, midY, b.start.x, midY)
                cubicTo(b.end.x - dir * inward, midY,
                    b.end.x - dir * inward, b.end.y, b.end.x + dir * tip, b.end.y)
            }
            val col = if (sum.id == activeSummaryId) selection
                      else if (sum.bracketColor != 0) Color(sum.bracketColor) else connectorColor
            drawPath(path, col.copy(alpha = if (sum.id == activeSummaryId) 1f else 0.85f),
                style = Stroke(width = (sum.bracketWidth * scale).coerceAtLeast(1.5f)))
            // Attach the summary topic to the brace midpoint (never a hierarchy edge).
            val topicRect = byId[sum.topicNodeId]?.let { screenRect(it) }
            if (topicRect != null) {
                val attachX = if (b.sideRight) topicRect.left else topicRect.right
                drawLine(col.copy(alpha = 0.8f), Offset(b.start.x, midY), Offset(attachX, midY),
                    (sum.bracketWidth * scale).coerceAtLeast(1.5f))
            }
            if (sum.id == activeSummaryId) {
                drawCircle(col, radius = 8f * scale, center = b.start)
                drawCircle(col, radius = 8f * scale, center = b.end)
            }
        }

        // Relationship connectors: independent links drawn behind hierarchy edges and nodes.
        for (c in connectors) {
            val pts = connectorScreenPoints(c, byId, offset, scale) ?: continue
            if (pts.none { visible(Rect(it - Offset(20f, 20f), it + Offset(20f, 20f))) }) continue
            val cp = if (pts.size > 2) pts[pts.size / 2] else (pts.first() + pts.last()) / 2f
            val path = Path().apply {
                when (c.lineShape) {
                    "straight" -> { moveTo(pts.first().x, pts.first().y); lineTo(pts.last().x, pts.last().y) }
                    "angled" -> {
                        moveTo(pts[0].x, pts[0].y); lineTo(pts[1].x, pts[1].y); lineTo(pts[2].x, pts[2].y)
                    }
                    else -> {
                        moveTo(pts.first().x, pts.first().y)
                        quadraticBezierTo(cp.x, cp.y, pts.last().x, pts.last().y)
                    }
                }
            }
            val selected = c.id == activeConnectorId
            val highlighted = relMode && c.id in highlightedConnectors
            if (highlighted) drawPath(path, color = selection.copy(alpha = 0.22f),
                style = Stroke(width = (c.lineWidth * scale + 8f).coerceAtLeast(7f))) // temporary glow
            val effect = when (c.linePattern) {
                "dashed" -> PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                "dotted" -> PathEffect.dashPathEffect(floatArrayOf(3f, 8f), 0f)
                else -> null
            }
            val stroke = Stroke(width = (c.lineWidth * scale *
                (if (selected) 1.6f else if (highlighted) 1.8f else 1f)).coerceAtLeast(1f),
                pathEffect = effect)
            drawPath(path, color = if (selected) selection else if (c.lineColor != 0) Color(c.lineColor) else connectorColor,
                style = stroke)
            fun arrow(at: Offset, from: Offset) {
                val dx = at.x - from.x; val dy = at.y - from.y
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val ux = dx / len; val uy = dy / len
                val size = 12f * scale
                val p1 = at - Offset(ux * size + uy * size * 0.6f, uy * size - ux * size * 0.6f)
                val p2 = at - Offset(ux * size - uy * size * 0.6f, uy * size + ux * size * 0.6f)
                drawLine(selection, p1, at, strokeWidth = 2f * scale)
                drawLine(selection, p2, at, strokeWidth = 2f * scale)
            }
            if (c.endArrow == "arrow" && pts.size > 1) arrow(pts.last(), pts[pts.size - 2])
            if (c.startArrow == "arrow" && pts.size > 1) arrow(pts.first(), pts[1])
            if (c.label.isNotBlank()) {
                val lp = ConnectorGeometry.labelPoint(c.lineShape,
                    pts.first(), pts.last(), cp, c.labelPosition)
                val textStyle = TextStyle(color = nodeText, fontSize = (12f * scale).coerceAtLeast(9f).sp)
                val measured = textMeasurer.measure(AnnotatedString(c.label), style = textStyle)
                drawRoundRect(color = labelBg,
                    topLeft = lp - Offset(measured.size.width / 2f + 8f, measured.size.height / 2f + 4f),
                    size = Size(measured.size.width + 16f, measured.size.height + 8f),
                    cornerRadius = CornerRadius(6f * scale))
                drawText(measured, topLeft = lp - Offset(measured.size.width / 2f, measured.size.height / 2f))
            }
            if (selected) {
                drawCircle(selection, radius = 9f * scale, center = pts.first())
                drawCircle(selection, radius = 9f * scale, center = pts.last())
                drawRect(selection, topLeft = cp - Offset(8f, 8f), size = Size(16f, 16f))
            }
        }

        val edgePath = Path()
        for (n in nodes) {
            val parent = n.parentId?.let { byId[it] } ?: continue
            if (parent.collapsed) continue
            val pr = screenRect(parent); val cr = screenRect(n)
            if (!visible(pr) && !visible(cr)) continue
            val dir = if (n.positionX >= parent.positionX) 1f else -1f
            val start = Offset(if (dir > 0) pr.right else pr.left, pr.center.y)
            val end = Offset(if (dir > 0) cr.left else cr.right, cr.center.y)
            val midX = (start.x + end.x) / 2
            edgePath.reset()
            edgePath.moveTo(start.x, start.y)
            edgePath.cubicTo(midX, start.y, midX, end.y, end.x, end.y)
            drawPath(edgePath, edgeColor, style = Stroke(width = (2f * scale).coerceAtLeast(1f)))
        }

        val activeBoundaryId = boundaryResizeTarget ?: boundaryHighlightId
        for (n in nodes) {
            val r = screenRect(n)
            if (!visible(r)) continue
            val boundaryLabel = n.boundaryNote.trim()
            val boundaryPad = (if (n.id == activeBoundaryId) boundaryResizePreview
                               else n.boundaryPadding) * scale
            val boundaryStroke = (n.boundaryThickness * scale).coerceAtLeast(1f)
            val boundaryInk = if (n.boundaryColor != 0) Color(n.boundaryColor) else Color(0xFFCCCCCC)
            if (boundaryLabel.isNotEmpty()) {
                val br = Rect(r.left - boundaryPad, r.top - boundaryPad,
                    r.right + boundaryPad, r.bottom + boundaryPad)
                val highlightedBoundary = n.id == boundaryHighlightId
                val boundaryDrawInk = if (highlightedBoundary) selection else boundaryInk
                drawRoundRect(color = boundaryDrawInk,
                    topLeft = Offset(br.left, br.top), size = br.size,
                    cornerRadius = CornerRadius(12f * scale, 12f * scale),
                    style = Stroke(width = if (highlightedBoundary)
                        (boundaryStroke + 2f).coerceAtLeast(3f) else boundaryStroke,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(8f * scale, 6f * scale), 0f)))
                if (n.id == activeBoundaryId) {
                    val handleR = (5f * scale).coerceAtLeast(4f)
                    listOf(br.topLeft, br.topRight, br.bottomLeft, br.bottomRight).forEach { h ->
                        drawCircle(selection, radius = handleR, center = h)
                        drawCircle(boundaryInk, radius = handleR,
                            center = h, style = Stroke(width = 1.5f))
                    }
                }
            }
            val isRoot = n.parentId == null
            val isSel = n.id == selectedId
            val corner = 10f * scale
            val sz = Size(r.width, r.height)
            val tl = Offset(r.left, r.top)
            val sumStyle = summaries.firstOrNull { it.topicNodeId == n.id }
            val isActiveSummary = sumStyle != null && sumStyle.id == activeSummaryId
            val fill = if (sumStyle != null) (if (sumStyle.topicFill != 0) Color(sumStyle.topicFill)
                       else summarySurface)
                       else if (n.colorArgb != 0) Color(n.colorArgb) else if (isRoot) rootFill else nodeFill
            drawRoundRect(color = fill, topLeft = tl, size = sz, cornerRadius = CornerRadius(corner, corner))
            val borderCol = if (isSel || isActiveSummary) selection
                else if (sumStyle != null) (if (sumStyle.topicBorder != 0)
                    Color(sumStyle.topicBorder) else summaryOutline) else border
            drawRoundRect(color = borderCol, topLeft = tl, size = sz,
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = if (isSel || isActiveSummary) 3.5f else if (sumStyle != null)
                    (sumStyle.topicBorderWidth * scale).coerceAtLeast(1f) else 1.5f))

            // Files attached to a node: teal ring around the topic + count badge.
            // Purely visual: hit-testing and every other decoration stay untouched.
            val attachCount = attachmentCount(n)
            if (attachCount > 0) {
                val attachmentInk = Color(0xFF00897B)
                val ringPad = 4f * scale
                drawRoundRect(color = attachmentInk,
                    topLeft = tl - Offset(ringPad, ringPad),
                    size = Size(r.width + ringPad * 2f, r.height + ringPad * 2f),
                    cornerRadius = CornerRadius(corner + 3f * scale, corner + 3f * scale),
                    style = Stroke(width = (2.5f * scale).coerceAtLeast(1.5f)))
                val badgeRadius = (10f * scale).coerceAtLeast(7f)
                val badgeCenter = Offset(r.right + ringPad, r.top - ringPad)
                drawCircle(attachmentInk, radius = badgeRadius, center = badgeCenter)
                drawCircle(Color.White, radius = badgeRadius, center = badgeCenter,
                    style = Stroke(width = 1.5f))
                val badgeText = if (attachCount > 9) "9+" else attachCount.toString()
                val badgeStyle = TextStyle(color = Color.White,
                    fontSize = (11f * scale).coerceAtLeast(8f).sp, fontWeight = FontWeight.Bold)
                val badgeLayout = textMeasurer.measure(AnnotatedString(badgeText), style = badgeStyle)
                drawText(badgeLayout, topLeft = Offset(
                    badgeCenter.x - badgeLayout.size.width / 2f,
                    badgeCenter.y - badgeLayout.size.height / 2f))
            }

            if (sumStyle != null) {
                drawRoundRect(color = connectorColor.copy(alpha = 0.5f),
                    topLeft = tl - Offset(3f, 3f), size = Size(r.width + 6f, r.height + 6f),
                    cornerRadius = CornerRadius(corner + 2f, corner + 2f), style = Stroke(width = 1.5f))
            }
            if (isActiveSummary) {
                drawRoundRect(color = selection,
                    topLeft = tl - Offset(7f, 7f), size = Size(r.width + 14f, r.height + 14f),
                    cornerRadius = CornerRadius(corner + 4f, corner + 4f), style = Stroke(width = 3f))
                drawCircle(color = selection, radius = 10f * scale,
                    center = Offset(r.right - 2f, r.top + 2f))
            }
            if (inMultiSelectMode && n.id in multiSelectedIds) {
                drawRoundRect(color = connectorColor,
                    topLeft = tl - Offset(6f, 6f), size = Size(r.width + 12f, r.height + 12f),
                    cornerRadius = CornerRadius(corner + 4f, corner + 4f), style = Stroke(width = 3f))
                drawCircle(color = connectorColor, radius = 10f * scale,
                    center = Offset(r.right - 2f, r.top + 2f))
            }
            if (inSummaryMode && n.id in summarySelectionIds) {
                drawRoundRect(color = selection,
                    topLeft = tl - Offset(5f, 5f), size = Size(r.width + 10f, r.height + 10f),
                    cornerRadius = CornerRadius(corner + 3f, corner + 3f), style = Stroke(width = 2.5f))
            }
            if (relMode && n.id in highlightedNodes && !isSel) {
                drawRoundRect(color = selection.copy(alpha = 0.75f),
                    topLeft = tl - Offset(4f, 4f), size = Size(r.width + 8f, r.height + 8f),
                    cornerRadius = CornerRadius(corner + 2f, corner + 2f),
                    style = Stroke(width = 2.5f))
            }
            drawCircle(statusColor(n.status), radius = 4f * scale, center = Offset(r.left + 10f * scale, r.center.y))
            val label = MindMapLayout.nodeLabel(n)
            val lines = MindMapLayout.nodeLines(label)
            val maxW = (r.width - 26f * scale).toInt().coerceAtLeast(1)
            val layout = textMeasurer.measure(
                AnnotatedString(label),
                style = TextStyle(
                    color = if (sumStyle != null && sumStyle.textColor != 0) Color(sumStyle.textColor)
                            else if (isRoot) rootText else nodeText,
                    fontSize = ((sumStyle?.textSize ?: 13f) * scale).sp,
                    fontWeight = if (isRoot || sumStyle?.bold == true) FontWeight.Bold else FontWeight.Normal),
                constraints = Constraints(maxWidth = maxW), maxLines = lines, overflow = TextOverflow.Ellipsis,
            )
            drawText(layout, topLeft = Offset(r.center.x - layout.size.width / 2 + 4f * scale, r.center.y - layout.size.height / 2))
            if (boundaryLabel.isNotEmpty()) {
                val tagStyle = TextStyle(color = Color.White,
                    fontSize = (n.boundaryTextSize * scale).sp, fontWeight = FontWeight.Bold)
                val tagText = textMeasurer.measure(AnnotatedString(boundaryLabel), style = tagStyle)
                val tagW = (tagText.size.width + 16f * scale).coerceAtLeast(40f * scale)
                val tagH = (n.boundaryTextSize + 9f) * scale
                val tagLeft = r.center.x - tagW / 2
                val tagTop = r.top - boundaryPad - tagH / 2
                val tagInk = if (n.boundaryColor != 0) Color(n.boundaryColor) else Color(0xFF2C3E50)
                drawRoundRect(color = tagInk,
                    topLeft = Offset(tagLeft, tagTop), size = Size(tagW, tagH),
                    cornerRadius = CornerRadius(5f * scale, 5f * scale))
                drawText(tagText, topLeft = Offset(tagLeft + 8f * scale,
                    tagTop + (tagH - tagText.size.height) / 2f))
            }
            if (n.collapsed && vm.childrenOf(n.id).isNotEmpty()) {
                val bx = if (n.positionX >= 0) r.right else r.left
                drawCircle(selection, radius = 8f * scale, center = Offset(bx, r.center.y))
            }
        }
    }
}

/** Separate Zen pop-up: only the central topic and its direct children, drawn as a mini map. */
@Composable
fun ZenWindow(root: NodeEntity, children: List<NodeEntity>, onDismiss: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val rootFill = MaterialTheme.colorScheme.primaryContainer
    val rootInk = MaterialTheme.colorScheme.onPrimaryContainer
    val nodeFill = MaterialTheme.colorScheme.surfaceVariant
    val nodeInk = MaterialTheme.colorScheme.onSurface
    val borderInk = MaterialTheme.colorScheme.outline
    val edgeInk = MaterialTheme.colorScheme.outlineVariant
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Zen mode", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Zen mode")
                    }
                }
                Text("${children.size} child node(s)", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Canvas(Modifier.fillMaxWidth().height(300.dp)) {
                    val all = listOf(root) + children
                    val b = MindMapLayout.bounds(all) ?: return@Canvas
                    val pad = 40f
                    val sx = (size.width - 32f) / (b.width + pad)
                    val sy = (size.height - 32f) / (b.height + pad)
                    val zoom = minOf(sx, sy).coerceIn(0.2f, 1.2f)
                    val center = Offset(b.left + b.width / 2f, b.top + b.height / 2f)
                    val origin = Offset(size.width / 2f, size.height / 2f) - center * zoom
                    fun rect(n: NodeEntity): Rect {
                        val r = MindMapLayout.nodeRect(n)
                        return Rect(r.left * zoom + origin.x, r.top * zoom + origin.y,
                            r.right * zoom + origin.x, r.bottom * zoom + origin.y)
                    }
                    val rr = rect(root)
                    children.forEach { c ->
                        val cr = rect(c)
                        val rightward = cr.center.x >= rr.center.x
                        val start = if (rightward) rr.right else rr.left
                        val end = if (rightward) cr.left else cr.right
                        val mid = (start + end) / 2f
                        val path = Path().apply {
                            moveTo(start, rr.center.y)
                            cubicTo(mid, rr.center.y, mid, cr.center.y, end, cr.center.y)
                        }
                        drawPath(path, edgeInk, style = Stroke(width = 2f))
                    }
                    all.forEach { n ->
                        val r = rect(n)
                        val isRoot = n.id == root.id
                        val corner = CornerRadius(10f)
                        drawRoundRect(color = if (isRoot) rootFill else nodeFill,
                            topLeft = r.topLeft, size = r.size, cornerRadius = corner)
                        drawRoundRect(color = if (isRoot) rootInk else borderInk,
                            topLeft = r.topLeft, size = r.size, cornerRadius = corner,
                            style = Stroke(width = if (isRoot) 2.5f else 1.5f))
                        val style = TextStyle(color = if (isRoot) rootInk else nodeInk,
                            fontSize = 12.sp,
                            fontWeight = if (isRoot) FontWeight.Bold else FontWeight.Normal)
                        val text = measurer.measure(AnnotatedString(MindMapLayout.nodeLabel(n)),
                            style = style,
                            constraints = Constraints(maxWidth = (r.width - 12f).toInt().coerceAtLeast(1)),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        drawText(text, topLeft = Offset(r.center.x - text.size.width / 2f,
                            r.center.y - text.size.height / 2f))
                    }
                }
            }
        }
    }
}
