package com.privacyhub.app.ui.canvas

import android.widget.Toast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.ui.maps.SectionBlockedPanel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.privacyhub.app.data.db.NodeEntity
import kotlinx.coroutines.launch
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.ui.repository
import com.privacyhub.app.util.formatClock
import com.privacyhub.app.ui.review.NodeLearningDialog
import com.privacyhub.app.ui.detox.NodeDetoxDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasScreen(projectId: Long, onBack: () -> Unit, onStartFocus: (NodeEntity) -> Unit,
                  onRecall: (NodeEntity) -> Unit, onReviewNode: (NodeEntity) -> Unit,
                  onDetoxNode: (NodeEntity) -> Unit = {}, onOpenDashboard: () -> Unit = {},
                  onOpenPlanner: () -> Unit = {},
                  zenPick: Boolean = false, onPickZenNode: (NodeEntity) -> Unit = {}) {
    val repo = repository()
    val mm by repo.observeSettingsWarm.collectAsStateWithLifecycle(UserSettingsEntity())
    val mindMapIntra = mm.mindMapIntraEnabled
    val mindMapInter = mm.mindMapInterEnabled
    val showFocus = mindMapInter && mm.focusInterEnabled
    val showPlanner = mindMapInter && mm.plannerInterEnabled
    val showDetox = mindMapInter && mm.detoxInterEnabled
    val mindMapBlocked = !mindMapIntra && !mindMapInter
    val context = LocalContext.current
    val vm: CanvasViewModel = viewModel(factory = viewModelFactory { initializer { CanvasViewModel(repo, projectId) } })
    val project by vm.project.collectAsStateWithLifecycle()
    val nodes by vm.nodes.collectAsStateWithLifecycle()
    val connectors by vm.connectors.collectAsStateWithLifecycle()
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val connectorPanelVisible = connectors.any { it.id == vm.selectedConnectorId }
    val selected = nodes.find { it.id == vm.selectedId }
    val selectedIsCentral = selected != null && !selected.isSummaryTopic &&
        (selected.parentId == null || nodes.none { it.id == selected.parentId })
    // Toolbar actions act on the selected node; fall back to the central node.
    val actionNode = selected ?: nodes.firstOrNull { it.parentId == null }
    var editing by remember { mutableStateOf<NodeEntity?>(null) }
    var showStats by remember { mutableStateOf(false) }
    var historyFor by remember { mutableStateOf<Long?>(null) }
    var progressFor by remember { mutableStateOf<com.privacyhub.app.data.db.NodeEntity?>(null) }
    var detoxFor by remember { mutableStateOf<com.privacyhub.app.data.db.NodeEntity?>(null) }
    var renameSignal by remember { mutableStateOf(0) }
    var deleteTarget by remember { mutableStateOf<NodeEntity?>(null) }
    var showNodeExtras by remember { mutableStateOf(false) }
    var showToolbarHelp by remember { mutableStateOf(false) }
    var editMenuExpanded by remember { mutableStateOf(false) }
    var zenWindowOpen by remember { mutableStateOf(false) }
    var zenRootId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(zenPick, nodes) {
        if (zenPick && zenRootId == null) {
            val isRoot = { n: NodeEntity ->
                !n.isSummaryTopic && (n.parentId == null || nodes.none { it.id == n.parentId })
            }
            val root = nodes.filter(isRoot).maxByOrNull { r ->
                nodes.count { !it.isSummaryTopic && it.parentId == r.id }
            }
            zenRootId = root?.id
            zenWindowOpen = root != null
        }
    }
    var centralButtonActive by remember { mutableStateOf(false) }
    var childButtonActive by remember { mutableStateOf(false) }
    var boundaryTargets by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var boundaryPanelOpen by remember { mutableStateOf(false) }
    var connectorPanelOpen by remember { mutableStateOf(false) }
    var boundaryEdit by remember { mutableStateOf(false) }
    var summaryTextFor by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()
    var labelEditFor by remember { mutableStateOf<Long?>(null) }

    if (mindMapBlocked) {
        SectionBlockedPanel("Mind Map")
        return
    }
    Box(Modifier.fillMaxSize()) {
        MindMapCanvas(vm, onNodeLongPress = { id ->
            vm.selectedId = id
            showNodeExtras = true
        }, onNodeDoubleTap = { id ->
            vm.selectedId = id
            editing = vm.nodes.value.find { it.id == id }
        }, onConnectorDoubleTap = { labelEditFor = it },
            onSummaryDoubleTap = { summaryTextFor = it },
            boundaryResizeTarget = if (boundaryPanelOpen && boundaryTargets.size == 1)
                boundaryTargets.first() else null,
            modifier = Modifier.fillMaxSize())
        LaunchedEffect(vm.selectedId) { vm.clearHighlightIfUnrelated(vm.selectedId) }
        LaunchedEffect(centralButtonActive) {
            if (centralButtonActive) {
                delay(500L)
                centralButtonActive = false
            }
        }
        LaunchedEffect(childButtonActive) {
            if (childButtonActive) {
                delay(500L)
                childButtonActive = false
            }
        }
        if (editMenuExpanded) {
            Box(Modifier.fillMaxSize().clickable { editMenuExpanded = false })
        }
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                Text(project?.title ?: "Mind map", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                    IconButton(onClick = {
                        // The node the user selected IS the central node when it is a real root.
                        val target = selected
                        if (selectedIsCentral && target != null) {
                            vm.addChild(target.id)
                            centralButtonActive = true
                            childButtonActive = false
                        } else {
                            centralButtonActive = false
                            Toast.makeText(context, "Select the central node first.", Toast.LENGTH_SHORT).show()
                        }
                    }, colors = toggleIconColors(centralButtonActive)) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = "Central child")
                    }
                    IconButton(onClick = {
                        vm.addBranch()
                        childButtonActive = true
                        centralButtonActive = false
                    }, colors = toggleIconColors(childButtonActive)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add branch")
                    }
                    IconButton(onClick = {
                        vm.startConnect(actionNode?.id)
                        Toast.makeText(context, "Tap another node to connect", Toast.LENGTH_SHORT).show()
                    }, colors = toggleIconColors(vm.connectMode)) {
                        Icon(Icons.Rounded.Link, contentDescription = "Connect")
                    }
                    IconButton(onClick = { vm.toggleSummaryMode() },
                        colors = toggleIconColors(vm.summaryMode)) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = "Create summary")
                    }
                    IconButton(onClick = {
                        val targets = vm.multiSelectedIds.ifEmpty {
                            actionNode?.let { setOf(it.id) } ?: emptySet()
                        }
                        if (targets.isNotEmpty()) {
                            boundaryTargets = targets
                            boundaryPanelOpen = true
                            boundaryEdit = false
                        }
                    }) { Icon(Icons.Rounded.Flag, contentDescription = "Boundary") }
                    IconButton(onClick = { vm.toggleMultiSelectMode() },
                        colors = toggleIconColors(vm.multiSelectMode)) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = "Select nodes")
                    }
                    IconButton(onClick = {
                        val target = selected
                        if (target != null) deleteTarget = target
                        else Toast.makeText(context, "Select a node first", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete") }
                    IconButton(onClick = {
                        if (zenWindowOpen) {
                            zenWindowOpen = false
                        } else {
                            val isRoot = { n: NodeEntity ->
                                !n.isSummaryTopic &&
                                    (n.parentId == null || nodes.none { it.id == n.parentId })
                            }
                            val root = if (selectedIsCentral) selected else
                                nodes.filter(isRoot).maxByOrNull { r ->
                                    nodes.count { !it.isSummaryTopic && it.parentId == r.id }
                                }
                            if (root != null) {
                                zenRootId = root.id
                                zenWindowOpen = true
                            } else Toast.makeText(context, "No central node found", Toast.LENGTH_SHORT).show()
                        }
                    }, colors = toggleIconColors(zenWindowOpen)) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = "Zen mode")
                    }
                IconButton(onClick = { showToolbarHelp = true }) { Icon(Icons.Rounded.Info, contentDescription = "Icon guide") }
            }
        }
        // Zoom controls dock to the right edge, near the bottom above the node panel.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp,
                bottom = if (connectorPanelVisible || vm.relationshipMode) 270.dp else 170.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                .padding(2.dp)
        ) {
            IconButton(onClick = { vm.zoomIn() }) { Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in") }
            IconButton(onClick = { vm.zoomOut() }) { Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out") }
            IconButton(onClick = {
                vm.requestFit()
                Toast.makeText(context, "Fit to screen", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Fit to screen") }
            IconButton(onClick = { editMenuExpanded = !editMenuExpanded },
                colors = toggleIconColors(editMenuExpanded)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit menu")
            }
        }
        if (editMenuExpanded) {
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 64.dp, bottom = 172.dp)
                    .background(MaterialTheme.colorScheme.surface,
                        androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                TextButton(onClick = {
                    editMenuExpanded = false
                    if (selected != null) editing = selected
                    else Toast.makeText(context, "Select a node first.", Toast.LENGTH_SHORT).show()
                }) { Text("Edit Node") }
                TextButton(onClick = {
                    editMenuExpanded = false
                    val source = selected ?: connectors.firstOrNull { it.id == vm.selectedConnectorId }
                        ?.sourceNodeId?.let { id -> nodes.firstOrNull { it.id == id } }
                    if (source == null) {
                        Toast.makeText(context, "Select a node or connector first.", Toast.LENGTH_SHORT).show()
                    } else {
                        vm.enterRelationshipMode(source.id)
                        val attached = vm.connectorsFor(source.id)
                        if (attached.isEmpty()) {
                            Toast.makeText(context, "No existing relationships for this node.",
                                Toast.LENGTH_SHORT).show()
                            vm.startConnect(source.id)
                        } else {
                            val pick = attached.firstOrNull { it.id == vm.selectedConnectorId }
                                ?: attached.first()
                            vm.selectedConnectorId = pick.id
                            connectorPanelOpen = true
                        }
                    }
                }) { Text("Relationship Connector") }
                TextButton(onClick = {
                    editMenuExpanded = false
                    val sid = vm.selectedSummaryId
                        ?: summaries.firstOrNull { it.topicNodeId == selected?.id }?.id
                    if (sid != null) {
                        vm.selectedConnectorId = null
                        connectorPanelOpen = false
                        vm.selectedSummaryId = sid
                        vm.summaryPanelOpen = true
                    } else Toast.makeText(context, "Select a summary topic first.",
                        Toast.LENGTH_SHORT).show()
                }) { Text("Summary control panel") }
                TextButton(onClick = {
                    editMenuExpanded = false
                    val targets = vm.multiSelectedIds.ifEmpty {
                        selected?.let { setOf(it.id) } ?: emptySet()
                    }
                    if (targets.isNotEmpty()) {
                        boundaryTargets = targets
                        boundaryPanelOpen = true
                        connectorPanelOpen = false
                        boundaryEdit = false
                    } else Toast.makeText(context, "Select a node first.", Toast.LENGTH_SHORT).show()
                }) { Text("Boundary control panel") }
            }
        }
        if (selected != null) {
            NodePanel(vm, selected, onEdit = { editing = selected }, onStartFocus = { onStartFocus(selected) },
                intraEnabled = mindMapIntra, showFocus = showFocus, showPlanner = showPlanner, showDetox = showDetox,
                onPlanner = onOpenPlanner,
                onChild = { vm.addChild(selected.id) }, onSibling = { vm.addSibling(selected.id) },
                onHistory = { historyFor = selected.id }, onRecall = { onRecall(selected) },
                onReview = { onReviewNode(selected) }, onProgress = { progressFor = selected },
                onBoundary = {
                    boundaryTargets = setOf(selected.id)
                    boundaryPanelOpen = true
                    boundaryEdit = false
                },
                onDetox = { detoxFor = selected }, renameSignal = renameSignal,
            showExtras = showNodeExtras, modifier = Modifier.align(Alignment.BottomCenter))
        }
        if (vm.multiSelectMode) {
            Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${vm.multiSelectedIds.size} nodes selected",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center, maxLines = 1,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.clearMultiSelection() }) { Text("Clear") }
                    Button(onClick = { vm.toggleMultiSelectMode() }) { Text("Done") }
                }
            }
        }
        if (vm.summaryMode) {
            Card(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${vm.summarySelection.size} selected",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center, maxLines = 1,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.toggleSummaryMode() }) { Text("Cancel") }
                    Button(onClick = {
                        scope.launch {
                            val result = vm.createSummariesFromSelection()
                            Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Create Summary")
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (vm.relationshipMode) {
                val focusId = selected?.id
                    ?: connectors.firstOrNull { it.id == vm.selectedConnectorId }?.sourceNodeId
                val attached = if (focusId != null) vm.connectorsFor(focusId) else emptyList()
                Card(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    if (attached.isEmpty()) {
                        Text("No existing relationships for this node.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp))
                    } else {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            attached.forEach { c ->
                                AssistChip(onClick = {
                                    // Select + highlight only; opening the panel is the
                                    // pencil (Edit) -> Relationship Connector flow, never a bare tap.
                                    vm.selectedConnectorId = c.id
                                },
                                    label = { Text(c.label.ifBlank { "Connector #${c.id}" }) })
                                Spacer(Modifier.padding(4.dp))
                            }
                            TextButton(onClick = {
                                vm.exitRelationshipMode()
                                connectorPanelOpen = false
                            }) { Text("Done") }
                        }
                    }
                }
            }
            if (connectorPanelOpen) {
                connectors.firstOrNull { it.id == vm.selectedConnectorId }?.let { c ->
                    ConnectorPanel(c, onUpdate = { vm.updateConnector(it) },
                        onEditLabel = { labelEditFor = c.id },
                        onDelete = { vm.deleteConnector(c.id) },
                        modifier = Modifier.fillMaxWidth())
                }
            }
                    val summary = if (vm.summaryPanelOpen)
                    summaries.firstOrNull { it.id == vm.selectedSummaryId } else null
            if (summary != null && vm.selectedConnectorId == null) {
                val text = nodes.firstOrNull { it.id == summary.topicNodeId }?.title.orEmpty()
                SummaryPanel(summary, initialText = text, onUpdate = { vm.updateSummary(it) },
                    onSetText = { vm.setSummaryText(summary.id, it) },
                    onEditText = { summaryTextFor = summary.id },
                    onAddSubtopic = { vm.addSummarySubtopic(summary.id) },
                    onDelete = { vm.deleteSummary(summary.id) },
                    onClose = { vm.summaryPanelOpen = false },
                    modifier = Modifier.fillMaxWidth())
            }
            if (boundaryPanelOpen && boundaryTargets.isNotEmpty()) {
                val targets = boundaryTargets.mapNotNull { id -> nodes.firstOrNull { it.id == id } }
                BoundaryPanel(targets = targets,
                    onEdit = { boundaryEdit = true },
                    onRemove = {
                        targets.forEach { n -> vm.updateNode(n.copy(boundaryNote = "")) }
                        boundaryEdit = false
                    },
                    onClose = { boundaryPanelOpen = false; boundaryEdit = false; boundaryTargets = emptySet() },
                    onStyle = { thickness, width, colour, fontSize ->
                        targets.forEach { n ->
                            vm.updateNode(n.copy(boundaryThickness = thickness,
                                boundaryPadding = width, boundaryColor = colour,
                                boundaryTextSize = fontSize))
                        }
                    },
                    modifier = Modifier.fillMaxWidth())
            }
        }
        if (vm.connectMode) {
            androidx.compose.material3.Snackbar(modifier = Modifier.align(Alignment.BottomCenter)) {
                Text(if (vm.connectFrom == null) "Connector: tap the first node"
                     else "Connector: tap the second node (or tap again to cancel)")
            }
        }
    }

    summaryTextFor?.let { id ->
        val sum = summaries.firstOrNull { it.id == id }
        if (sum != null) {
            var draft by remember(id) { mutableStateOf(nodes.firstOrNull { it.id == sum.topicNodeId }?.title.orEmpty()) }
            AlertDialog(onDismissRequest = { summaryTextFor = null }, title = { Text("Summary text") },
                text = { OutlinedTextField(value = draft, onValueChange = { draft = it },
                    maxLines = 3, label = { Text("Description") }) },
                confirmButton = { Button(onClick = {
                    vm.setSummaryText(id, draft); summaryTextFor = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { summaryTextFor = null }) { Text("Cancel") } })
        } else summaryTextFor = null
    }

    labelEditFor?.let { id ->
        val c = connectors.firstOrNull { it.id == id }
        if (c != null) {
            var draft by remember(id) { mutableStateOf(c.label) }
            AlertDialog(onDismissRequest = { labelEditFor = null }, title = { Text("Connector label") },
                text = { OutlinedTextField(value = draft, onValueChange = { draft = it },
                    singleLine = true, label = { Text("Description") }) },
                confirmButton = { Button(onClick = {
                    vm.updateConnector(c.copy(label = draft.trim())); labelEditFor = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { labelEditFor = null }) { Text("Cancel") } })
        } else labelEditFor = null
    }

    editing?.let { n ->
        NodeEditDialog(node = n, allNodes = nodes, onDismiss = { editing = null },
            onSave = { vm.updateNode(it); editing = null },
            onDelete = { deleteTarget = n; editing = null })
    }
    if (showStats) {
        val ns by vm.nodes.collectAsStateWithLifecycle()
        val ss by vm.projectSessions.collectAsStateWithLifecycle()
        ProjectStatsDialog(nodes = ns, sessions = ss, onDismiss = { showStats = false })
    }
    historyFor?.let { id -> NodeHistoryDialog(nodeId = id, onDismiss = { historyFor = null }) }
    progressFor?.let { n -> NodeLearningDialog(nodeId = n.id, nodeTitle = n.title,
        focusSeconds = n.totalFocusSeconds, sessions = n.completedSessions,
        onDismiss = { progressFor = null }) }
    detoxFor?.let { n -> NodeDetoxDialog(nodeId = n.id, nodeTitle = n.title, onDismiss = { detoxFor = null }) }
    deleteTarget?.let { n ->
        DeleteNodeDialog(node = n, allNodes = nodes, onDismiss = { deleteTarget = null },
            onDeleteSubtree = { vm.deleteNode(n.id); deleteTarget = null },
            onReparentChildren = { vm.deleteNode(n.id, keepChildren = true); deleteTarget = null })
    }
    if (boundaryTargets.isNotEmpty() && boundaryEdit) {
        val initial = boundaryTargets.mapNotNull { id -> vm.nodes.value.firstOrNull { it.id == id } }
            .firstOrNull { it.boundaryNote.isNotBlank() }?.boundaryNote.orEmpty()
        BoundaryLabelDialog(count = boundaryTargets.size, initial = initial,
            onDismiss = { boundaryEdit = false },
            onSave = { label ->
                boundaryTargets.forEach { id ->
                    val node = vm.nodes.value.firstOrNull { it.id == id } ?: return@forEach
                    vm.updateNode(node.copy(boundaryNote = label))
                }
                boundaryEdit = false
                boundaryPanelOpen = true
            })
    }
    if (zenWindowOpen) {
        val root = zenRootId?.let { id -> nodes.find { it.id == id } }
        if (root != null) {
            val items = remember(zenRootId, nodes) {
                val result = mutableListOf<Pair<NodeEntity, Int>>()
                fun walk(parentId: Long?, depth: Int) {
                    nodes.filter { !it.isSummaryTopic && it.parentId == parentId && it.id != root.id }
                        .forEach { child ->
                            result += child to depth
                            walk(child.id, depth + 1)
                        }
                }
                walk(root.id, 0)
                result
            }
            ZenWindow(root = root, items = items,
                onPickNode = if (zenPick) onPickZenNode else null,
                onDismiss = { zenWindowOpen = false })
        } else zenWindowOpen = false
    }
    if (showToolbarHelp) {
        ToolbarHelpDialog(onDismiss = { showToolbarHelp = false })
    }
}

private val toolbarLegend = listOf(
    "Central hub" to "With the central node selected, add a child under it",
    "Add branch (+)" to "Add a child under the selected topic, or under the central node when nothing is selected",
    "Connect" to "Create a relationship connector between two nodes",
    "Create summary" to "Group selected sibling topics with a summary bracket",
    "Boundary" to "Open the boundary control panel with an Edit button",
    "Select nodes" to "Tap topics to select many; Clear or Done to finish",
    "Delete" to "Delete only the selected node",
    "Zen mode" to "Show only the central node and its children",
    "Zoom in / Zoom out / Fit to screen" to "Map zoom controls (bottom-right dock)",
    "Edit menu" to "Edit node, manage connectors, open Summary or Boundary control panel",
)

@Composable
private fun toggleIconColors(active: Boolean) = IconButtonDefaults.iconButtonColors(
    containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                   else MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun toolbarSymbol(name: String): ImageVector? = when (name) {
    "Central hub" -> Icons.Rounded.AccountTree
    "Add branch (+)" -> Icons.Rounded.Add
    "Select nodes" -> Icons.Rounded.DoneAll
    "Create summary" -> Icons.Rounded.SelectAll
    "Boundary" -> Icons.Rounded.Flag
    "Delete" -> Icons.Rounded.DeleteOutline
    "Zen mode" -> Icons.Rounded.Fullscreen
    "Connect" -> Icons.Rounded.Link
    "Edit menu" -> Icons.Rounded.Edit
    "Zoom in / Zoom out / Fit to screen" -> Icons.Rounded.ZoomIn
    else -> null
}

@Composable
private fun ToolbarHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Toolbar symbols") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                toolbarLegend.forEach { (name, desc) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val symbol = toolbarSymbol(name)
                        if (symbol != null) {
                            Icon(symbol, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 10.dp).size(22.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.Bold)
                            Text(desc, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } })
}

@Composable
private fun BoundaryLabelDialog(count: Int, initial: String = "",
                                onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var label by remember(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Boundary label" else "Boundary label ($count nodes)") },
        text = {
            OutlinedTextField(value = label, onValueChange = { label = it },
                label = { Text("Label shown above the wrapper") },
                supportingText = { Text("Leave empty to remove the boundary.") },
                modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { Button(onClick = { onSave(label.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
