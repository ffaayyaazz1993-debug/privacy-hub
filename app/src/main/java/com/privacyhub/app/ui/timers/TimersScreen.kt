package com.privacyhub.app.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.Gson
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.service.FocusSessionService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimersScreen(presetNodeId: Long = 0L, onBack: () -> Unit = {}, onOpenNode: (Long) -> Unit = {}) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by MultiTimerMonitor.rows.collectAsStateWithLifecycle()
    val projects by repo.projects.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val nodes by repo.nodes.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var showAdd by remember { mutableStateOf(false) }

    fun op(block: suspend () -> Unit) = scope.launch {
        block()
        FocusSessionService.start(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Active timers", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = { showAdd = true }) { Text("Add timer") } },
            )
        }
    ) { padding ->
        if (rows.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("No active timers", style = MaterialTheme.typography.titleMedium)
                Text("Start one or more timers. Each runs independently.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows, key = { it.id }) { r ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.name, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(r.status, style = MaterialTheme.typography.labelMedium,
                                    color = if (r.status == "RUNNING") MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline)
                            }
                            Text("${r.mode.name} · ${r.projectName} · ${r.nodeTitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text(r.display, style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold)
                            if (r.progress > 0f) LinearProgressIndicator({ r.progress }, Modifier.fillMaxWidth().padding(top = 4.dp))
                            if (r.laps.isNotEmpty()) {
                                Text("Laps: ${r.laps.joinToString("  ") { com.privacyhub.app.domain.pomodoro.TimerMath.displayHms(it) }}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (r.status == "RUNNING") {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.pauseTimer(r.id) } }) { Text("Pause") }
                                } else {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.resumeTimer(r.id) } }) { Text("Resume") }
                                }
                                OutlinedButton(onClick = { op { MultiTimerMonitor.manager.resetTimer(r.id) } }) { Text("Reset") }
                                OutlinedButton(onClick = { op { MultiTimerMonitor.manager.stopTimer(r.id) } }) { Text("Stop") }
                                if (r.mode == TimerType.STOPWATCH) {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.lapTimer(r.id) } }) { Text("Lap") }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { onOpenNode(r.nodeId) }) { Text("Open node") }
                                TextButton(onClick = { op { MultiTimerMonitor.manager.deleteTimer(r.id) } }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddTimerDialog(
            projects = projects, nodes = nodes, presetNodeId = presetNodeId,
            onDismiss = { showAdd = false },
            onStart = { name, project, node, type, minutes, cfg ->
                showAdd = false
                op {
                    val planned = when (type) {
                        TimerType.STOPWATCH -> 0
                        TimerType.INTERVAL -> cfg.workSeconds * cfg.rounds + cfg.restSeconds * (cfg.rounds - 1)
                        else -> minutes * 60
                    }
                    MultiTimerMonitor.manager.startTimer(name, project.id, node.id, SessionType.FOCUS,
                        planned, type, if (type == TimerType.INTERVAL || type == TimerType.CUSTOM) Gson().toJson(cfg) else "")
                }
            })
    }
}

@Composable
private fun AddTimerDialog(projects: List<ProjectEntity>, nodes: List<NodeEntity>, presetNodeId: Long,
                           onDismiss: () -> Unit,
                           onStart: (name: String, project: ProjectEntity, node: NodeEntity,
                                     type: TimerType, minutes: Int, config: TimerConfig) -> Unit) {
    var name by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf(projects.firstOrNull()?.id ?: 0L) }
    var nodeId by remember { mutableStateOf(presetNodeSafe(presetNodeId, nodes)) }
    var type by remember { mutableStateOf(TimerType.POMODORO) }
    var minutes by remember { mutableIntStateOf(25) }
    var work by remember { mutableIntStateOf(40) }
    var rest by remember { mutableIntStateOf(10) }
    var rounds by remember { mutableIntStateOf(3) }
    val projectNodes = nodes.filter { it.projectId == projectId }

    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("New timer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Timer name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Project", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().then(Modifier), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    projects.take(4).forEach { p ->
                        FilterChip(selected = projectId == p.id, onClick = {
                            projectId = p.id
                            nodeId = nodes.firstOrNull { it.projectId == p.id }?.id ?: 0L
                        }, label = { Text(p.title, maxLines = 1) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Node", style = MaterialTheme.typography.labelLarge)
                Column {
                    projectNodes.take(8).forEach { n ->
                        FilterChip(selected = nodeId == n.id, onClick = { nodeId = n.id }, label = { Text(n.title) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Mode", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TimerType.STOPWATCH, TimerType.COUNTDOWN, TimerType.POMODORO).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.name) })
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(TimerType.INTERVAL, TimerType.CUSTOM).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.name) })
                    }
                }
                if (type != TimerType.STOPWATCH) {
                    OutlinedTextField(value = minutes.toString(),
                        onValueChange = { minutes = it.toIntOrNull()?.coerceIn(1, 600) ?: 1 },
                        label = { Text(if (type == TimerType.INTERVAL) "Minutes per work block" else "Minutes") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (type == TimerType.INTERVAL) {
                    OutlinedTextField(value = rest.toString(),
                        onValueChange = { rest = it.toIntOrNull()?.coerceIn(0, 120) ?: 0 },
                        label = { Text("Rest minutes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = rounds.toString(),
                        onValueChange = { rounds = it.toIntOrNull()?.coerceIn(1, 12) ?: 1 },
                        label = { Text("Rounds") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = projects.firstOrNull { it.id == projectId } ?: return@Button
                val n = nodes.firstOrNull { it.id == nodeId } ?: return@Button
                onStart(name.ifBlank { type.name }, p, n, type, minutes,
                    TimerConfig(workSeconds = work * 60, restSeconds = rest * 60, rounds = rounds))
            }, enabled = projectId != 0L && nodeId != 0L) { Text("Start") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

private fun presetNodeSafe(presetNodeId: Long, nodes: List<NodeEntity>): Long =
    if (presetNodeId != 0L && nodes.any { it.id == presetNodeId }) presetNodeId
    else nodes.firstOrNull()?.id ?: 0L
