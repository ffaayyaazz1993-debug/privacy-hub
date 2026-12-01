package com.privacyhub.app.ui.focus

import android.app.Activity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.model.NodePriority
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.ui.animation.IosMotion
import com.privacyhub.app.ui.repository
import com.privacyhub.app.util.formatClock
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.cos
import kotlin.math.sin

/**
 * The only two timer modes the app offers: Ascent counts up from zero like a
 * stopwatch, Descent counts down from the planned duration like a countdown.
 * Every other TimerType is hidden from the user-facing mode selector.
 */
private val TIMER_MODES = listOf("Ascent" to TimerType.STOPWATCH, "Descent" to TimerType.COUNTDOWN)

/** User-facing label for a stored timer type. */
private fun modeLabel(t: TimerType): String = when (t) {
    TimerType.STOPWATCH -> "Ascent"
    TimerType.COUNTDOWN -> "Descent"
    else -> t.name
}

@Composable
fun FocusScreen(onGoMaps: () -> Unit, onGoTimers: () -> Unit = {},
                onChooseNode: () -> Unit = onGoMaps, pickedNode: NodeEntity? = null,
                onNewProfile: () -> Unit = onGoTimers,
                onOpenProfile: (Long) -> Unit = {}) {
    val repo = repository()
    val vm: FocusViewModel = viewModel(factory = viewModelFactory { initializer { FocusViewModel(repo) } })
    val active by vm.active.collectAsStateWithLifecycle()
    val project by vm.activeProject.collectAsStateWithLifecycle()
    val node by vm.activeNode.collectAsStateWithLifecycle()
    val suggested by vm.suggestedNode.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val detoxSummary by vm.detoxSummary.collectAsStateWithLifecycle("")
    // latestCompletedFocus is no longer observed: its learning-review card was removed.
    val intervalInfo by vm.intervalInfo.collectAsStateWithLifecycle("")
    val customTimers by vm.customTimers.collectAsStateWithLifecycle(emptyList())
    val profileEntries by vm.profiles.collectAsStateWithLifecycle(emptyList())
    val timerRows by MultiTimerMonitor.rows.collectAsStateWithLifecycle()
        val view = LocalView.current

    var mode by remember { mutableStateOf(TimerType.POMODORO) }
    var customMinutes by remember { mutableIntStateOf(25) }
    var customName by remember { mutableStateOf("") }
    var showElapsed by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
        var menuOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(fullScreen) {
        val controller = WindowCompat.getInsetsController((view.context as Activity).window, view)
        if (fullScreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else controller.show(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val s = active
    val isFocus = s?.type == SessionType.FOCUS
    val kind = when (s?.type) {
        SessionType.FOCUS -> if (s != null) com.privacyhub.app.domain.pomodoro.TimerMath.label(s.timerType) else "READY"
        SessionType.SHORT_BREAK -> "SHORT BREAK"; SessionType.LONG_BREAK -> "LONG BREAK"; else -> "READY"
    }
    val selectedConfig = TimerConfig(workSeconds = customMinutes * 60,
        restSeconds = settings.shortBreakSeconds, rounds = if (mode == TimerType.INTERVAL) 3 else 1,
        label = customName.trim())
    val plannedForMode = when (mode) {
        TimerType.STOPWATCH -> 0
        TimerType.POMODORO -> settings.focusDurationSeconds
        TimerType.INTERVAL -> selectedConfig.workSeconds * selectedConfig.rounds +
            selectedConfig.restSeconds * (selectedConfig.rounds - 1)
        else -> customMinutes * 60
    }
    // No dashboard-level notes state: the field it fed was removed, and the
    // learning-review card that also carried a summary field is gone too.

    Box(Modifier.fillMaxSize()) {
        // Bottom padding leaves room so the last profile card can scroll clear of the
        // bottom-right FAB instead of being covered by it.
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 88.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onGoMaps) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back to mind maps") }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Restart session") }, leadingIcon = { Icon(Icons.Rounded.Replay, null) },
                        onClick = { menuOpen = false; if (s != null) vm.restart() })
                    DropdownMenuItem(text = { Text("Open mind maps") }, onClick = { menuOpen = false; onGoMaps() })
                }
            }
        }

        // No header title/subtitle: the topic context moved into each profile row.
        FocusStartPage(
            entries = profileEntries.map { e ->
                val p = e.timer
                val rowNode = e.node ?: (node ?: pickedNode)
                val linked = timerRows.lastOrNull { it.profileId == p.id }
                FocusStartEntry(
                    // The profile name IS the node title, so the row shows it as
                    // the card title; the stale saved name is only a fallback
                    // when no node is linked.
                    title = rowNode?.title?.ifBlank { null } ?: p.name,
                    badge = linked?.let {
                        // A running break must be labelled as a break, not by its
                        // countdown mode, or the dashboard reads "Descent".
                        val kind = when (it.sessionType) {
                            SessionType.SHORT_BREAK -> "Short break"
                            SessionType.LONG_BREAK -> "Long break"
                            else -> modeLabel(it.mode)
                        }
                        "$kind · ${it.status} · ${it.display}"
                    },
                    nodeTitle = rowNode?.title,
                    nodeProject = e.projectTitle ?: project?.title,
                    nodeDone = rowNode?.status == NodeStatus.COMPLETED,
                    nodeDoneSessions = rowNode?.completedSessions ?: 0,
                    nodePlanned = rowNode?.estimatedSessions ?: 0,
                    priority = NodePriority.from(rowNode?.priority ?: 0),
                    onToggleDone = { rowNode?.let { vm.toggleNodeDone(it) } },
                    onDismissNode = { if (s != null) vm.stop() else onGoMaps() },
                    onDelete = { pendingDelete = p.id },
                                    controls = if (linked != null) {
                        {
                            ProfileTimerControls(
                                running = linked.status == "RUNNING",
                                isStopwatch = linked.mode == TimerType.STOPWATCH,
                                onComplete = { vm.complete() },
                                onRestart = { vm.restart() },
                                onEnd = { vm.stop() },
                                onLap = { vm.addLap() })
                        }
                    } else null,
                    icon = when (linked?.mode ?: p.timerType) {
                        TimerType.POMODORO -> Icons.Rounded.Timer
                        TimerType.STOPWATCH -> Icons.Rounded.PlayArrow
                        else -> Icons.Rounded.SkipNext
                    }) { onOpenProfile(p.id) }
            }
        )

        // The topic context now lives inside each profile row (ProfileNodeTag), so the
        // standalone card only appears when there is no profile row to host it.
                val shownNode = node ?: pickedNode
                if (customTimers.isEmpty() && (s != null || shownNode != null)) {
            Spacer(Modifier.height(16.dp))
            TaskCard(node = if (s == null || isFocus) shownNode else null, projectTitle = project?.title, session = s,
                onToggleDone = { n -> vm.toggleNodeDone(n) },
                onDismiss = { if (s != null) vm.stop() else onGoMaps() },
                onPick = onChooseNode)
        }

        if (detoxSummary.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Digital Detox active", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    Text(detoxSummary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // The symbol-only session row (Complete / Restart / Skip / Lap / End) was
        // removed: those actions now live inside each profile row as
        // ProfileTimerControls, so the dashboard no longer shows them twice.


        // The learning-review card ("What did you accomplish in this session?")
        // was removed from the dashboard: no post-session card, no tabs at the
        // bottom of this screen.
        }
        FloatingActionButton(
            onClick = onNewProfile,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New focus profile")
        }
        // Destructive action is confirmed at screen level so it cannot be
        // triggered by a stray tap inside the scrolling dashboard list.
        pendingDelete?.let { delId ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete this focus profile?") },
                text = { Text("The profile and its saved settings will be removed.") },
                confirmButton = {
                    TextButton(onClick = { vm.deleteCustomTimer(delId); pendingDelete = null }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
                })
        }
    }
}

@Composable
private fun IosActionButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, IosMotion.pressSpring, label = "pressScale")
    Button(onClick = onClick, interactionSource = source,
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }) {
        Icon(icon, contentDescription = null); Spacer(Modifier.size(8.dp)); Text(label)
    }
}

@Composable
fun FocusProfileScreen(profileId: Long = 0L, onBack: () -> Unit,
                       onStarted: () -> Unit = onBack,
                       onChooseNode: () -> Unit, pickedNode: NodeEntity?) {
    val repo = repository()
    val vm: FocusViewModel = viewModel(factory = viewModelFactory { initializer { FocusViewModel(repo) } })
    val settings by vm.settings.collectAsStateWithLifecycle()
    val suggested by vm.suggestedNode.collectAsStateWithLifecycle()
    val activeProfile by vm.active.collectAsStateWithLifecycle()
    val profileEntries by vm.profiles.collectAsStateWithLifecycle()
    var savedName by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(TimerType.STOPWATCH) }
    var loadedConfig by remember { mutableStateOf<TimerConfig?>(null) }
    // Per-profile durations: the user picks the focus and break lengths here and
    // they are saved into this profile's own config, independent of the global
    // Settings sliders (which remain the fallback for a never-saved profile).
    var focusMinutes by remember { mutableIntStateOf(25) }
    var breakMinutes by remember { mutableIntStateOf(5) }
    LaunchedEffect(profileId) {
        if (profileId != 0L) {
            vm.loadCustomTimer(profileId)?.let { (t, cfg) ->
                savedName = t.name
                mode = t.timerType
                loadedConfig = cfg
                if (cfg.workSeconds > 0) focusMinutes = cfg.workSeconds / 60
                if (cfg.restSeconds > 0) breakMinutes = cfg.restSeconds / 60
            }
        } else {
            loadedConfig = TimerConfig(workSeconds = settings.focusDurationSeconds,
                restSeconds = settings.shortBreakSeconds, rounds = 1)
            focusMinutes = settings.focusDurationSeconds / 60
            breakMinutes = settings.shortBreakSeconds / 60
        }
    }

    // The profile name IS the linked node's title — there is no name field.
    // A freshly picked node renames the profile; otherwise the saved name stays.
    // The node is resolved through this profile's own latest session so editing
    // a profile never silently acts on some unrelated recently-used node.
    val node = pickedNode
        ?: profileEntries.firstOrNull { it.timer.id == profileId }?.node
        ?: suggested
    val name = node?.title?.trim().orEmpty().ifBlank { savedName }
    val priority = NodePriority.from(node?.priority ?: 0)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back") }
            Spacer(Modifier.weight(1f))
            Text(if (profileId == 0L) "New focus profile" else "Edit focus profile",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        IconButton(onClick = onChooseNode) {
            Icon(Icons.Rounded.Hub, contentDescription = "Choose a node",
                tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(4.dp))
        // No "Profile name" field: the selected node's title IS the profile name,
        // so it is displayed as the screen title instead of an editable field.
        Text(node?.title?.takeIf { it.isNotBlank() } ?: "No node selected",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        if (priority != NodePriority.NONE) {
            Spacer(Modifier.height(4.dp))
            PriorityPill(priority)
        }
        Spacer(Modifier.height(12.dp))
        Text("Priority", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        // Priority is node data: a tap writes straight to the node, so the
        // profile's Save button has nothing to do with it.
        if (node != null) {
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                NodePriority.entries.forEach { p ->
                    val active = p == priority
                    val shape = RoundedCornerShape(10.dp)
                    Box(Modifier.clip(shape)
                            .background(if (active) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, if (active) MaterialTheme.colorScheme.primary
                                          else MaterialTheme.colorScheme.outline, shape)
                            .clickable { vm.setNodePriority(node, p) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(p.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            Text("Link a node first", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        // Timer numbers: the user picks any duration for this profile here.
        Text("Durations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        DurationStepper("Focus", focusMinutes, max = 180) { focusMinutes = it }
        Spacer(Modifier.height(6.dp))
        DurationStepper("Short break", breakMinutes, max = 60) { breakMinutes = it }
        Spacer(Modifier.height(4.dp))
        Text("Save keeps these numbers on this profile.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text("Timer mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            TIMER_MODES.forEach { (label, t) ->
                val active = mode == t
                val shape = RoundedCornerShape(10.dp)
                Box(Modifier.clip(shape)
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, if (active) MaterialTheme.colorScheme.primary
                                      else MaterialTheme.colorScheme.outline, shape)
                        .clickable { mode = t }
                        .padding(horizontal = 6.dp, vertical = 4.dp)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        // The ring must reflect THIS profile's live timer (profileId match), not a
        // hardcoded idle state — otherwise the dashboard shows a running timer
        // while the screen inside the profile stays frozen at 25:00.
        val linked = activeProfile?.takeIf { profileId != 0L && it.profileId == profileId }
        // A break session must read as a break, not as its underlying countdown
        // mode, otherwise the ring label says "Descent" during a 5-minute rest.
        val isBreak = linked?.type == SessionType.SHORT_BREAK || linked?.type == SessionType.LONG_BREAK
        val ringLabel = linked?.let { s ->
            when (s.type) {
                SessionType.SHORT_BREAK -> "Short break"
                SessionType.LONG_BREAK -> "Long break"
                else -> modeLabel(s.timerType)
            }
        } ?: modeLabel(mode)
        // While a break runs, the ring must count that break's own duration
        // down, otherwise it freezes on the profile's 25:00 planned value.
        val ringPlanned = if (isBreak) (linked?.plannedDurationSeconds
                                ?: (breakMinutes * 60).toLong()).toLong()
                          else (focusMinutes * 60).toLong()
        DottedTimerRing(clock = vm.timer, showElapsed = false,
            plannedSeconds = ringPlanned,
            hasSession = linked != null,
            label = ringLabel,
            ringSize = 190.dp)
        Spacer(Modifier.height(16.dp))
        // One row of superimposed action pairs. Start/Restart/Skip share a slot (Start
        // while idle, Restart on a running focus timer, Skip to leave a break and
        // resume focus) and Pause/Resume share a slot (Pause while running,
        // Resume while paused). There is no Stop button. A short-break button
        // sits beside them and a small Save sits below.
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            val pad = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            if (linked == null) {
                Button(onClick = {
                    val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                        .copy(workSeconds = focusMinutes * 60,
                              restSeconds = breakMinutes * 60,
                              label = name)
                    val planned = if (mode == TimerType.STOPWATCH) 0 else focusMinutes * 60
                    vm.startTimer(mode, node?.projectId ?: 0L, node?.id ?: 0L, planned, cfg,
                        sessionName = name.ifBlank { mode.name }, profileId = profileId)
                    // Stay on this screen: the very same slot must now render as
                    // Restart so the user sees the button flip in place.
                }, contentPadding = pad) { Text("Start", maxLines = 1) }
            } else if (isBreak) {
                // During a break this slot must let the user get back to work, not
                // restart the rest: Skip ends the break and immediately resumes
                // the profile's own focus timer on the same node.
                OutlinedButton(onClick = {
                    val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                        .copy(workSeconds = focusMinutes * 60,
                              restSeconds = breakMinutes * 60,
                              label = name)
                    val planned = if (mode == TimerType.STOPWATCH) 0 else focusMinutes * 60
                    vm.skipBreakAndResume(node?.projectId ?: 0L, node?.id ?: 0L, profileId,
                        resumeType = mode, plannedSeconds = planned, config = cfg,
                        sessionName = name)
                }, contentPadding = pad) { Text("Skip", maxLines = 1) }
            } else {
                Button(onClick = { vm.restart() }, contentPadding = pad) { Text("Restart", maxLines = 1) }
            }
            if (linked != null) {
                if (linked.status == SessionStatus.RUNNING) {
                    Button(onClick = { vm.pause() }, contentPadding = pad) { Text("Pause", maxLines = 1) }
                } else {
                    Button(onClick = { vm.resume() }, contentPadding = pad) { Text("Resume", maxLines = 1) }
                }
            }
            // Pomodoro-style short break: starts the settings-configured rest
            // duration on this profile's own node, so the cycle focus → short
            // break → focus works without leaving the profile.
            if (node != null && !isBreak) {
                OutlinedButton(onClick = {
                    vm.startBreak(node.projectId, node.id, profileId,
                        overrideSeconds = breakMinutes * 60)
                }, contentPadding = pad) { Text("Break", maxLines = 1) }
            }
        }
        Spacer(Modifier.height(8.dp))
        // Small Save action, centred and clearly secondary to the timer controls.
        Button(onClick = {
            // The profile name is the selected node's title, so an unlinked
            // profile has nothing meaningful to save yet.
            val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                .copy(workSeconds = focusMinutes * 60,
                      restSeconds = breakMinutes * 60,
                      label = name)
            vm.saveCustomTimer(
                name.ifBlank { "Focus ${settings.focusDurationSeconds / 60}m" },
                mode,
                cfg,
                id = profileId
            )
            onBack()
        }, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 4.dp)) {
            Text("Save", style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * One dashboard profile row. [nodeTitle]..[onDismissNode] carry the mind-map
 * topic context that used to live in a separate card below the dashboard: the
 * completion checkbox, the session-progress dots and the dismiss action now
 * render inside the row so the topic and the profile interoperate together.
 */
private data class FocusStartEntry(val title: String, val icon: ImageVector, val badge: String? = null,
                                   val controls: (@Composable () -> Unit)? = null,
                                   val nodeTitle: String? = null, val nodeProject: String? = null,
                                   val nodeDone: Boolean = false,
                                   val nodeDoneSessions: Int = 0, val nodePlanned: Int = 0,
                                   val priority: NodePriority = NodePriority.NONE,
                                   val onToggleDone: (() -> Unit)? = null,
                                   val onDismissNode: (() -> Unit)? = null,
                                   val onDelete: () -> Unit = {},
                                   val onClick: () -> Unit)

@Composable
private fun FocusStartPage(title: String? = null, subtitle: String? = null,
                           entries: List<FocusStartEntry>) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    var query by remember { mutableStateOf("") }
    val shown = entries.filter { it.title.contains(query.trim(), ignoreCase = true) }
    Card(Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text("FOCUS DASHBOARD", style = MaterialTheme.typography.labelSmall,
                color = ink.copy(alpha = 0.7f))
            // The topic title/subtitle live inside each profile row (ProfileNodeTag),
            // so the header stays clean and has nothing extra to show.
            if (title != null) {
                Spacer(Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = ink)
            }
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = ink.copy(alpha = 0.75f))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = query, onValueChange = { query = it },
                label = { Text("Search focus profiles") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text("No focus profile yet", style = MaterialTheme.typography.bodySmall, color = ink)
            } else {
                // Every profile is its own card with a gap between cards, so the
                // list reads as separate items instead of one continuous block.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { e ->
                        Card(Modifier.fillMaxWidth().clickable { e.onClick() },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(e.icon, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(e.title, style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    if (e.badge != null) {
                                        Text(e.badge, style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (e.controls != null) {
                                        Spacer(Modifier.height(6.dp))
                                        e.controls.invoke()
                                    }
                                    if (e.nodeTitle != null) {
                                        Spacer(Modifier.height(6.dp))
                                        ProfileNodeTag(e)
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                                ProfileRowMenu(onEdit = e.onClick, onDelete = e.onDelete)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Compact per-profile timer controls shown on the dashboard card. */
@Composable
private fun ProfileTimerControls(running: Boolean, isStopwatch: Boolean,
                                 onComplete: () -> Unit, onRestart: () -> Unit,
                                 onEnd: () -> Unit, onLap: () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onRestart) { Text("Restart", style = MaterialTheme.typography.labelSmall) }
        TextButton(onClick = onComplete) { Text("Complete", style = MaterialTheme.typography.labelSmall) }
        if (running && isStopwatch) {
            TextButton(onClick = onLap) { Text("Lap", style = MaterialTheme.typography.labelSmall) }
        }
        TextButton(onClick = onEnd) { Text("End", style = MaterialTheme.typography.labelSmall) }
    }
}



/**
 * Standard overflow (three-dot) menu for a dashboard profile row: Edit opens
 * the profile editor (same target as tapping the row), Delete asks the screen
 * for confirmation before removing the profile.
 */
@Composable
private fun ProfileRowMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Profile actions",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Edit") },
                onClick = { expanded = false; onEdit() })
            DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                onClick = { expanded = false; onDelete() })
        }
    }
}

/**
 * Duration row for a profile: type any minute count (1..max) or step by 1.
 * Per-profile durations live in the profile's own TimerConfig, so each profile
 * can carry its own focus and break lengths independent of the global setting.
 */
@Composable
private fun DurationStepper(label: String, minutes: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f))
        TextButton(onClick = { if (minutes > 1) onChange(minutes - 1) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
            Text("−", style = MaterialTheme.typography.titleMedium)
        }
        // Free-form entry: any minute value the user wants, clamped on commit.
        var text by remember(minutes) { mutableStateOf(minutes.toString()) }
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(3)
                text = digits
                digits.toIntOrNull()?.let { n ->
                    onChange(n.coerceIn(1, max).takeIf { it > 0 } ?: 1)
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(72.dp),
            textStyle = MaterialTheme.typography.bodyMedium)
        Text(" min", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { if (minutes < max) onChange(minutes + 1) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
            Text("+", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Small coloured label for a node priority, reused on card and profile screen. */
@Composable
fun PriorityPill(priority: NodePriority) {
    if (priority == NodePriority.NONE) return
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (priority) {
        NodePriority.HIGH -> cs.errorContainer to cs.onErrorContainer
        NodePriority.MEDIUM -> cs.tertiaryContainer to cs.onTertiaryContainer
        NodePriority.LOW -> cs.secondaryContainer to cs.onSecondaryContainer
        else -> cs.surfaceVariant to cs.onSurfaceVariant
    }
    Box(Modifier.clip(RoundedCornerShape(7.dp)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(priority.label, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium, maxLines = 1, color = fg)
    }
}

/**
 * Topic context rendered INSIDE a dashboard profile row: the linked mind-map
 * topic, its completion checkbox, session-progress dots and a dismiss action.
 * This replaces the separate card that used to sit below the dashboard, so the
 * topic and its profile share one interactive surface.
 */
@Composable
private fun ProfileNodeTag(e: FocusStartEntry) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = e.nodeDone,
            onCheckedChange = { e.onToggleDone?.invoke() },
            modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            // The row title is already the node title, so only print it again
            // when it differs from the profile name (no duplicate line).
            if (e.nodeTitle != null && e.nodeTitle != e.title) {
                Text(e.nodeTitle, style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurface)
            }
            if (e.nodeProject != null) {
                Text(e.nodeProject, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val dots = if (e.nodePlanned > 0) minOf(e.nodePlanned, 8)
                   else minOf(e.nodeDoneSessions, 8)
        if (dots > 0) {
            Spacer(Modifier.width(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(dots) { i ->
                    Box(Modifier.size(8.dp).background(
                        Color(if (i < e.nodeDoneSessions) 0xFFE57373.toInt()
                              else 0x55E57373.toInt()),
                        CircleShape))
                }
            }
        }
        if (e.priority != NodePriority.NONE) {
            Spacer(Modifier.width(6.dp))
            PriorityPill(e.priority)
        }
        if (e.onDismissNode != null) {
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = e.onDismissNode, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun DottedTimerRing(clock: StateFlow<FocusViewModel.TimerUiState>, showElapsed: Boolean,
                            plannedSeconds: Long, hasSession: Boolean, label: String,
                            ringSize: Dp = 264.dp) {
    // Only this composable subscribes to the ticker: the rest of the screen
    // stays put while the countdown runs.
    val timer by clock.collectAsStateWithLifecycle()
    val progress = timer.progress
    val seconds = if (showElapsed) (plannedSeconds - timer.remainingSeconds).coerceAtLeast(0)
                  else if (hasSession) timer.remainingSeconds else plannedSeconds
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.outlineVariant
    val ticks = 60
    // Ring geometry is proportional to the requested size so the profile screen
    // can shrink it and keep Start/Save visible without scrolling.
    val scale = ringSize / 264.dp
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ringSize)) {
        // Static tick geometry is built once per size/colour change; only the
        // active prefix and the arc are redrawn on each timer tick.
        Box(Modifier.fillMaxSize().drawWithCache {
            val cx = size.width / 2; val cy = size.height / 2
            val r = minOf(size.width, size.height) * 0.44f
            val minor = Path(); val major = Path()
            val ends = ArrayList<Pair<Offset, Offset>>(ticks)
            for (i in 0 until ticks) {
                val angle = (-90f + i * 360f / ticks) * (Math.PI / 180.0).toFloat()
                val outer = r
                val inner = r - if (i % 5 == 0) 14.dp.toPx() * scale else 8.dp.toPx() * scale
                val start = Offset(cx + inner * cos(angle), cy + inner * sin(angle))
                val end = Offset(cx + outer * cos(angle), cy + outer * sin(angle))
                ends += start to end
                val path = if (i % 5 == 0) major else minor
                path.moveTo(start.x, start.y); path.lineTo(end.x, end.y)
            }
            val minorStroke = Stroke(width = 1.5.dp.toPx())
            val majorStroke = Stroke(width = 3.dp.toPx())
            onDrawBehind {
                drawPath(minor, dim, style = minorStroke)
                drawPath(major, dim, style = majorStroke)
                val active = (progress.coerceIn(0f, 1f) * ticks).toInt()
                for (i in 0 until active) {
                    val (start, end) = ends[i]
                    drawLine(primary, start, end, if (i % 5 == 0) 3.dp.toPx() * scale else 1.5.dp.toPx() * scale)
                }
                val arcInset = 20.dp.toPx() * scale
                drawArc(color = primary, startAngle = -90f, sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false, topLeft = Offset(cx - r + arcInset, cy - r + arcInset),
                    size = Size(2 * (r - arcInset), 2 * (r - arcInset)), style = Stroke(width = 2.dp.toPx() * scale))
            }
        })
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatClock(seconds), fontSize = 42.sp * scale, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TaskCard(node: NodeEntity?, projectTitle: String?, session: FocusSessionEntity?,
                     onToggleDone: (NodeEntity) -> Unit, onDismiss: () -> Unit, onPick: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node != null) {
                    Checkbox(checked = node.status == NodeStatus.COMPLETED, onCheckedChange = { onToggleDone(node) })
                    Column(Modifier.weight(1f)) {
                        Text(node.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(projectTitle ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text("No topic selected", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Pick a mind-map node to link this session", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Dismiss") }
            }
            val done = node?.completedSessions ?: session?.let { 0 } ?: 0
            val planned = node?.estimatedSessions ?: 0
            val dots = if (planned > 0) minOf(planned, 8) else minOf(done, 8)
            if (dots > 0) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(dots) { i ->
                        Box(Modifier.size(10.dp).padding(1.dp),
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(8.dp).background(
                                Color(if (i < done) 0xFFE57373.toInt() else 0x55E57373.toInt()),
                                CircleShape))
                        }
                    }
                }
            }
            if (node == null) TextButton(onClick = onPick) { Text("Choose a node") }
        }
    }
}
