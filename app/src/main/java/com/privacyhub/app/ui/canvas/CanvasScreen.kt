package com.privacyhub.app.ui.canvas

import android.widget.Toast

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.privacyhub.app.data.db.FocusSessionEntity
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
                  onAddTimer: (NodeEntity) -> Unit = {}, onOpenPlanner: () -> Unit = {}) {
    val repo = repository()
    val context = LocalContext.current
    val vm: CanvasViewModel = viewModel(factory = viewModelFactory { initializer { CanvasViewModel(repo, projectId) } })
    val project by vm.project.collectAsStateWithLifecycle()
    val nodes by vm.nodes.collectAsStateWithLifecycle()
    val selected = nodes.find { it.id == vm.selectedId }
    var editing by remember { mutableStateOf<NodeEntity?>(null) }
    var showStats by remember { mutableStateOf(false) }
    var historyFor by remember { mutableStateOf<Long?>(null) }
    var progressFor by remember { mutableStateOf<com.privacyhub.app.data.db.NodeEntity?>(null) }
    var detoxFor by remember { mutableStateOf<com.privacyhub.app.data.db.NodeEntity?>(null) }
    var renameSignal by remember { mutableStateOf(0) }
    var deleteTarget by remember { mutableStateOf<NodeEntity?>(null) }
    var showNodeExtras by remember { mutableStateOf(false) }
    var relationshipFor by remember { mutableStateOf<NodeEntity?>(null) }
    var summaryFor by remember { mutableStateOf<NodeEntity?>(null) }
    var boundaryFor by remember { mutableStateOf<NodeEntity?>(null) }
    var showToolbarHelp by remember { mutableStateOf(false) }
    var showDeleteMap by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        MindMapCanvas(vm, onNodeLongPress = { id ->
            vm.selectedId = id
            showNodeExtras = true
        }, onNodeDoubleTap = { id ->
            vm.selectedId = id
            editing = vm.nodes.value.find { it.id == id }
        }, modifier = Modifier.fillMaxSize())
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
                        nodes.firstOrNull { it.parentId == null }?.let { vm.addChild(it.id) }
                    }) { Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Child") }
                    IconButton(onClick = { vm.addBranch() }) { Icon(Icons.Rounded.Add, contentDescription = "Add branch") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let { relationshipFor = it }
                    }) { Icon(Icons.Rounded.AccountTree, contentDescription = "Relationship") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let { summaryFor = it }
                    }) { Icon(Icons.Rounded.BarChart, contentDescription = "Summary") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let { boundaryFor = it }
                    }) { Icon(Icons.Rounded.Flag, contentDescription = "Boundary") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let { editing = it }
                    }) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let {
                            vm.selectedId = it.id; renameSignal++
                        }
                    }) { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "Rename") }
                    IconButton(onClick = { vm.addBranch() }) { Icon(Icons.Rounded.CallSplit, contentDescription = "Branch") }
                    IconButton(onClick = {
                        nodes.firstOrNull { it.parentId == null }?.let { onAddTimer(it) }
                    }) { Icon(Icons.Rounded.Timer, contentDescription = "Timer") }
                    IconButton(onClick = { showDeleteMap = true }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete mind map") }
                    IconButton(onClick = {
                        vm.autoArrange()
                        Toast.makeText(context, "Mind map auto-arranged", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Auto arrange") }
                    IconButton(onClick = onOpenDashboard) { Icon(Icons.Rounded.Dashboard, contentDescription = "Workspace dashboard") }
                    IconButton(onClick = { showStats = true }) { Icon(Icons.Rounded.Info, contentDescription = "Project statistics") }
                    IconButton(onClick = { vm.undo() }, enabled = vm.undoCount > 0) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo") }
                IconButton(onClick = { vm.redo() }, enabled = vm.redoCount > 0) { Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo") }
                IconButton(onClick = { showToolbarHelp = true }) { Icon(Icons.Rounded.Info, contentDescription = "Icon guide") }
            }
        }
        // Zoom controls dock to the right edge, near the bottom above the node panel.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 170.dp)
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
        }
        if (selected != null) {
            NodePanel(vm, selected, onEdit = { editing = selected }, onStartFocus = { onStartFocus(selected) },
                onPlanner = onOpenPlanner,
                onChild = { vm.addChild(selected.id) }, onSibling = { vm.addSibling(selected.id) },
                onRelationship = { relationshipFor = selected }, onSummary = { summaryFor = selected },
                onBoundary = { boundaryFor = selected },
                onHistory = { historyFor = selected.id }, onRecall = { onRecall(selected) },
                onReview = { onReviewNode(selected) }, onProgress = { progressFor = selected },
                onDetox = { detoxFor = selected }, renameSignal = renameSignal,
            showExtras = showNodeExtras, modifier = Modifier.align(Alignment.BottomCenter))
        }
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
    relationshipFor?.let { n ->
        NodeRelationshipDialog(node = n, allNodes = nodes, onDismiss = { relationshipFor = null },
            onSave = { parentId -> vm.updateNode(n.copy(parentId = parentId)); relationshipFor = null })
    }
    summaryFor?.let { n ->
        val ss by vm.projectSessions.collectAsStateWithLifecycle()
        NodeSummaryDialog(node = n, sessions = ss.filter { it.nodeId == n.id }, onDismiss = { summaryFor = null })
    }
    boundaryFor?.let { n ->
        NodeBoundaryDialog(node = n, onDismiss = { boundaryFor = null },
            onSave = { note -> vm.updateNode(n.copy(boundaryNote = note)); boundaryFor = null })
    }
    if (showToolbarHelp) {
        ToolbarHelpDialog(onDismiss = { showToolbarHelp = false })
    }
    if (showDeleteMap) {
        AlertDialog(onDismissRequest = { showDeleteMap = false },
            title = { Text("Delete mind map") },
            text = { Text("This removes the whole \"${project?.title ?: "mind map"}\" including every node. This cannot be undone.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        repo.projects.deleteById(projectId)
                        showDeleteMap = false
                        onBack()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteMap = false }) { Text("Cancel") } })
    }
}

private val toolbarLegend = listOf(
    "Child (+ in circle)" to "Add a child under the central node",
    "Add branch (+)" to "Add a branch (child of the root)",
    "Relationship" to "Choose the parent of the central node",
    "Summary" to "Stats and session totals for the central node",
    "Boundary" to "Scope/limit note on the central node",
    "Edit" to "Edit the central node's fields",
    "Rename" to "Rename the central node",
    "Branch" to "Add a branch (child of the root)",
    "Timer" to "Add a timer on the central node",
    "Delete" to "Delete the entire mind map",
    "Auto arrange" to "Re-layout the whole map",
    "Workspace dashboard" to "Open the project dashboard",
    "Project statistics" to "Open project stats",
    "Undo" to "Undo the last change",
    "Redo" to "Redo the undone change",
    "Zoom in / Zoom out / Fit to screen" to "Map zoom controls (bottom-right dock)",
)

@Composable
private fun ToolbarHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Toolbar symbols") },
        text = {
            Column {
                toolbarLegend.forEach { (name, desc) ->
                    Text(name, fontWeight = FontWeight.Bold)
                    Text(desc, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } })
}

/** Parent picker that refuses to create a cycle (self or any descendant). */
@Composable
private fun NodeRelationshipDialog(node: NodeEntity, allNodes: List<NodeEntity>, onDismiss: () -> Unit,
                                   onSave: (Long?) -> Unit) {
    fun descendants(root: Long): Set<Long> {
        val children = allNodes.filter { it.parentId == root }.map { it.id }
        return (children + children.flatMap { descendants(it) }).toSet()
    }
    val invalid = setOf(node.id) + descendants(node.id)
    val candidates = allNodes.filter { it.id !in invalid }
    var chosen by remember { mutableStateOf(node.parentId) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Relationship") },
        text = {
            Column {
                Text("Node: ${node.title}", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Parent", style = MaterialTheme.typography.labelLarge)
                Column {
                    TextButton(onClick = { chosen = null }) { Text(if (chosen == null) "• No parent (root)" else "No parent (root)") }
                    candidates.take(12).forEach { c ->
                        TextButton(onClick = { chosen = c.id }) {
                            Text(if (chosen == c.id) "• ${c.title}" else c.title, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(chosen) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun NodeSummaryDialog(node: NodeEntity, sessions: List<FocusSessionEntity>, onDismiss: () -> Unit) {
    val done = sessions.count { it.status == SessionStatus.COMPLETED && it.type == SessionType.FOCUS }
    val running = sessions.count { it.status == SessionStatus.RUNNING || it.status == SessionStatus.PAUSED }
    val focusSeconds = sessions.filter { it.type == SessionType.FOCUS }.sumOf { it.actualDurationSeconds.toLong() }
    val paused = sessions.sumOf { it.pausedSeconds }
    val avg = if (done > 0) focusSeconds / done else 0L
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Summary") },
        text = {
            Column {
                Text(node.title, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Estimated sessions: ${node.estimatedSessions}")
                Text("Completed sessions: ${node.completedSessions}")
                Text("Timer records here: ${sessions.size}")
                Text("Completed focus: $done")
                Text("Active now: $running")
                Text("Focus time recorded: ${formatClock(focusSeconds)}")
                Text("Paused time: ${formatClock(paused)}")
                Text("Average session: ${formatClock(avg)}")
                if (node.boundaryNote.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Boundary: ${node.boundaryNote}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } })
}

@Composable
private fun NodeBoundaryDialog(node: NodeEntity, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var note by remember { mutableStateOf(node.boundaryNote) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Boundary / scope note") },
        text = {
            Column {
                Text(node.title, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Scope or limit note") },
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(note) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

