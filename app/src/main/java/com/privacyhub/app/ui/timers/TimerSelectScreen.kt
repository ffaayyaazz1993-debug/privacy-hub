package com.privacyhub.app.ui.timers

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.model.NodePriority
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.service.FocusSessionService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

/**
 * Node-first timer start. One row of three dropdowns does the configuring:
 * Priority | Timer mode (Ascent counts up like a stopwatch, Descent counts
 * down a focus duration) | Focus (the countdown length; disabled for Ascent,
 * which runs without a target). Nothing starts until Start Timer is pressed,
 * so a long-press on a node never silently launches a timer. Priority is
 * written to the node when the timer starts.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TimerSelectScreen(nodeId: Long, onBack: () -> Unit, onOpenTimers: () -> Unit = {}) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var node by remember { mutableStateOf<NodeEntity?>(null) }
    var projectName by remember { mutableStateOf("") }
    val nodeSessions by repo.sessions.observeByNode(nodeId).collectAsStateWithLifecycle(initialValue = emptyList())
    val activeHere = nodeSessions.filter { it.status == SessionStatus.RUNNING || it.status == SessionStatus.PAUSED }

    var priority by remember { mutableStateOf(NodePriority.NONE) }
    var ascent by remember { mutableStateOf(false) }
    var minutes by remember { mutableIntStateOf(25) }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(nodeId) {
        val n = repo.nodes.get(nodeId) ?: return@LaunchedEffect
        node = n
        projectName = repo.projects.get(n.projectId)?.title ?: ""
        priority = NodePriority.from(n.priority)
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
            // One row of three dropdowns. Hand-rolled instead of
            // ExposedDropdownMenuBox: the outlined-field label notch eats
            // vertical space, and on a narrow phone the default font wrapped
            // the values mid-word ("No/ne", "Des/cen/t"), which misaligned
            // the three boxes. Here each field is a fixed-height strip with
            // its label above, so tops, bottoms and text baselines all line up.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top) {
                // Priority
                var priMenu by remember { mutableStateOf(false) }
                Column(Modifier.weight(1.2f)) {
                    Text("Priority", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                    Box {
                        Row(Modifier.fillMaxWidth().height(40.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                            .clickable { priMenu = true }
                            .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(priority.label, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Start)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                                modifier = Modifier.width(20.dp).height(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = priMenu, onDismissRequest = { priMenu = false }) {
                            NodePriority.entries.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.label) },
                                    onClick = { priority = p; priMenu = false }
                                )
                            }
                        }
                    }
                }
                // Timer mode
                var modeMenu by remember { mutableStateOf(false) }
                Column(Modifier.weight(1.35f)) {
                    Text("Timer Mode", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                    Box {
                        Row(Modifier.fillMaxWidth().height(40.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                            .clickable { modeMenu = true }
                            .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (ascent) "Ascent" else "Descent", fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Start)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                                modifier = Modifier.width(20.dp).height(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                            DropdownMenuItem(text = { Text("Ascent") }, onClick = { ascent = true; modeMenu = false })
                            DropdownMenuItem(text = { Text("Descent") }, onClick = { ascent = false; modeMenu = false })
                        }
                    }
                }
                // Focus duration (Descent only; greyed out for the Ascent stopwatch)
                var focusMenu by remember { mutableStateOf(false) }
                Column(Modifier.weight(1f)) {
                    Text("Focus", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                    Box {
                        Row(Modifier.fillMaxWidth().height(40.dp)
                            .border(1.dp,
                                if (ascent) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outline,
                                RoundedCornerShape(8.dp))
                            .background(
                                if (ascent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(8.dp))
                            .clickable(enabled = !ascent) { focusMenu = true }
                            .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (ascent) "-" else minutes.toString(),
                                fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Start,
                                color = if (ascent) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                                modifier = Modifier.width(20.dp).height(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = focusMenu, onDismissRequest = { focusMenu = false }) {
                            listOf(1, 5, 10, 15, 25, 30, 45, 60, 90).forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("$m min") },
                                    onClick = { minutes = m; focusMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (ascent) {
                Text("Counts up from 00:00:00 until you stop it. No target time needed.",
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                OutlinedTextField(value = minutes.toString(),
                    onValueChange = { minutes = (it.toIntOrNull() ?: minutes).coerceIn(1, 600) },
                    label = { Text("Custom minutes") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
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
                    if (priority.value != n.priority) {
                        repo.nodes.update(n.copy(priority = priority.value))
                    }
                    val mode = if (ascent) TimerType.STOPWATCH else TimerType.COUNTDOWN
                    val planned = if (ascent) 0 else minutes * 60
                    val autoName = "${n.title} - ${if (ascent) "Ascent" else "Descent"}"
                    MultiTimerMonitor.manager.startTimer(autoName, n.projectId, n.id,
                        SessionType.FOCUS, planned, mode, "")
                    FocusSessionService.start(context)
                    onBack()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Start Timer") }
            Spacer(Modifier.height(24.dp))
        }
    }
}