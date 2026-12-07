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
import com.privacyhub.app.data.db.CustomTimerEntity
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
    val profiles by repo.observeCustomTimers().collectAsStateWithLifecycle(initialValue = emptyList())
        var linkingRowId by remember { mutableStateOf<Long?>(null) }

    fun op(block: suspend () -> Unit) = scope.launch {
        block()
        FocusSessionService.start(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Active timers", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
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
                            if (r.profileName != null) {
                                Text("Profile: ${r.profileName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(r.display, style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold)
                            if (r.progress > 0f) LinearProgressIndicator({ r.progress }, Modifier.fillMaxWidth().padding(top = 4.dp))
                            if (r.laps.isNotEmpty()) {
                                Text("Laps: ${r.laps.joinToString("  ") { com.privacyhub.app.domain.pomodoro.TimerMath.displayHms(it) }}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (r.status == "RUNNING") {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.pauseTimer(r.id) } }) { Text("Pause", maxLines = 1) }
                                } else {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.resumeTimer(r.id) } }) { Text("Resume", maxLines = 1) }
                                }
                                OutlinedButton(onClick = { op { MultiTimerMonitor.manager.resetTimer(r.id) } }) { Text("Reset", maxLines = 1) }
                                OutlinedButton(onClick = { op { MultiTimerMonitor.manager.stopTimer(r.id) } }) { Text("Stop", maxLines = 1) }
                                if (r.mode == TimerType.STOPWATCH) {
                                    OutlinedButton(onClick = { op { MultiTimerMonitor.manager.lapTimer(r.id) } }) { Text("Lap", maxLines = 1) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { onOpenNode(r.nodeId) }) { Text("Open node", maxLines = 1) }
                                TextButton(onClick = { linkingRowId = r.id }) {
                                    Text(if (r.profileName != null) "Change profile" else "Link profile", maxLines = 1)
                                }
                                TextButton(onClick = { op { MultiTimerMonitor.manager.deleteTimer(r.id) } }) { Text("Delete", maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
    }

    linkingRowId?.let { rowId ->
        val currentProfileId = rows.firstOrNull { it.id == rowId }?.profileId ?: 0L
        LinkProfileDialog(
            profiles = profiles,
            currentProfileId = currentProfileId,
            onDismiss = { linkingRowId = null },
            onSelect = { profile ->
                linkingRowId = null
                op { MultiTimerMonitor.manager.linkProfile(rowId, profile) }
            },
        )
    }
}

@Composable
private fun LinkProfileDialog(profiles: List<CustomTimerEntity>, currentProfileId: Long,
                              onDismiss: () -> Unit, onSelect: (CustomTimerEntity?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link focus profile") },
        text = {
            if (profiles.isEmpty()) {
                Text("No saved focus profiles yet. Create one from the Focus Dashboard.",
                    style = MaterialTheme.typography.bodySmall)
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    profiles.forEach { p ->
                        val selected = p.id == currentProfileId
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = selected,
                                onClick = { onSelect(p) },
                                label = { Text("${p.name} (${p.timerType.name})") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (currentProfileId != 0L) {
                        TextButton(onClick = { onSelect(null) }) { Text("Unlink profile") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

