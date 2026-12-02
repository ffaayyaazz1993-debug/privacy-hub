package com.privacyhub.app.ui.timers

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.Gson
import com.privacyhub.app.data.db.CustomTimerEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.service.FocusSessionService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

/**
 * Node-first timer picker. Nothing starts until the user presses Start Timer,
 * so a long-press never silently launches a 25-minute Pomodoro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSelectScreen(nodeId: Long, onBack: () -> Unit, onOpenTimers: () -> Unit = {}) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gson = remember { Gson() }

    var node by remember { mutableStateOf<NodeEntity?>(null) }
    var projectName by remember { mutableStateOf("") }
    val customTimers by repo.observeCustomTimers().collectAsStateWithLifecycle(initialValue = emptyList())
    val nodeSessions by repo.sessions.observeByNode(nodeId).collectAsStateWithLifecycle(initialValue = emptyList())
    val activeHere = nodeSessions.filter { it.status == SessionStatus.RUNNING || it.status == SessionStatus.PAUSED }

    var mode by remember { mutableStateOf(TimerType.POMODORO) }
    var name by remember { mutableStateOf("") }
    var minutes by remember { mutableIntStateOf(25) }
    var focusMin by remember { mutableIntStateOf(25) }
    var breakMin by remember { mutableIntStateOf(5) }
    var workMin by remember { mutableIntStateOf(40) }
    var restMin by remember { mutableIntStateOf(10) }
    var rounds by remember { mutableIntStateOf(3) }
    var selectedSaved by remember { mutableStateOf<CustomTimerEntity?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(nodeId) {
        val n = repo.nodes.get(nodeId) ?: return@LaunchedEffect
        node = n
        projectName = repo.projects.get(n.projectId)?.title ?: ""
        if (name.isBlank()) name = "${n.title} · ${TimerType.POMODORO.name.lowercase().replaceFirstChar { it.uppercase() }}"
    }

    fun currentConfig(): TimerConfig = when (mode) {
        TimerType.INTERVAL -> TimerConfig(workSeconds = workMin * 60, restSeconds = restMin * 60, rounds = rounds)
        TimerType.POMODORO -> TimerConfig(workSeconds = focusMin * 60, restSeconds = breakMin * 60, rounds = 1)
        TimerType.COUNTDOWN, TimerType.CUSTOM ->
            TimerConfig(workSeconds = minutes * 60, restSeconds = 0, rounds = 1)
        TimerType.STOPWATCH -> TimerConfig(workSeconds = 0)
    }

    fun plannedSeconds(): Int = when (mode) {
        TimerType.STOPWATCH -> 0
        TimerType.INTERVAL -> workMin * 60 * rounds + restMin * 60 * (rounds - 1)
        else -> currentConfig().workSeconds
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(node?.title ?: "Choose timer", fontWeight = FontWeight.Bold, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { TextButton(onClick = onBack) { Text("Cancel") } },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Working on", style = MaterialTheme.typography.labelMedium)
                    Text(node?.title ?: "…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(projectName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = name, onValueChange = { name = it },
                label = { Text("Timer name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            if (activeHere.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${activeHere.size} active timer(s) on this node", fontWeight = FontWeight.Bold)
                        activeHere.take(3).forEach { s ->
                            Text("· ${s.name.ifBlank { s.timerType.name }} (${s.status.name})",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = onOpenTimers) { Text("View existing timers") }
                        Text("Starting here adds another independent timer.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Timer type", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TimerType.entries.forEach { t ->
                    FilterChip(selected = mode == t, onClick = { mode = t; selectedSaved = null },
                        label = { Text(t.name) })
                }
            }

            Spacer(Modifier.height(8.dp))
            when (mode) {
                TimerType.STOPWATCH -> Text("Counts up from 00:00:00 until you stop it.",
                    style = MaterialTheme.typography.bodyMedium)
                TimerType.COUNTDOWN -> {
                    Text("Duration", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 5, 10, 15, 25, 30, 45, 60, 90).forEach { m ->
                            FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("${m}m") })
                        }
                    }
                    NumberField("Custom minutes", minutes) { minutes = it }
                }
                TimerType.POMODORO -> {
                    Text("Presets", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("25/5" to (25 to 5), "50/10" to (50 to 10), "90/15" to (90 to 15)).forEach { (label, v) ->
                            FilterChip(selected = focusMin == v.first && breakMin == v.second,
                                onClick = { focusMin = v.first; breakMin = v.second }, label = { Text(label) })
                        }
                    }
                    NumberField("Focus minutes", focusMin) { focusMin = it }
                    NumberField("Break minutes", breakMin) { breakMin = it }
                }
                TimerType.INTERVAL -> {
                    NumberField("Work minutes", workMin) { workMin = it }
                    NumberField("Rest minutes", restMin) { restMin = it }
                    NumberField("Rounds", rounds) { rounds = it }
                }
                TimerType.CUSTOM -> {
                    Text("Saved configuration", style = MaterialTheme.typography.labelLarge)
                    Text(selectedSaved?.name ?: "None selected", style = MaterialTheme.typography.bodyMedium)
                    NumberField("Minutes", minutes) { minutes = it }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("My Timers", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { showSave = true }) { Text("Save current as new configuration") }
            // Elapsed-time snapshots are records, not configurations.
            val savedConfigs = customTimers.filterNot { it.isElapsedRecord() }
            if (savedConfigs.isEmpty()) {
                Text("No saved configurations yet.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            savedConfigs.forEach { c ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            Text(savedSummary(c), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            selectedSaved = c
                            mode = c.timerType
                            runCatching { gson.fromJson(c.configJson, TimerConfig::class.java) }.getOrNull()?.let { cfg ->
                                if (cfg.workSeconds > 0) minutes = (cfg.workSeconds / 60).coerceAtLeast(1)
                                workMin = (cfg.workSeconds / 60).coerceAtLeast(1)
                                restMin = cfg.restSeconds / 60
                                rounds = cfg.rounds.coerceAtLeast(1)
                                focusMin = workMin
                            }
                        }) { Text("Use") }
                        TextButton(onClick = {
                            scope.launch {
                                val fresh = repo.customTimers.get(c.id) ?: return@launch
                                // A copy is a new standalone profile: reset the owner
                                // link (profileId) and clear any record marker, so it
                                // never reads as another profile's elapsed record.
                                val cfg = runCatching {
                                    gson.fromJson(fresh.configJson, TimerConfig::class.java)
                                }.getOrNull() ?: TimerConfig()
                                repo.customTimers.insert(fresh.copy(id = 0,
                                    name = fresh.name + " (copy)",
                                    configJson = gson.toJson(cfg.copy(profileId = 0L, elapsedRecord = false)),
                                    createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
                            }
                        }) { Text("Copy") }
                        TextButton(onClick = { scope.launch { repo.deleteCustomTimer(c.id) } }) { Text("Delete") }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                val n = node ?: return@Button
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                scope.launch {
                    val planned = plannedSeconds()
                    MultiTimerMonitor.manager.startTimer(name.ifBlank { mode.name }, n.projectId, n.id,
                        SessionType.FOCUS, planned, mode,
                        if (mode == TimerType.INTERVAL || mode == TimerType.CUSTOM) gson.toJson(currentConfig()) else "")
                    FocusSessionService.start(context)
                    onBack()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Start Timer") }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSave) {
        AlertDialog(onDismissRequest = { showSave = false }, title = { Text("Save configuration") },
            text = {
                OutlinedTextField(value = saveName, onValueChange = { saveName = it },
                    label = { Text("Name") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    val label = saveName.ifBlank { mode.name }
                    scope.launch {
                        repo.saveCustomTimer(CustomTimerEntity(name = label, timerType = mode,
                            configJson = gson.toJson(currentConfig()), createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()))
                    }
                    saveName = ""; showSave = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Cancel") } })
    }
}

@Composable
private fun NumberField(label: String, value: Int, onChange: (Int) -> Unit) {
    OutlinedTextField(value = value.toString(),
        onValueChange = { onChange(it.toIntOrNull()?.coerceIn(0, 600) ?: 0) },
        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

/**
 * True for an elapsed-time snapshot saved from a profile's paused row: an
 * activity record, not a reusable configuration, so it never lists here.
 */
private fun CustomTimerEntity.isElapsedRecord(): Boolean {
    if (configJson.isBlank()) return false
    val cfg = runCatching { Gson().fromJson(configJson, TimerConfig::class.java) }.getOrNull()
        ?: return false
    return cfg.elapsedRecord
}

private fun savedSummary(c: CustomTimerEntity): String {
    val cfg = runCatching { Gson().fromJson(c.configJson, TimerConfig::class.java) }.getOrNull() ?: return c.timerType.name
    val mins = cfg.workSeconds / 60
    return when (c.timerType) {
        TimerType.STOPWATCH -> "Stopwatch"
        TimerType.INTERVAL -> "$mins min work · ${cfg.restSeconds / 60} min rest · ${cfg.rounds} rounds"
        TimerType.POMODORO -> "$mins min focus · ${cfg.restSeconds / 60} min break"
        else -> "$mins min countdown"
    }
}
