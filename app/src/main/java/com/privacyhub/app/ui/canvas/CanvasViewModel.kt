package com.privacyhub.app.ui.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.RelationshipConnector
import com.privacyhub.app.data.db.MindMapSummary
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.layout.MindMapLayout
import com.privacyhub.app.domain.layout.ConnectorGeometry
import com.privacyhub.app.domain.model.NodeStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Authoritative canvas selection seeds Summary selection; roots are not summarisable. */
internal fun seedSummarySelection(
    selectedId: Long?,
    nodes: List<NodeEntity>,
    preselected: Set<Long> = emptySet()
): Set<Long> {
    val candidates = preselected + listOfNotNull(selectedId)
    return candidates.filterTo(LinkedHashSet()) { id ->
        nodes.any { it.id == id && it.parentId != null }
    }
}

class CanvasViewModel(private val repo: FocusMapRepository, val projectId: Long) : ViewModel() {
    val project: StateFlow<ProjectEntity?> = repo.projects.observe(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val projectSessions: StateFlow<List<FocusSessionEntity>> = repo.sessions.observeByProject(projectId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _nodes = MutableStateFlow<List<NodeEntity>>(emptyList())
    val nodes: StateFlow<List<NodeEntity>> = _nodes

    private val _connectors = MutableStateFlow<List<RelationshipConnector>>(emptyList())
    val connectors: StateFlow<List<RelationshipConnector>> = _connectors

    private val _summaries = MutableStateFlow<List<MindMapSummary>>(emptyList())
    val summaries: StateFlow<List<MindMapSummary>> = _summaries

    var connectMode by mutableStateOf(false)       // Relationship connector tool active
    var connectFrom by mutableStateOf<Long?>(null) // first endpoint chosen in connect mode
    var selectedConnectorId by mutableStateOf<Long?>(null)

    var multiSelectMode by mutableStateOf(false)
    var multiSelectedIds by mutableStateOf<Set<Long>>(emptySet())

    var summaryMode by mutableStateOf(false)
    var summarySelection by mutableStateOf<Set<Long>>(emptySet())
    var selectedSummaryId by mutableStateOf<Long?>(null)
    var summaryPanelOpen by mutableStateOf(false)

    // Temporary relationship-mode highlighting. Never changes saved connector styles.
    var relationshipMode by mutableStateOf(false)
    var highlightedConnectorIds by mutableStateOf<Set<Long>>(emptySet())
    var highlightedNodeIds by mutableStateOf<Set<Long>>(emptySet())

    fun connectorsFor(nodeId: Long): List<RelationshipConnector> = _connectors.value.filter {
        it.sourceNodeId == nodeId || it.targetNodeId == nodeId
    }

    fun enterRelationshipMode(nodeId: Long?) {
        if (nodeId == null) return
        val attached = connectorsFor(nodeId)
        highlightedConnectorIds = attached.map { it.id }.toSet()
        highlightedNodeIds = buildSet {
            add(nodeId)
            attached.forEach { add(it.sourceNodeId); add(it.targetNodeId) }
        }
        relationshipMode = true
    }

    fun exitRelationshipMode() {
        relationshipMode = false
        highlightedConnectorIds = emptySet()
        highlightedNodeIds = emptySet()
    }

    fun clearHighlightIfUnrelated(nodeId: Long?) {
        if (relationshipMode && nodeId != null && nodeId !in highlightedNodeIds) exitRelationshipMode()
    }

    var offset by mutableStateOf(Offset.Zero)
    var scale by mutableStateOf(1f)
    var selectedId by mutableStateOf<Long?>(null)
    var loaded by mutableStateOf(false)
    var viewportSize by mutableStateOf(IntSize.Zero)
    var undoCount by mutableStateOf(0)
    var redoCount by mutableStateOf(0)

    private val undoStack = ArrayDeque<List<NodeEntity>>()
    private val redoStack = ArrayDeque<List<NodeEntity>>()

    init {
        viewModelScope.launch {
            _nodes.value = repo.nodes.getByProject(projectId)
            loaded = true
        }
        viewModelScope.launch {
            repo.connectors.observeByProject(projectId).collect { _connectors.value = it }
        }
        viewModelScope.launch {
            repo.summaries.observeByProject(projectId).collect {
                _summaries.value = it
                repositionSummaryTopics()
            }
        }
    }

    val selectedNode: NodeEntity? get() = _nodes.value.find { it.id == selectedId }
    fun childrenOf(id: Long): List<NodeEntity> = _nodes.value.filter { it.parentId == id }
    fun isCollapsedWithChildren(n: NodeEntity): Boolean = n.collapsed && childrenOf(n.id).isNotEmpty()

    private fun syncCounts() { undoCount = undoStack.size; redoCount = redoStack.size }
    private fun pushUndo() {
        undoStack.addLast(_nodes.value.map { it.copy() })
        if (undoStack.size > 60) undoStack.removeFirst()
        redoStack.clear(); syncCounts()
    }


    /** Place a summary topic beside the group, pushed outward until it clears other topics. */
    private fun summaryTopicX(left: Float, right: Float, cy: Float, parentCx: Float,
                              topic: NodeEntity, others: List<NodeEntity>): Float {
        val rightSide = (left + right) / 2f >= parentCx
        var x = if (rightSide) right + 240f else left - 240f
        repeat(12) {
            val r = MindMapLayout.nodeRect(topic.copy(positionX = x, positionY = cy))
            if (others.none { r.overlaps(MindMapLayout.nodeRect(it)) }) return x
            x += if (rightSide) 90f else -90f
        }
        return x
    }
    /** Keep detached summary topics beside their member group, including migrated records. */
    private fun repositionSummaryTopics() {
        val byId = _nodes.value.associateBy { it.id }
        _summaries.value.forEach { s ->
            val topic = byId[s.topicNodeId] ?: return@forEach
            if (!topic.isSummaryTopic) return@forEach
            val rects = s.members.mapNotNull { byId[it] }.map { MindMapLayout.nodeRect(it) }
            if (rects.isEmpty()) return@forEach
            val left = rects.minOf { it.left }; val right = rects.maxOf { it.right }
            val cy = rects.map { it.center.y }.average().toFloat()
            val parentCx = byId[s.parentNodeId]?.let { MindMapLayout.nodeRect(it).center.x }
                ?: (left + right) / 2f
            val x = summaryTopicX(left, right, cy, parentCx, topic,
                _nodes.value.filter { it.id != topic.id })
            if (topic.positionX != x || topic.positionY != cy) {
                val moved = topic.copy(positionX = x, positionY = cy)
                _nodes.value = _nodes.value.map { if (it.id == topic.id) moved else it }
                viewModelScope.launch { repo.nodes.update(moved) }
            }
        }
    }
    private suspend fun reload() { _nodes.value = repo.nodes.getByProject(projectId) }

    fun addChild(parentId: Long) {
        val parent = _nodes.value.find { it.id == parentId } ?: return
        pushUndo()
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sibCount = childrenOf(parentId).size
            val dir = if (parent.positionX < 0) -1f else 1f
            val id = repo.nodes.insert(
                NodeEntity(
                    projectId = projectId, parentId = parentId, title = "New idea",
                    positionX = parent.positionX + dir * MindMapLayout.H_GAP,
                    positionY = parent.positionY + (sibCount - 1) * 55f,
                    createdAt = now, updatedAt = now,
                )
            )
            if (parent.collapsed) repo.nodes.update(parent.copy(collapsed = false))
            reload(); selectedId = id
        }
    }

    fun addSibling(nodeId: Long) {
        val n = _nodes.value.find { it.id == nodeId } ?: return
        if (n.parentId == null) { addChild(n.id); return }
        pushUndo()
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = repo.nodes.insert(
                NodeEntity(
                    projectId = projectId, parentId = n.parentId, title = "New idea",
                    positionX = n.positionX, positionY = n.positionY + MindMapLayout.NODE_H + MindMapLayout.V_GAP,
                    createdAt = now, updatedAt = now,
                )
            )
            reload(); selectedId = id
        }
    }

    fun addBranch() {
        val target = selectedId ?: _nodes.value.firstOrNull { it.parentId == null }?.id ?: return
        addChild(target)
    }

    fun deleteNode(nodeId: Long, keepChildren: Boolean = false) {
        val summary = _summaries.value.firstOrNull { it.topicNodeId == nodeId }
        if (summary != null) { deleteSummary(summary.id); return }
        pushUndo()
        viewModelScope.launch {
            if (keepChildren) repo.deleteNodeKeepChildren(nodeId) else repo.deleteNodeSubtree(nodeId)
            val affected = _summaries.value.filter { nodeId in it.members }
            affected.forEach { s ->
                val remaining = s.members - nodeId
                if (remaining.isEmpty()) repo.summaries.deleteById(s.id)
                else repo.summaries.update(s.copy(memberIds = remaining.joinToString(",")))
            }
            _summaries.value = _summaries.value.filterNot { s -> nodeId in s.members && s.members - nodeId == emptyList<Long>() }
            if (selectedId == nodeId) selectedId = null
            reload()
        }
    }

    fun renameNode(nodeId: Long, title: String) {
        val n = _nodes.value.find { it.id == nodeId } ?: return
        if (title.isBlank() || title == n.title) return
        pushUndo()
        viewModelScope.launch { repo.nodes.update(n.copy(title = title.trim(), updatedAt = System.currentTimeMillis())); reload() }
    }

    fun updateNode(updated: NodeEntity) {
        pushUndo()
        viewModelScope.launch { repo.nodes.update(updated.copy(updatedAt = System.currentTimeMillis())); reload() }
    }

    fun toggleCollapse(nodeId: Long) {
        val n = _nodes.value.find { it.id == nodeId } ?: return
        pushUndo()
        viewModelScope.launch { repo.nodes.update(n.copy(collapsed = !n.collapsed)); reload() }
    }

    // ---- drag (undo snapshot once at start; persist at end) ----
    private var dragSummaryTopicIds = emptySet<Long>()

    fun beginMove() { pushUndo(); dragSummaryTopicIds = emptySet() }
    fun moveNode(nodeId: Long, worldDelta: Offset) {
        // Summary label is not independently draggable; it follows its grouped topic.
        if (_nodes.value.firstOrNull { it.id == nodeId }?.isSummaryTopic == true) return
        val attached = _summaries.value.filter { nodeId in it.members }.map { it.topicNodeId }.toSet()
        dragSummaryTopicIds = attached
        _nodes.value = _nodes.value.map {
            if (it.id == nodeId || it.id in attached)
                it.copy(positionX = it.positionX + worldDelta.x, positionY = it.positionY + worldDelta.y)
            else it
        }
    }
    fun endMove(nodeId: Long) {
        val ids = setOf(nodeId) + dragSummaryTopicIds
        val moved = _nodes.value.filter { it.id in ids }
        dragSummaryTopicIds = emptySet()
        viewModelScope.launch {
            moved.forEach { repo.nodes.update(it.copy(updatedAt = System.currentTimeMillis())) }
        }
    }

    fun autoArrange() {
        pushUndo()
        val pos = MindMapLayout.arrange(_nodes.value.filterNot { it.isSummaryTopic })
        viewModelScope.launch {
            _nodes.value.forEach { n -> pos[n.id]?.let { repo.nodes.update(n.copy(positionX = it.x, positionY = it.y)) } }
            reload()
            repositionSummaryTopics()
            requestFit()
        }
    }

    fun requestFit() { fitToScreen(viewportSize) }

    fun zoomBy(factor: Float) {
        val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
        val old = scale
        val newScale = (old * factor).coerceIn(0.2f, 3f)
        val actual = newScale / old
        offset = center - (center - offset) * actual
        scale = newScale
    }
    fun zoomIn() { zoomBy(1.25f) }
    fun zoomOut() { zoomBy(0.8f) }

    fun fitToScreen(viewport: IntSize) {
        val b = MindMapLayout.bounds(_nodes.value) ?: return
        if (viewport.width == 0 || viewport.height == 0) return
        val pad = 80f
        val sx = viewport.width / (b.width + pad)
        val sy = viewport.height / (b.height + pad)
        scale = minOf(sx, sy).coerceIn(0.2f, 1.6f)
        val center = Offset(b.left + b.width / 2, b.top + b.height / 2)
        offset = Offset(viewport.width / 2f, viewport.height / 2f) - center * scale
    }

    private suspend fun applySnapshot(snap: List<NodeEntity>) {
        val current = repo.nodes.getByProject(projectId)
        val snapIds = snap.map { it.id }.toSet()
        val curIds = current.map { it.id }.toSet()
        current.filter { it.id !in snapIds }.forEach { repo.nodes.deleteById(it.id) }
        snap.forEach { s -> if (s.id in curIds) repo.nodes.update(s) else repo.nodes.insert(s) }
        reload()
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_nodes.value.map { it.copy() })
        viewModelScope.launch { applySnapshot(snap); syncCounts() }
    }
    fun redo() {
        val snap = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_nodes.value.map { it.copy() })
        viewModelScope.launch { applySnapshot(snap); syncCounts() }
    }

    fun setStatus(nodeId: Long, status: NodeStatus) {
        val n = _nodes.value.find { it.id == nodeId } ?: return
        updateNode(n.copy(status = status))
    }

    // ---- Relationship connectors (independent of hierarchy) ----

    fun startConnect(first: Long? = null) {
        connectMode = true
        connectFrom = first
        selectedConnectorId = null
    }

    fun cancelConnect() { connectMode = false; connectFrom = null }

    /** Called by the canvas on every node tap while the connector tool is active. */
    fun onCanvasNodeTap(id: Long) {
        if (!connectMode) return
        val first = connectFrom
        if (first == null) { connectFrom = id; return }
        if (!ConnectorGeometry.validEndpoints(first, id)) { cancelConnect(); return }
        val existing = _connectors.value.firstOrNull {
            (it.sourceNodeId == first && it.targetNodeId == id ||
                it.sourceNodeId == id && it.targetNodeId == first) && it.label.isBlank()
        }
        if (existing != null) {
            selectedConnectorId = existing.id
            cancelConnect()
            return
        }
        viewModelScope.launch {
            val newId = repo.connectors.insert(RelationshipConnector(
                projectId = projectId, sourceNodeId = first, targetNodeId = id))
            selectedConnectorId = newId
        }
        cancelConnect()
    }

    fun updateConnector(c: RelationshipConnector) {
        val next = c.copy(updatedAt = System.currentTimeMillis())
        // Update UI state synchronously so the canvas redraws while the panel is still open.
        _connectors.value = _connectors.value.map { if (it.id == next.id) next else it }
        viewModelScope.launch { repo.connectors.update(next) }
    }

    fun deleteConnector(id: Long) {
        _connectors.value = _connectors.value.filterNot { it.id == id }
        highlightedConnectorIds = highlightedConnectorIds - id
        viewModelScope.launch { repo.connectors.deleteById(id) }
        selectedConnectorId = null
    }


    // ---- Multi-node selector (independent of Summary) ----

    fun toggleMultiSelectMode() {
        multiSelectMode = !multiSelectMode
        if (multiSelectMode && multiSelectedIds.isEmpty())
            multiSelectedIds = seedSummarySelection(selectedId, _nodes.value)
    }

    fun toggleMultiSelected(id: Long) {
        if (!multiSelectMode) return
        val node = _nodes.value.firstOrNull { it.id == id } ?: return
        if (node.parentId == null) return // central topic and summary labels are not selectable
        multiSelectedIds = if (id in multiSelectedIds) multiSelectedIds - id else multiSelectedIds + id
    }

    fun clearMultiSelection() { multiSelectedIds = emptySet() }
    // ---- Mind map summaries (independent of connectors and hierarchy) ----

    fun toggleSummaryMode() {
        summaryMode = !summaryMode
        summarySelection = if (summaryMode)
            seedSummarySelection(selectedId, _nodes.value, multiSelectedIds) else emptySet()
        selectedConnectorId = null
    }

    fun toggleSummarySelection(id: Long) {
        if (!summaryMode) return
        val node = _nodes.value.firstOrNull { it.id == id } ?: return
        if (node.parentId == null) return // roots cannot be summarised
        summarySelection = if (id in summarySelection) summarySelection - id else summarySelection + id
    }

    /** Creates one summary per eligible sibling group. Returns a user-facing result message. */
    suspend fun createSummariesFromSelection(): String {
        if (summarySelection.size < 1) return "Select at least one topic."
        val chosen = _nodes.value.filter { it.id in summarySelection && it.parentId != null }
        if (chosen.size != summarySelection.size) return "The central topic cannot be summarised."
        val groups = chosen.groupBy { it.parentId }
        var created = 0
        val skipped = mutableListOf<String>()
        for ((parent, members) in groups) {
            val parentId = parent ?: continue
            val siblings = _nodes.value.filter { it.parentId == parentId }
                .sortedWith(compareBy({ it.positionY }, { it.positionX }))
            val indices = members.map { siblings.indexOf(it) }
            if (indices.any { it < 0 }) { skipped += "unknown sibling order"; continue }
            // Selected siblings may be non-adjacent: one summary still groups exactly those topics.
            val inRange = indices.sorted().map { siblings[it] }
            val rects = inRange.map { MindMapLayout.nodeRect(it) }
            val cy = rects.map { it.center.y }.average().toFloat()
            val left = rects.minOf { it.left }; val right = rects.maxOf { it.right }
            val parentCx = MindMapLayout.nodeRect(_nodes.value.first { it.id == parentId }).center.x
            val base = NodeEntity(projectId = projectId, parentId = null, isSummaryTopic = true,
                title = "", positionY = cy)
            // Detached, typed summary topic placed beyond the brace, never on top of a topic.
            val topic = base.copy(positionX = summaryTopicX(left, right, cy, parentCx,
                base.copy(positionX = 0f), _nodes.value))
            val topicNodeId = repo.nodes.insert(topic)
            // Keep canvas state in sync immediately; a Room Flow restart is not enough.
            _nodes.value = _nodes.value + topic.copy(id = topicNodeId)
            val summary = MindMapSummary(projectId = projectId, parentNodeId = parentId,
                topicNodeId = topicNodeId, text = "",
                memberIds = inRange.map { it.id }.joinToString(","))
            val summaryId = repo.summaries.insert(summary)
            _summaries.value = _summaries.value + summary.copy(id = summaryId)
            selectedSummaryId = summaryId
            summaryPanelOpen = true // open once for entering the text right after creation
            created++
        }
        summaryMode = false
        summarySelection = emptySet()
        return when {
            created == 0 -> "Invalid selection: ${skipped.distinct().joinToString("; ")}"
            skipped.isNotEmpty() -> "$created summary created; skipped ${skipped.distinct().joinToString("; ")}"
            else -> "$created summary created. Write its text below."
        }
    }

    fun updateSummary(s: MindMapSummary) {
        val next = s.copy(updatedAt = System.currentTimeMillis())
        _summaries.value = _summaries.value.map { if (it.id == next.id) next else it }
        viewModelScope.launch { repo.summaries.update(next) }
    }

    fun setSummaryText(summaryId: Long, text: String) {
        val s = _summaries.value.firstOrNull { it.id == summaryId } ?: return
        val topicId = s.topicNodeId
        val node = _nodes.value.firstOrNull { it.id == topicId } ?: return
        updateSummary(s.copy(text = text))
        _nodes.value = _nodes.value.map { if (it.id == topicId) it.copy(title = text) else it }
        viewModelScope.launch { repo.nodes.update(node.copy(title = text)) }
        summaryPanelOpen = false // save completes: close panel, keep summary highlighted
    }

    fun adjustSummaryScope(summaryId: Long, edge: String, delta: Int) {
        val s = _summaries.value.firstOrNull { it.id == summaryId } ?: return
        val siblings = _nodes.value.filter { it.parentId == s.parentNodeId }
            .sortedWith(compareBy({ it.positionY }, { it.positionX }))
        val current = s.members.map { id -> siblings.indexOfFirst { n -> n.id == id } }
        if (current.any { it < 0 }) return
        var lo = current.minOrNull()!!; var hi = current.maxOrNull()!!
        if (edge == "start") lo = (lo + delta).coerceIn(0, hi)
        else hi = (hi + delta).coerceIn(lo, siblings.lastIndex)
        val next = siblings.subList(lo, hi + 1).map { it.id }
        updateSummary(s.copy(memberIds = next.joinToString(",")))
    }

    fun addSummarySubtopic(summaryId: Long) {
        val s = _summaries.value.firstOrNull { it.id == summaryId } ?: return
        viewModelScope.launch { repo.nodes.insert(NodeEntity(projectId = projectId,
            parentId = s.topicNodeId, title = "New subtopic")) }
    }

    fun deleteSummary(summaryId: Long) {
        val s = _summaries.value.firstOrNull { it.id == summaryId } ?: return
        // Summary topic plus its own subtopic tree; original member topics stay untouched.
        val removed = mutableSetOf(s.topicNodeId)
        var grew = true
        while (grew) {
            grew = false
            _nodes.value.forEach { n ->
                if (n.parentId in removed && n.id !in removed) { removed += n.id; grew = true }
            }
        }
        _nodes.value = _nodes.value.filterNot { it.id in removed }
        _summaries.value = _summaries.value.filterNot { it.id == summaryId }
        if (selectedId in removed) selectedId = null
        selectedSummaryId = null
        summaryPanelOpen = false
        viewModelScope.launch {
            repo.summaries.deleteById(summaryId)
            removed.forEach { repo.nodes.deleteById(it) }
        }
    }
}
