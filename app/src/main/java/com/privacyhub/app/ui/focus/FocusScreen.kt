package com.privacyhub.app.ui.focus

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import com.google.gson.Gson
import com.privacyhub.app.data.db.CustomTimerEntity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Badge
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
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.ui.maps.SectionBlockedPanel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.domain.model.NodePriority
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.ui.animation.IosMotion
import com.privacyhub.app.ui.detox.TimerDetoxLink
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
fun FocusScreen(onGoMaps: () -> Unit,
                onChooseNode: () -> Unit = onGoMaps, pickedNode: NodeEntity? = null,
                onNewProfile: () -> Unit = {},
                onOpenProfile: (Long) -> Unit = {},
                onOpenSession: (Long) -> Unit = {}) {
    val repo = repository()
    val vm: FocusViewModel = viewModel(factory = viewModelFactory { initializer { FocusViewModel(repo) } })
    val active by vm.active.collectAsStateWithLifecycle()
    val project by vm.activeProject.collectAsStateWithLifecycle()
    val node by vm.activeNode.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val detoxSummary by vm.detoxSummary.collectAsStateWithLifecycle("")
    val activePomodoros by vm.activePomodoros.collectAsStateWithLifecycle(0)
    val pomodoroSummary by vm.pomodoroSummary.collectAsStateWithLifecycle("")
    // latestCompletedFocus is no longer observed: its learning-review card was removed.
    val intervalInfo by vm.intervalInfo.collectAsStateWithLifecycle("")
    val customTimers by vm.customTimers.collectAsStateWithLifecycle(emptyList())
    val profileEntries by vm.profiles.collectAsStateWithLifecycle(emptyList())
    val timerRows by MultiTimerMonitor.rows.collectAsStateWithLifecycle()
    val focusIntra = settings.focusIntraEnabled
    val focusInter = settings.focusInterEnabled
    if (!focusIntra && !focusInter) {
        SectionBlockedPanel("Focus")
        return
    }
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
                // A profile's node comes only from that profile's own latest
                // session — never fall back to the globally active session's node
                // or the last picked node, or a fresh profile with no session yet
                // gets mislabeled with another profile's node (Branch 3).
                val rowNode = e.node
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
                    nodeProject = e.projectTitle,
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
                                        },
                                        // The card dial reads the same seconds the profile screen's
                                                                                // dial reads, so the outer card mirrors the inner timer.
                                                                                // Stopwatches (Ascent) run the hands up from elapsed;
                                                                                // countdowns (Descent focus, short break) run them down
                                                                                // from the remaining time.
                                                                                dialElapsed = if (linked?.mode == TimerType.STOPWATCH)
                                                                                    linked?.elapsedSeconds else linked?.remainingSeconds,
                                                                                dialAscent = linked?.mode == TimerType.STOPWATCH,
                                                                                ) { onOpenProfile(p.id) }
            }
        )

        // The topic context now lives inside each profile row (ProfileNodeTag), so the
        // standalone card only appears when there is no profile row to host it.
                val shownNode = node ?: pickedNode
                // Node-started (unlinked) sessions are independent clocks: each one
                // gets its own dashboard card whenever it runs, whether or not any
                // focus profile exists. Profile rows above never hide them.
                val unlinkedRows = timerRows.filter { it.profileId == 0L }
                unlinkedRows.forEach { row ->
                    Spacer(Modifier.height(10.dp))
                    UnlinkedSessionCard(row = row, onClick = { onOpenSession(row.id) })
                }
                // Planner interop: tasks with Focus mode on surface here in single timer
        // mode - task name with its project name, tap starts the single timer.
        val singleTimer = settings.focusSingleTimerEnabled && !settings.focusMultiTimerEnabled
        val focusTasks by repo.observeFocusTasks.collectAsStateWithLifecycle(emptyList())
        val allProjects by repo.projects.observeAll().collectAsStateWithLifecycle(emptyList())
        val projectNames = remember(allProjects) { allProjects.associate { it.id to it.title } }
        if (focusInter && singleTimer && focusTasks.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Planner tasks", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    focusTasks.forEach { t ->
                        val project = t.projectId?.let { projectNames[it] }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!project.isNullOrBlank()) {
                                    Text(project, style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = { vm.startTaskFocus(t.id, t.title, project) }) { Text("Start") }
                        }
                    }
                }
            }
        }

        if (profileEntries.isEmpty() && unlinkedRows.isEmpty() && s == null && shownNode != null) {
            Spacer(Modifier.height(16.dp))
                        // The running session lives here on the dashboard: its card carries the
                                    // pomodoro counter line, and the dismiss button stops it.
                        TaskCard(node = if (s == null || isFocus) shownNode else null, projectTitle = project?.title, session = s,
                                                    pomodoroLabel = pomodoroSummary,
                            onToggleDone = { n -> vm.toggleNodeDone(n) },
                            onDismiss = { if (s != null) vm.stop() else onGoMaps() },
                            onPick = onChooseNode,
                            onClick = { s?.let { onOpenSession(it.id) } })
        }

        if (detoxSummary.isNotBlank() && focusInter) {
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
        Box(Modifier.align(Alignment.BottomEnd)) {
                    FloatingActionButton(
                        onClick = onNewProfile,
                        modifier = Modifier.padding(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "New focus profile")
                    }
                    if (activePomodoros > 0) {
                        Badge(modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                            Text("$activePomodoros")
                        }
                    }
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

enum class FocusSelectionMode { NODE, PROJECT, NONE }

@Composable
fun FocusProfileScreen(initialProfileId: Long = 0L, onBack: () -> Unit,
                       onStarted: () -> Unit = onBack,
                       onChooseNode: () -> Unit, pickedNode: NodeEntity?,
                       boundSessionId: Long = 0L,
                       pickedProject: ProjectEntity? = null,
                       onChooseProject: () -> Unit = {},
                                               // Select Task journey row: Focus Profile -> Planner To-do -> project -> task.
                                               onChooseTask: () -> Unit = {},
                                               taskPicked: com.privacyhub.app.data.db.TodoItemEntity? = null,
                                              selectionMode: FocusSelectionMode = FocusSelectionMode.NODE) {
    // The id this screen acts on. Starts as the route argument (0 for a brand-new
    // profile) and is replaced by the real id as soon as an auto-save creates the
    // row, so the screen keeps showing the live timer instead of a dead one.
    var profileId by remember { mutableStateOf(initialProfileId) }
            val repo = repository()
        val vm: FocusViewModel = viewModel(factory = viewModelFactory { initializer { FocusViewModel(repo) } })
        // The Select Task / Clear journey acts on the profile row on screen.
        LaunchedEffect(profileId) { if (profileId != 0L) vm.attachProfile(profileId) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val focusInter = settings.focusInterEnabled
    val activeTimers by vm.activeTimers.collectAsStateWithLifecycle()
    val profileEntries by vm.profiles.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()
    val livePomodoros by vm.activePomodoros.collectAsStateWithLifecycle(0)
    val customTimers by vm.customTimers.collectAsStateWithLifecycle(emptyList())
        val detoxProfiles by vm.detoxProfiles.collectAsStateWithLifecycle(emptyList())
        val gson = remember { Gson() }
    var profileActivities by remember { mutableStateOf<List<Pair<CustomTimerEntity, TimerConfig>>>(emptyList()) }
        var showActivitiesDialog by remember { mutableStateOf(false) }
    var savedName by remember { mutableStateOf("") }
    // Intra mode: the profile name is typed here, not derived from a node or project.
    // null means "not typed yet" -> falls back to the saved row name.
    var profileNameInput by remember { mutableStateOf<String?>(null) }
    // The Planner → Focus journey: a task with Focus mode on already chose its
    // project and itself on the way here, so the profile screen shows both
    // instead of an empty picker row.
    val plannerFocusTasks by repo.observeFocusTasks.collectAsStateWithLifecycle(emptyList())
    val plannerProjects by repo.projects.observeAll().collectAsStateWithLifecycle(emptyList())
    val plannerProjectNames = remember(plannerProjects) { plannerProjects.associate { it.id to it.title } }
    // Name the user types for the paused elapsed-time snapshot.
    var elapsedName by remember { mutableStateOf("") }
    // Floating action button position — draggable within profile bounds only.
    // fabTargetX/Y is where the finger says the button belongs (updated once per
    // pointer event, clamped to the profile). fabX/Y is what is drawn, chasing the
    // target through a short animation: raw pointer coordinates carry finger noise,
    // and drawing that noise directly shows up as jitter. The animation is fast
    // enough to feel 1:1 while removing the per-event wobble.
    var fabTargetX by remember { mutableStateOf(0f) }
    var fabTargetY by remember { mutableStateOf(0f) }
    val fabX by animateFloatAsState(fabTargetX,
        animationSpec = tween(durationMillis = 60, easing = LinearOutSlowInEasing),
        label = "fabX")
    val fabY by animateFloatAsState(fabTargetY,
        animationSpec = tween(durationMillis = 60, easing = LinearOutSlowInEasing),
        label = "fabY")
    // Profile container and FAB sizes, so a drag can be clamped inside the profile.
    var profileBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var fabSize by remember { mutableStateOf(IntSize.Zero) }
    // The active profile row for this screen's profileId — used by the dial,
    // the action buttons and the paused row (which is pinned at Box level,
    // outside the scrollable Column, so it must be declared outside the Column).
    val linked = activeTimers.firstOrNull {
        (boundSessionId != 0L && it.id == boundSessionId) ||
        (boundSessionId == 0L && profileId != 0L && it.profileId == profileId)
    }
    var mode by remember { mutableStateOf(TimerType.STOPWATCH) }
    // A session-bound dial (dashboard running-card tap) follows the session's own
    // mode — the mind-map sheet's Ascent/Descent choice — not a profile default.
    LaunchedEffect(boundSessionId, linked?.id) {
        val l = linked
        if (boundSessionId != 0L && l != null) mode = l.timerType
    }
    // The dial clock follows THIS screen's session, so an independent timer
    // (node or profile) running alongside never drives the wrong dial.
    LaunchedEffect(linked?.id) { vm.bindClock(linked?.id ?: 0L) }
    var loadedConfig by remember { mutableStateOf<TimerConfig?>(null) }
    // Per-profile durations: the user picks the focus and break lengths here and
    // they are saved into this profile's own config, independent of the global
    // Settings sliders (which remain the fallback for a never-saved profile).
    // The dial reads hours : minutes now (regular clock face), not minutes : seconds.
    var focusHours by remember { mutableIntStateOf(0) }
        var focusMinutes by remember { mutableIntStateOf(25) }
            val cs = MaterialTheme.colorScheme
            // Confirmation flash: the label of the last control tap, shown for
            // about a second after it fires and then gone (the buttons are icons
            // now, so the word the user expects must appear briefly).
            var flashLabel by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(flashLabel) {
                if (flashLabel != null) {
                    kotlinx.coroutines.delay(1400)
                    flashLabel = null
                }
            }
                        var detoxEnabled by remember { mutableStateOf(false) }
                                                var detoxProfileId by remember { mutableStateOf<Long?>(null) }
                                                // Name of the detox profile actually guarding the running
                                                // session — authoritative over the saved preference, which a
                                                // resolution the domain layer made can outdate.
                                                var liveDetoxName by remember { mutableStateOf<String?>(null) }
                        var breakMinutes by remember { mutableIntStateOf(5) }
                var breakSeconds by remember { mutableIntStateOf(0) }
                // Hold a break's live seconds so the dial stays where the user stopped
                // it. The moment Stop ends the session the live clock goes null, and
                // without this the dial would snap back to the saved setpoint (05:00
                // by default) instead of showing the time actually spent.
                var stoppedBreakSeconds by remember { mutableStateOf<Long?>(null) }
                val liveBreakSeconds = if (linked != null &&
                    (linked.type == SessionType.SHORT_BREAK || linked.type == SessionType.LONG_BREAK)
                ) timer?.elapsedSeconds else null
                LaunchedEffect(liveBreakSeconds) {
                    if (liveBreakSeconds != null) stoppedBreakSeconds = liveBreakSeconds
                }
                LaunchedEffect(linked) {
                                    if (linked == null) {
                                        stoppedBreakSeconds?.let { e ->
                                            breakMinutes = ((e / 60L) % 60L).toInt()
                                            breakSeconds = (e % 60L).toInt()
                                        }
                                        // The stopped value is deliberately kept, not cleared: the
                                        // Short break tab's elapsed row reads it to show where the
                                        // user stopped so the break can be named and saved.
                                    }
                                }
        // Which duration the single rotary dial is currently driving.
                var dialTarget by remember { mutableStateOf("Focus") }
                // Saved Pomodoro Activities for the floating-plus dialog. Each tab
                // lists only its own kind of elapsed save: focus snapshots on the
                // Focus tab, break snapshots on the Short break tab — never mixed.
                LaunchedEffect(profileId, customTimers, dialTarget) {
                    val wantBreak = dialTarget == "Short break"
                    profileActivities = customTimers.mapNotNull { t ->
                            val cfg = gson.fromJson(t.configJson, TimerConfig::class.java) ?: TimerConfig()
                            // A row is an elapsed-time record when flagged, or when it
                            // carries an owner's profileId that is not its own id (rows
                            // saved before the flag existed). Plain profiles and timer
                            // templates are never activities — and the screen's own
                            // profile row is excluded explicitly so a saved profile does
                            // not show up in its own list.
                            val isRecord = cfg.elapsedRecord || (cfg.profileId != 0L && cfg.profileId != t.id)
                            if (isRecord && t.id != profileId &&
                                cfg.profileId == profileId && cfg.shortBreak == wantBreak) t to cfg else null
                        }.sortedByDescending { it.first.createdAt }
                }
        LaunchedEffect(profileId) {
            if (profileId != 0L) {
                vm.loadCustomTimer(profileId)?.let { (t, cfg) ->
                    savedName = t.name
                    profileNameInput = t.name
                    mode = t.timerType
                    loadedConfig = cfg
                    if (cfg.workSeconds > 0) {
                        // The dial now reads hours : minutes (regular clock face).
                        focusHours = (cfg.workSeconds / 3600).coerceIn(0, 24)
                        focusMinutes = ((cfg.workSeconds % 3600) / 60).coerceIn(0, 59)
                    }
                    if (cfg.restSeconds > 0) {
                                            breakMinutes = (cfg.restSeconds / 60).coerceIn(0, 60)
                                            breakSeconds = cfg.restSeconds % 60
                                        }
                                        // The detox link lives on the profile, so reopening the screen
                                                            // shows the same choice. A never-saved profile starts unlinked.
                                                            detoxEnabled = cfg.detoxEnabled
                                                            detoxProfileId = cfg.detoxProfileId
                                                        }
                                                    } else {
                loadedConfig = TimerConfig(workSeconds = settings.focusDurationSeconds,
                    restSeconds = settings.shortBreakSeconds, rounds = 1)
                focusHours = (settings.focusDurationSeconds / 3600).coerceIn(0, 24)
                focusMinutes = ((settings.focusDurationSeconds % 3600) / 60).coerceIn(0, 59)
                breakMinutes = (settings.shortBreakSeconds / 60).coerceIn(0, 60)
                breakSeconds = settings.shortBreakSeconds % 60
            }
        }
        PomodoroActivitiesDialog(showActivitiesDialog, { showActivitiesDialog = false }, profileActivities)

        // Default the floating button to sit near the bottom center of the screen
        // (below the elapsed row) instead of the top-left corner, so it is not
        // stranded up top when the profile is first opened. Computed once both the
        // screen size and the button's own size are known.
        LaunchedEffect(profileBoxSize, fabSize) {
            if (profileBoxSize.width > 0 && fabSize.width > 0) {
                // Default the floating button to sit at the bottom-right corner
                // (just below the Save button in the elapsed row) instead of the
                // top-left corner. 16px margin from right and bottom edges.
                fabTargetX = (profileBoxSize.width - fabSize.width - 16f).toFloat()
                                fabTargetY = (profileBoxSize.height - fabSize.height - 64f).toFloat()
                            }
                        }

                        // Name of the detox profile actually guarding the RUNNING session —
                        // authoritative over the saved preference, which a resolution the
                        // domain layer made can outdate. Outside the load effect because it
                        // must re-read whenever the session or the profile list changes.
                        LaunchedEffect(linked?.id, detoxProfiles.size) {
                                                    val sid = linked?.id
                                                    if (sid == null) { liveDetoxName = null; return@LaunchedEffect }
                                                    val pid = vm.liveDetoxProfileId(sid)
                                                    liveDetoxName = pid?.let { id -> detoxProfiles.firstOrNull { it.id == id }?.name }
                                                    // The toggle must reflect the RUNNING session, not the saved
                                                    // template config: re-entering this screen after enabling
                                                    // detox mid-run used to show OFF (template still off) while
                                                    // the block was live, and flipping it back on passed a null
                                                    // profile that re-resolved to a different profile and
                                                    // silently unblocked the originally chosen apps.
                                                    if (pid != null) {
                                                        detoxEnabled = true
                                                        detoxProfileId = pid
                                                    } else {
                                                        val scfg = runCatching {
                                                            gson.fromJson(linked!!.configJson, TimerConfig::class.java)
                                                        }.getOrNull()
                                                        if (scfg != null) {
                                                            detoxEnabled = scfg.detoxEnabled
                                                            if ((scfg.detoxProfileId ?: 0L) != 0L) detoxProfileId = scfg.detoxProfileId
                                                        }
                                                    }
                                                }

    // The profile name IS the linked node's title — there is no name field.
    // A freshly picked node renames the profile; otherwise the saved name stays.
    // The node is resolved through this profile's own latest session so editing
    // a profile never silently acts on some unrelated recently-used node.
    // A picked node wins; otherwise the node pinned on this profile (from its
    // latest session or the nodeId stored in its config). Never fall back to the
    // global suggestion — that showed another profile's node (Branch 3) here.
    val node = pickedNode
            ?: profileEntries.firstOrNull { it.timer.id == profileId }?.node
    var cfgPriority by remember { mutableIntStateOf(0) }
    LaunchedEffect(loadedConfig) { cfgPriority = loadedConfig?.priority ?: 0 }
    val savedPlannerName = loadedConfig?.plannerProjectName.orEmpty()
    val savedPlannerId = loadedConfig?.plannerProjectId ?: 0L
    val projectName = pickedProject?.title?.takeIf { it.isNotBlank() } ?: savedPlannerName
    val name = when (selectionMode) {
        FocusSelectionMode.PROJECT ->
            pickedProject?.title?.trim()?.ifBlank { null }
                ?: savedPlannerName.ifBlank { null }
                ?: savedName
        FocusSelectionMode.NONE ->
            profileNameInput?.trim()?.ifBlank { null } ?: savedName
        else -> node?.title?.trim().orEmpty().ifBlank { savedName }
    }
    val priority = if (selectionMode == FocusSelectionMode.NODE)
        NodePriority.from(node?.priority ?: 0)
    else NodePriority.from(cfgPriority)
    val effProjectId = pickedProject?.id?.takeIf { it != 0L } ?: savedPlannerId
        val effProjectName = pickedProject?.title?.takeIf { it.isNotBlank() } ?: savedPlannerName
        // Auto-save: the Save button is gone, so every dial / toggle edit
        // persists itself. Skipped until the row exists (a brand-new profile
        // is created on its first Start, which stamps the id).
        LaunchedEffect(profileId, mode, focusHours, focusMinutes,
                       breakMinutes, breakSeconds, detoxEnabled, detoxProfileId) {
            if (profileId == 0L) return@LaunchedEffect
            val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                .copy(workSeconds = focusHours * 3600 + focusMinutes,
                      restSeconds = breakMinutes * 60 + breakSeconds,
                      label = name,
                      profileId = profileId,
                      nodeId = node?.id,
                      detoxEnabled = detoxEnabled,
                      detoxProfileId = detoxProfileId,
                      plannerProjectId = effProjectId,
                      plannerProjectName = effProjectName)
            vm.saveProfile(name.ifBlank { "Focus ${settings.focusDurationSeconds / 60}m" },
                mode, cfg, id = profileId)
        }
        // A task returned from the Planner picker links to this profile.
        LaunchedEffect(taskPicked?.id) {
            taskPicked?.let { vm.linkPlannerTask(it.id) }
        }
    val effNodeId = node?.id ?: 0L

    // Back to the original top-to-bottom order the profile screen always had: the
        // profile title, then Priority, then Timer mode, then the dial — one centred
        // column. Nothing is moved to the left or right rail any more.
        // The drag surface must live on THIS Box, not on a sibling overlay: the
        // floating button is a child drawn above any sibling, so a sibling's
        // pointerInput is occluded at the button's own point and never sees the
        // touch. A parent's pointerInput is in the hit path of every child, so it
        // gets the down wherever it lands, and a parent that does not consume
        // leaves the dial, the buttons and the scroll untouched. The drag math is
        // plain subtraction because this Box never moves — dragging via the button
        // itself cannot work, since whatever moves it (Modifier.offset or
        // graphicsLayer) also shifts the button's own coordinate mapping, the
        // finger's reported position walks the opposite way each frame, the delta
        // flips sign, and the button shakes.
        Box(Modifier.fillMaxSize().onSizeChanged { profileBoxSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Only grab the gesture when the finger lands on the button.
                    val hitFab = down.position.x >= fabX &&
                            down.position.x <= fabX + fabSize.width &&
                            down.position.y >= fabY &&
                            down.position.y <= fabY + fabSize.height
                    if (!hitFab) return@awaitEachGesture
                    down.consume()
                    var lastX = down.position.x
                    var lastY = down.position.y
                    var moved = 0f
                    val maxX = (profileBoxSize.width - fabSize.width)
                        .coerceAtLeast(0).toFloat()
                    val maxY = (profileBoxSize.height - fabSize.height)
                        .coerceAtLeast(0).toFloat()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        // Finger lift, checked via !pressed rather than
                        // changedToUpIgnoreConsumed(): the button's own clickable
                        // may already have consumed the up, and a consumed up must
                        // still count as a lift so a tap is recognised.
                        if (!change.pressed) {
                            // A press that never travelled is a tap, not a drag.
                            if (moved < 12f) showActivitiesDialog = true
                            break
                        }
                        val dx = change.position.x - lastX
                        val dy = change.position.y - lastY
                        lastX = change.position.x
                        lastY = change.position.y
                        moved += abs(dx) + abs(dy)
                        fabTargetX = (fabTargetX + dx).coerceIn(0f, maxX)
                        fabTargetY = (fabTargetY + dy).coerceIn(0f, maxY)
                        change.consume()
                    }
                }
            }) {
            // Vanishing confirmation: the tapped control's word, centred near
            // the top of the screen for about a second, then gone.
            AnimatedVisibility(
                visible = flashLabel != null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(280)),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp)
            ) {
                Text(flashLabel.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface.copy(alpha = 0.9f))
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onBack, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back",
                                            modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                // Selection row: node picker (NODE), planner project picker (PROJECT),
                // typed profile name (NONE — self-contained Intra Focus).
                if (selectionMode != FocusSelectionMode.NONE) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (selectionMode == FocusSelectionMode.NODE) {
                        IconButton(onClick = onChooseNode, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Hub, contentDescription = "Choose a node",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(node?.title?.takeIf { it.isNotBlank() } ?: "No node selected",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    } else {
                                            // The Planner journey already picked the project and the task;
                                                                                        // show both here instead of sending the user back to a picker.
                                                                                        // Resolve through the profile's own attached task, so the
                                                                                        // row shows exactly what Clear will drop.
                                                                                        val journey = plannerFocusTasks.firstOrNull { it.id == loadedConfig?.plannerTaskId }
                                                                                        val journeyProject = journey?.projectId?.let { plannerProjectNames[it] }
                                            if (journey != null && !journeyProject.isNullOrBlank() && projectName.isBlank()) {
                                                Icon(Icons.Outlined.ListAlt, contentDescription = "Planner project",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("$journeyProject · ${journey.title}",
                                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary, maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis)
                                            } else {
                                            // No journey yet: the row is a Select Task affordance that walks
                                            // Planner's To-do -> project -> any task.
                                            Row(Modifier.fillMaxWidth().clickable(onClick = onChooseTask),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = onChooseTask, modifier = Modifier.size(28.dp)) {
                                                    Icon(Icons.Outlined.ListAlt, contentDescription = "Select Task",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp))
                                                }
                                                Spacer(Modifier.width(4.dp))
                                                Text(projectName.ifBlank { "Select Task" },
                                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary, maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis)
                                            }
                                            }
                                        }
                    if (priority != NodePriority.NONE) {
                        Spacer(Modifier.width(4.dp))
                        PriorityPill(priority)
                    }
                }
                }
                if (selectionMode == FocusSelectionMode.NONE) {
                    OutlinedTextField(
                        value = profileNameInput.orEmpty(),
                        onValueChange = { profileNameInput = it },
                        placeholder = { Text("Profile name") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                }
                // Priority (left) and Timer mode (right) share one top line,
                // mirrored across the screen width.
                val shape = RoundedCornerShape(8.dp)
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top) {
                    // LEFT — Priority drop-down
                    Column {
                        Text("Priority", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        var priorityOpen by remember { mutableStateOf(false) }
                        Box(Modifier.wrapContentWidth()) {
                            Row(Modifier.wrapContentWidth().clip(shape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                                    .clickable { priorityOpen = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(priority.label, style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = priorityOpen,
                                onDismissRequest = { priorityOpen = false }) {
                                NodePriority.entries.forEach { p ->
                                    DropdownMenuItem(text = { Text(p.label) },
                                        onClick = {
                                            priorityOpen = false
                                            if (selectionMode == FocusSelectionMode.NODE && node != null) {
                                                vm.setNodePriority(node, p)
                                            } else {
                                                cfgPriority = p.value
                                                if (profileId != 0L) {
                                                    val cfg = (loadedConfig ?: TimerConfig(rounds = 1)).copy(
                                                        workSeconds = focusHours * 3600 + focusMinutes,
                                                        restSeconds = breakMinutes * 60 + breakSeconds,
                                                        label = name, priority = p.value,
                                                        detoxEnabled = detoxEnabled,
                                                        detoxProfileId = detoxProfileId,
                                                        plannerProjectId = pickedProject?.id ?: savedPlannerId,
                                                        plannerProjectName = pickedProject?.title ?: savedPlannerName)
                                                    vm.saveProfile(
                                                        name.ifBlank { "Focus ${settings.focusDurationSeconds / 60}m" },
                                                        mode, cfg, id = profileId)
                                                }
                                            }
                                        })
                                }
                            }
                        }
                    }
                    // RIGHT — Timer mode drop-down
                    Column {
                        Text("Timer mode", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        var timerModeOpen by remember { mutableStateOf(false) }
                        Box(Modifier.wrapContentWidth()) {
                            Row(Modifier.wrapContentWidth().clip(shape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                                    .clickable { timerModeOpen = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(modeLabel(mode), style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.width(3.dp))
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp))
                            }
                            DropdownMenu(expanded = timerModeOpen,
                                onDismissRequest = { timerModeOpen = false }) {
                                TIMER_MODES.forEach { (label, t) ->
                                    DropdownMenuItem(text = { Text(label) },
                                        onClick = {
                                            timerModeOpen = false
                                            mode = t
                                        })
                                }
                            }
                        }
                    }
                }
        val activeBg = MaterialTheme.colorScheme.primaryContainer
        val idleBg = MaterialTheme.colorScheme.surfaceVariant
        val activeFg = MaterialTheme.colorScheme.onPrimaryContainer
        val idleFg = MaterialTheme.colorScheme.onSurfaceVariant

        // Gap between the Priority / Timer mode dropdowns row and the Focus /
        // Short break tabs row so they don't touch each other.
        Spacer(Modifier.height(8.dp))

        // Which duration the single dial is driving.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(
            6.dp, Alignment.CenterHorizontally)) {
            listOf("Focus", "Short break").forEach { target ->
                val active = target == dialTarget
                Box(Modifier.clip(shape)
                    .background(if (active) activeBg else idleBg)
                    .border(1.dp, if (active) MaterialTheme.colorScheme.primary
                                  else MaterialTheme.colorScheme.outline, shape)
                    .clickable { dialTarget = target }
                    .padding(horizontal = 6.dp, vertical = 3.dp)) {
                Text(target, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    color = if (active) activeFg else idleFg)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
                // The dial comes last, centred below the two mode blocks, exactly where
                        // the ring always sat on this screen.
                        val isBreak = linked?.type == SessionType.SHORT_BREAK || linked?.type == SessionType.LONG_BREAK
                        // A count-up face has no setpoint to show: the Ascent Focus tab starts
                        // from 00:00 and counts upward (planned = 0), so the saved setpoint is
                        // irrelevant there and displaying it implies a countdown that never
                        // happens. The Short break tab is a countdown like Descent: it rests
                        // at its own setpoint (5:00 by default), the user rotates the hands
                        // to change it, and the hands sweep down to 00 while it runs.
                        val restAtZero = dialTarget == "Focus" && mode == TimerType.STOPWATCH
        // Focus tab drives hours : minutes; the Short break tab stays minutes : seconds.
        val dialMinutes = when {
            restAtZero -> 0
            dialTarget == "Focus" -> focusHours
            else -> breakMinutes
        }
        val dialSeconds = when {
            restAtZero -> 0
            dialTarget == "Focus" -> focusMinutes
            else -> breakSeconds
        }
        RotaryDurationDial(
            minutes = dialMinutes,
            seconds = dialSeconds,
            interactive = !restAtZero,
            onMinutes = { value ->
                if (dialTarget == "Focus") focusHours = value else breakMinutes = value
            },
            onSeconds = { value ->
                if (dialTarget == "Focus") focusMinutes = value else breakSeconds = value
            },
            clock = vm.timer,
                        live = linked != null,
                        // Only the Ascent Focus tab drags clockwise (values rise 0→60).
                        // Descent Focus and the Short break tab both drag anti-clockwise,
                        // values falling toward 00, matching their countdown direction.
                        ascent = dialTarget == "Focus" && mode == TimerType.STOPWATCH,
                        // Both the Focus tab in Descent mode and the Short break tab are
                        // true countdown dials: hands start at the setpoint and sweep down
                        // to 00. Ascent keeps the count-up face.
                        countdown = dialTarget == "Short break" ||
                            (dialTarget == "Focus" && mode == TimerType.COUNTDOWN),
                        // Focus tab = hours:minutes clock face; break tab = minutes:seconds.
                        secondsMode = dialTarget == "Focus",
                        dialSize = 280.dp)
        Spacer(Modifier.height(2.dp))
        Text("Save keeps these numbers on this profile.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (livePomodoros > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(if (livePomodoros == 1) "1 Pomodoro finished" else "$livePomodoros Pomodoros finished",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
        Spacer(Modifier.height(6.dp))
                // Ascent has no setpoint of its own — the dial rests at 00:00 and counts
                // up. When a detox profile is linked, ITS duration becomes the focus
                // session's planned length, so the session ends when the detox ends and
                // the countdown the user sees on the detox screen is the same clock.
                // Only Ascent is written this way: the Short break tab's planned length
                // stays whatever its own dial holds.
                val detoxMinutes = if (dialTarget == "Focus" && detoxEnabled)
                    vm.detoxProfile(detoxProfileId)?.durationMinutes else null
                val planned = when {
                    dialTarget == "Focus" && mode == TimerType.STOPWATCH ->
                        (detoxMinutes ?: 0) * 60
                    else -> focusHours * 3600 + focusMinutes
                }
                // Focus <-> Detox link. Between the dial and the timer actions, so the
                // user toggles Detox on and picks a profile BEFORE starting the clock.
                // The Focus tab owns the link; the Short break tab has nothing to link.
                if (dialTarget == "Focus" && focusInter) {
                    TimerDetoxLink(
                                            enabled = detoxEnabled,
                                            profiles = detoxProfiles,
                                            selectedId = detoxProfileId,
                                            liveProfileName = liveDetoxName,
                                            // The detox link is live: toggling or re-picking while the
                                            // timer runs applies immediately, independent of
                                            // Start/Restart/Pause/Resume.
                                            onEnabledChange = { v ->
                                                detoxEnabled = v
                                                linked?.let { vm.setSessionDetox(it.id, v, detoxProfileId) }
                                            },
                                            onSelectProfile = { id ->
                                                detoxProfileId = id
                                                linked?.let { vm.setSessionDetox(it.id, detoxEnabled, id) }
                                            },
                                        )
                }
                // One row of superimposed action pairs. Start/Restart/Skip share a slot (Start
        // while idle, Restart on a running focus timer, Skip to leave a break and
        // resume focus) and Pause/Resume share a slot (Pause while running,
        // Resume while paused). There is no Stop button. A short-break button
        // sits beside them and a small Save sits below.
        // The Short break tab has its own action set: Break, Stop, Reset.
                // The Focus tab row below is untouched — Start/Skip/Restart,
                // Pause/Resume and Save all still share one line.
                if (dialTarget == "Short break") {
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) {
                        val pad = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                                // Start this profile's own break: it counts DOWN from the
                                                // length set on the dial (5:00 by default) to 00. Stop ends
                                                // it early and records however long the user stayed; Reset
                                                // sends it back to the top of the setpoint.
                                                                        OutlinedButton(
                                                                            onClick = {
                                                                                if (node != null || selectionMode != FocusSelectionMode.NODE) {
                                                                                    // The dial's break length is the planned duration,
                                                                                    // so the hands sweep exactly from the setpoint
                                                                                    // the user sees.
                                                                                    val plannedBreak = breakMinutes * 60 + breakSeconds
                                                                                    if (profileId == 0L) {
                                                                                        // Same as Start: a brand-new profile must
                                                                                        // exist before a break can attach to it.
                                                                                        val saveName = name.ifBlank { "Focus ${settings.focusDurationSeconds / 60}m" }
                                                                                        val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                                                                                            .copy(workSeconds = focusHours * 3600 + focusMinutes,
                                                                                                  restSeconds = plannedBreak,
                                                                                                  label = name, nodeId = node?.id,
                                                                                                  plannerProjectId = effProjectId,
                                                                                                  plannerProjectName = effProjectName)
                                                                                        vm.saveProfile(saveName, mode, cfg, 0L) { newId ->
                                                                                            profileId = newId
                                                                                            vm.startBreak(node?.projectId ?: effProjectId, node?.id ?: 0L, newId,
                                                                                                overrideSeconds = plannedBreak)
                                                                                        }
                                                                                    } else {
                                                                                        vm.startBreak(node?.projectId ?: effProjectId, node?.id ?: 0L, profileId,
                                                                                            overrideSeconds = plannedBreak)
                                                                                    }
                                                                                }
                                                                            },
                                                                            contentPadding = pad
                                                                        ) { Text("Take a break", maxLines = 1) }
                        // Stop ends the running session outright.
                        OutlinedButton(onClick = { vm.stop() }, contentPadding = pad) {
                            Text("Stop", maxLines = 1)
                        }
                        // Reset restarts the current session from the top.
                        OutlinedButton(onClick = { vm.restart() }, contentPadding = pad) {
                            Text("Reset", maxLines = 1)
                        }
                    }
                } else {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    val pad = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            if (linked == null) {
            val startCtx = LocalContext.current
            Button(onClick = {
                // A session used to require a real node. In PROJECT/NONE mode
                // the profile runs without one, so the node is only mandatory
                // in NODE (Intra) mode.
                if (selectionMode == FocusSelectionMode.NODE && node == null) {
                    Toast.makeText(startCtx, "Pick a node first", Toast.LENGTH_SHORT).show()
                } else {
                val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                    .copy(workSeconds = focusHours * 3600 + focusMinutes,
                          restSeconds = breakMinutes * 60 + breakSeconds,
                          label = name,
                          nodeId = node?.id,
                          // The detox link must ride along into the session,
                          // or FocusSessionManager has nothing to activate.
                          detoxEnabled = detoxEnabled,
                          detoxProfileId = detoxProfileId,
                          plannerProjectId = effProjectId,
                          plannerProjectName = effProjectName)
                if (profileId == 0L) {
                    // A brand-new profile has no row yet, so a session cannot
                    // attach to it — and this screen would never show it as
                    // running. Save the profile first, then adopt the real id
                    // in place: the dial goes live here, the user stays put,
                    // and the profile card appears on the dashboard.
                    val saveName = name.ifBlank { "Focus ${settings.focusDurationSeconds / 60}m" }
                    vm.saveProfile(saveName, mode, cfg, 0L) { newId ->
                        profileId = newId
                        vm.startTimer(mode, node?.projectId ?: effProjectId, node?.id ?: 0L, planned,
                            cfg.copy(profileId = newId), sessionName = saveName,
                            profileId = newId)
                    }
                    Toast.makeText(startCtx, "Saved \"$saveName\" — timer started", Toast.LENGTH_SHORT).show()
                } else {
                vm.startTimer(mode, node?.projectId ?: effProjectId, node?.id ?: 0L, planned, cfg,
                    sessionName = name.ifBlank { mode.name }, profileId = profileId)
                // Stay on this screen: the very same slot must now render as
                // Restart so the user sees the button flip in place.
                }
                }
                flashLabel = "Start"
            }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Start",
                    modifier = Modifier.size(22.dp))
            }
                        } else if (isBreak) {
                // During a break this slot must let the user get back to work, not
                // restart the rest: Skip ends the break and immediately resumes
                // the profile's own focus timer on the same node.
                OutlinedButton(onClick = {
                    val cfg = (loadedConfig ?: TimerConfig(rounds = 1))
                        .copy(workSeconds = focusHours * 3600 + focusMinutes,
                              restSeconds = breakMinutes * 60 + breakSeconds,
                              label = name,
                              detoxEnabled = detoxEnabled,
                              detoxProfileId = detoxProfileId)
                    vm.skipBreakAndResume(node?.projectId ?: effProjectId, node?.id ?: 0L, profileId,
                        resumeType = mode, plannedSeconds = planned, config = cfg,
                        sessionName = name)
                }, contentPadding = pad) { Text("Skip", maxLines = 1) }
            } else {
                Button(onClick = { flashLabel = "Restart"; vm.restart() },
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Replay, contentDescription = "Restart",
                        modifier = Modifier.size(20.dp))
                }
            }
            if (linked != null) {
                if (linked.status == SessionStatus.RUNNING) {
                    Button(onClick = { flashLabel = "Pause"; vm.pause() },
                        contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Pause",
                            modifier = Modifier.size(20.dp))
                    }
                } else {
                    Button(onClick = { flashLabel = "Resume"; vm.resume() },
                        contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume",
                            modifier = Modifier.size(20.dp))
                    }
                }
            }
            // A quick minutes entry where Clear used to sit: a small boxed numeric
            // field (1-2 digits, up to 60) writing the same value as the dial's
            // minute hand, so the field and the hand stay in sync.
            Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            var minText by remember(profileId) {
                mutableStateOf("%02d".format(focusMinutes.coerceIn(0, 60)))
            }
            var minFocused by remember { mutableStateOf(false) }
            // Dial edits flow back in unless the user is typing right now.
            LaunchedEffect(focusMinutes, minFocused) {
                if (!minFocused) minText = "%02d".format(focusMinutes.coerceIn(0, 60))
            }
            val minValid = minText.toIntOrNull()?.let { it in 0..60 } ?: false
            Box(Modifier.width(52.dp).height(32.dp)
                .border(1.dp, if (minValid) cs.primary else cs.error,
                    RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center) {
                BasicTextField(
                    value = minText,
                    onValueChange = { raw ->
                        // Digits only, at most two. A valid number (00-60) writes
                        // straight through to the dial's minute hand.
                        val digits = raw.filter { it.isDigit() }.take(2)
                        minText = digits
                        digits.toIntOrNull()?.let { v ->
                            if (v in 0..60) focusMinutes = v
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelLarge.copy(
                        textAlign = TextAlign.Center,
                        color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            minFocused = it.isFocused
                            // Leaving with an unusable entry snaps back to the
                            // value the dial actually holds.
                            if (!it.isFocused && minValid.not()) {
                                minText = "%02d".format(focusMinutes.coerceIn(0, 60))
                            }
                        })
            }
            Text("MIN", style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant, maxLines = 1)
            }
            // Pomodoro counter: one pomodoro per the minutes typed in the field —
            // 15 typed means a pomodoro every 15 minutes (1 at 15, 2 at 30,
            // 3 at 45); 5 typed means one every 5 minutes. Shown as the
            // tomato symbol plus its number (no wording), always on screen
            // and starting at zero so the user watches it climb.
            val pomoIntervalMinutes = focusMinutes.coerceIn(1, 60)
            val pomoCount = (((timer?.elapsedSeconds ?: 0L) / 60L) /
                pomoIntervalMinutes.toLong()).toInt()
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("\uD83C\uDF45", style = MaterialTheme.typography.labelLarge,
                    maxLines = 1)
                Text("$pomoCount", style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1)
            }
                                                 }
                }
                        Spacer(Modifier.height(8.dp))
        // Elapsed row — sits inside the scrollable flow, right after the action
                // buttons, so it lands midway between the action row and the bottom of
                // the screen (not pinned flush at the bottom). It renders either for a
                // paused focus session (Focus tab) or a stopped break (Short break tab).
        // Two elapsed-row sources, one identical visual row: a paused focus
                // session on the Focus tab, and — on the Short break tab — a break the
                // user has stopped, shown where they stopped it so it can be named and
                // saved. When neither applies the row renders nothing.
                val focusRowSeconds = if (dialTarget == "Focus" && linked?.status == SessionStatus.PAUSED)
                    timer?.elapsedSeconds else null
                val breakRowSeconds = if (dialTarget == "Short break" && linked == null) stoppedBreakSeconds else null
                if (focusRowSeconds != null || breakRowSeconds != null) {
                    val ctx = LocalContext.current
                    // A row fed by a stopped break saves as a break snapshot; one fed
                    // by a paused focus session saves as a focus snapshot.
                    val isBreakSave = focusRowSeconds == null
                    val elapsed = focusRowSeconds ?: breakRowSeconds ?: 0L
                    val mins = elapsed / 60
                    val secs = elapsed % 60
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                // Name field first, then the elapsed number. The field leads
                // because it is the thing the user acts on; the clock is read.
                // A placeholder (not a floating label, which makes the box tall)
                // and a narrow fixed width keep it aligned with the buttons.
                OutlinedTextField(
                    value = elapsedName,
                    onValueChange = { elapsedName = it },
                    placeholder = { Text("Name", maxLines = 1,
                        style = MaterialTheme.typography.labelMedium) },
                    textStyle = MaterialTheme.typography.labelMedium,
                    singleLine = true,
                    // Pill-shaped name field: fully rounded capsule corners instead
                    // of chamfered corners. Wider than before so it sits flush
                    // with the elapsed number beside it. Height is left to
                    // Compose's natural text-field sizing so the text renders.
                    shape = RoundedCornerShape(percent = 50),
                    modifier = Modifier.width(140.dp)
                )
                // Small gap between the pill field and the elapsed number so the
                // two are not cramped against each other.
                Spacer(Modifier.width(8.dp))
                // Elapsed time, from 00:00 up to where the user hit Pause.
                Text(String.format("%02d:%02d", mins, secs),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                // Symbolic pomodoro marker — not text.
                Text("🍅",
                    style = MaterialTheme.typography.titleMedium)
                // Save on the same line as everything else.
                Button(onClick = {
                                    val savedLabel = elapsedName.ifBlank {
                                        // A stopped break reads "Break", a paused focus reads "Paused".
                                        (if (isBreakSave) "Break " else "Paused ") + String.format("%02d:%02d", mins, secs)
                                    }
                                    val cfg = TimerConfig(
                                                            // The elapsed time the user actually ran — for a focus
                                                            // row from Start to Pause, for a break row from Take a
                                                            // break to Stop — not the rotary dial setting.
                                                            workSeconds = (mins * 60 + secs).toInt(),
                                                            restSeconds = breakMinutes * 60 + breakSeconds,
                                                            rounds = 1,
                                                            label = savedLabel,
                                                            profileId = profileId,
                                                            // A record, not a profile: it belongs to this profile's
                                                            // Saved Pomodoro Activities dialog, never the dashboard.
                                                            elapsedRecord = true,
                                                            // Which tab saved it, so each tab's dialog lists only
                                                            // its own kind.
                                                            shortBreak = isBreakSave,
                                                        )
                    vm.saveCustomTimer(savedLabel, mode, cfg)
                    Toast.makeText(ctx, "Saved \"$savedLabel\"", Toast.LENGTH_SHORT).show()
                    elapsedName = ""
                }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) {
                    Text("Save", maxLines = 1)
                }
            }
        }
        }
        FloatingActionButton(
            onClick = { },
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(fabX.roundToInt(), fabY.roundToInt()) }
                .onSizeChanged { fabSize = it },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(imageVector = Icons.Rounded.Add, contentDescription = "Add Pomodoro activity")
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
                                                                      // Live session seconds behind the card dial, or null
                                                                      // when this profile has no session to read.
                                                                      val dialElapsed: Long? = null,
                                                                      val dialAscent: Boolean = true,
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
                                                            // A live session draws the same two-hand dial the
                                                            // profile screen shows, right on the card; with no
                                                            // session the plain mode icon stays.
                                                            if (e.dialElapsed != null) {
                                                                val dialMins = ((e.dialElapsed / 60L) % 60L).toInt()
                                                                val dialSecs = (e.dialElapsed % 60L).toInt()
                                                                RotaryDurationDial(
                                                                    minutes = dialMins,
                                                                    seconds = dialSecs,
                                                                    onMinutes = {},
                                                                    onSeconds = {},
                                                                    ascent = e.dialAscent,
                                                                    dialSize = 64.dp)
                                                                Spacer(Modifier.width(8.dp))
                                                            } else {
                                                            Icon(e.icon, contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(20.dp))
                                                            Spacer(Modifier.width(8.dp))
                                                            }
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

/** Screen angle (degrees, 0 = right, positive = clockwise) of a touch point. */
private fun angleDegrees(offset: Offset, size: IntSize): Float {
    val dx = offset.x - size.width / 2f
    val dy = offset.y - size.height / 2f
    if (dx == 0f && dy == 0f) return 0f
    return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
}

/** One tick per unit: a full turn sweeps 60 of them. */
private const val DEG_PER_UNIT = 6f

/**
 * Nested rotary timer dial with two independent hands.
 *
 * Outer ring drives MINUTES (0..60), inner ring drives SECONDS (0..60). Each
 * hand is a separate arrow with its own drag zone, so you can grab either one
 * and turn it. The dial that runs the session turns its hands like a real
 * clock: the seconds arrow sweeps every second, the minutes arrow steps every
 * minute.
 *
 * Direction is tied to the profile's timer mode:
 *  - Ascent (STOPWATCH): only clockwise is accepted, values rise 0 -> 60.
 *  - Descent (COUNTDOWN): only anti-clockwise is accepted, values fall 60 -> 0.
 *
 * There is deliberately no numeric read-out in the middle: the two arrows on
 * their own rings are the whole display.
 *
 * Set [interactive] to false to render a fixed, non-draggable face (used when a
 * count-up dial rests at 00:00 and there is no setpoint to adjust).
 */
@Composable
fun RotaryDurationDial(
    minutes: Int, seconds: Int,
    onMinutes: (Int) -> Unit, onSeconds: (Int) -> Unit,
    modifier: Modifier = Modifier, dialSize: Dp = 240.dp,
    // Live session overlay: when supplied the hands run off the session clock
    // instead of the settable values, and dragging still edits the setpoint.
    clock: StateFlow<FocusViewModel.TimerUiState>? = null,
    live: Boolean = false,
    ascent: Boolean = true,
    interactive: Boolean = true,
    // Descent (countdown) timers sweep the hands from the setpoint down to 00,
    // not from 00 upward: the live display is driven by remaining seconds.
    countdown: Boolean = false,
    // The Focus tab now reads hours:minutes on a regular clock face; the
    // Short break tab keeps minutes:seconds (outer = minutes 0..60).
    secondsMode: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    // Only this composable subscribes to the ticker, same as the ring it replaced.
    val timer by clock?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf<FocusViewModel.TimerUiState?>(null) }
    // While live, the seconds arrow sweeps continuously and the minute
    // arrow advances one unit per minute, exactly like a real clock.
    val liveRemaining = timer?.takeIf { live }?.remainingSeconds
    // Live seconds drive BOTH arrows: seconds arrow sweeps every second of the
    // one-minute lap, minute arrow steps once a minute. In count-down mode the
    // same two arrows are driven by the REMAINING time, so the hands sweep from
    // the setpoint (e.g. 25:00) down to 00:00 exactly as the countdown runs.
    val liveElapsed = if (countdown && liveRemaining != null) liveRemaining
        else timer?.takeIf { live }?.elapsedSeconds
    // Reused across frames: numerals sit inside the tick ring, so they are drawn
    // with a framework Paint rather than a composable per tick.
    val numeralPaint = remember { Paint() }
    // Tick sound: a short pip every second while the timer is live.
    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
    DisposableEffect(toneGenerator) {
        onDispose { toneGenerator.release() }
    }
    LaunchedEffect(live) {
        if (!live) return@LaunchedEffect
        clock?.collect { state ->
            if (state != null) {
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_PIP, 80)
            }
        }
    }
    // Gesture-owned copies: the pointer lambda must not depend on recomposing
    // parameters, otherwise every emitted value would restart the detector.
    val dialMinutes = remember { mutableIntStateOf(minutes.coerceIn(0, 60)) }
    val dialSeconds = remember { mutableIntStateOf(seconds.coerceIn(0, 59)) }
    // True when the outer hand is the hours hand on a 12-face (Focus tab);
    // the Short break tab keeps minute units on the outer hand (0..60).
    val hoursFace = secondsMode
    // Seconds of one full sweep are used to drive the live arrows.
    // Seconds position on the 60-unit lap (0..59 with a fractional part), so the
    // seconds arrow sweeps smoothly instead of ticking.
    val liveSecondsNow = if (liveElapsed != null) (liveElapsed % 60L).toFloat() else 0f
    // Minutes position on its own 60-unit lap. Real clocks glide the minute hand
    // through the whole minute — 60 seconds carry it 6 degrees — so it keeps its
    // fractional seconds rather than stepping once per minute.
    val liveMinutesNow = if (liveElapsed != null) ((liveElapsed % 3600L).toFloat() / 60f) else 0f
    LaunchedEffect(minutes) {
        val m = minutes.coerceIn(0, 60)
        if (m != dialMinutes.intValue) dialMinutes.intValue = m
    }
    LaunchedEffect(seconds) {
        val s = seconds.coerceIn(0, 59)
        if (s != dialSeconds.intValue) dialSeconds.intValue = s
    }

    Box(modifier.size(dialSize).pointerInput(interactive) {
        // A fixed, non-draggable face (Ascent / break count-up at 00:00).
        if (!interactive) return@pointerInput
        // Manual gesture loop instead of detectDragGestures, for two reasons:
        // 1. the down is consumed up front so the surrounding verticalScroll
        //    cannot steal the finger mid-turn and drop the dial;
        // 2. every drag is applied one tick at a time, so a fast sweep can never
        //    jump several units in a single event.
        var lastAngle = -1f
        var editingMinutes = false
        // Fractional ticks carried between events. A normal drag arrives as many
        // small MOVE events (each a few degrees), so per-event rounding would drop
        // nearly all of the movement and the arrow would barely inch along. The
        // carry accumulates those fractions and only emits whole ticks.
        var carry = 0f
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            lastAngle = angleDegrees(down.position, size)
            val half = minOf(size.width, size.height) / 2f
            val rad = down.position.x - size.width / 2f
            val radY = down.position.y - size.height / 2f
            // Anywhere past the seconds ring belongs to the minutes arrow.
            editingMinutes = sqrt(rad * rad + radY * radY) > half * 0.60f
            carry = 0f
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.changedToUpIgnoreConsumed()) { lastAngle = -1f; break }
                val angle = angleDegrees(change.position, size)
                if (lastAngle >= 0f) {
                    var delta = angle - lastAngle
                    // Shortest signed arc, so a wrap past 0/360 never jumps wildly.
                    while (delta > 180f) delta -= 360f
                    while (delta < -180f) delta += 360f
                    // HARD direction gate: only the arc that matches this profile's
                    // mode is honoured. Ascent counts clockwise turns (value rises
                    // 0→60); Descent counts anti-clockwise turns (value falls 60→0).
                    val turned = delta * if (ascent) 1f else -1f
                    if (turned > 0f) {
                        carry += turned / DEG_PER_UNIT
                        val unit = if (ascent) 1 else -1
                        while (carry >= 1f) {
                            val next = if (editingMinutes) dialMinutes.intValue + unit
                            else dialSeconds.intValue + unit
                            // Range walls: stop and drop the carry so it never
                            // stacks up and fires a jump once the hand is freed.
                            // Hours cap at 12 (a regular clock face); break minutes
                            // still reach 60.
                            val maxOuter = if (hoursFace) 12 else 60
                            if (next < 0 || next > if (editingMinutes) maxOuter else 59) {
                                carry = 0f
                                break
                            }
                            if (editingMinutes) {
                                dialMinutes.intValue = next
                                onMinutes(next)
                            } else {
                                dialSeconds.intValue = next
                                onSeconds(next)
                            }
                            carry -= 1f
                        }
                    }
                }
                lastAngle = angle
                change.consume()
            }
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = minOf(this.size.width, this.size.height) * 0.46f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val degree = (Math.PI / 180.0).toFloat()
            // --- outer minutes ring: 60 ticks, every fifth major and numbered ---
            drawCircle(color = cs.surfaceVariant, radius = r, center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()))
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val a = (-90f + i * 6f) * degree
                val len = if (major) 16.dp.toPx() else 8.dp.toPx()
                val inner = r - len
                drawLine(
                    color = if (major) cs.primary else cs.outlineVariant,
                    start = Offset(cx + inner * cos(a), cy + inner * sin(a)),
                    end = Offset(cx + r * cos(a), cy + r * sin(a)),
                    strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx())
            }
        // Outer ring reads the HOURS: 12 at top, 1..11 going clockwise, i.e. the
            // regular clock face. The radius leaves room for the major ticks (which
            // reach r-16dp): 0.72r keeps the 10sp digit block clear of the tick ends.
            drawIntoCanvas { canvas ->
                val p = numeralPaint.asFrameworkPaint()
                p.isAntiAlias = true
                p.textSize = 10.sp.toPx()
                p.color = cs.onSurfaceVariant.toArgb()
                p.textAlign = android.graphics.Paint.Align.CENTER
                val numeralRadius = r * 0.72f
                for (i in 0 until 12) {
                    // 12 sits at 12 o'clock; 1..11 follow at 30-degree steps.
                    val hour = if (i == 0) 12 else i
                    val a = (-90f + i * 30f) * degree
                    val nx = cx + numeralRadius * cos(a)
                    val ny = cy + numeralRadius * sin(a) - (p.descent() + p.ascent()) / 2f
                    canvas.nativeCanvas.drawText("$hour", nx, ny, p)
                }
            }
            // --- inner seconds ring: nested inside the minutes ring ---
            val sr = r * 0.58f
            drawCircle(color = cs.outlineVariant, radius = sr, center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()))
            for (i in 0 until 60) {
                val major = i % 5 == 0
                val a = (-90f + i * 6f) * degree
                val len = if (major) 9.dp.toPx() else 5.dp.toPx()
                val inner = sr - len
                drawLine(
                    color = if (major) cs.onSurfaceVariant else cs.outlineVariant,
                    start = Offset(cx + inner * cos(a), cy + inner * sin(a)),
                    end = Offset(cx + sr * cos(a), cy + sr * sin(a)),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx())
            }
        // Inner ring reads the MINUTES: 00 at top, then 05, 10, ... 55 going
            // clockwise. Major ticks reach sr-9dp, so 0.68sr keeps the digits clear.
            drawIntoCanvas { canvas ->
                val p = numeralPaint.asFrameworkPaint()
                p.isAntiAlias = true
                p.textSize = 8.sp.toPx()
                p.color = cs.onSurfaceVariant.toArgb()
                p.textAlign = android.graphics.Paint.Align.CENTER
                val numeralRadius = sr * 0.68f
                for (i in 0 until 12) {
                    // 00 at 12 o'clock; 05..55 follow at 30-degree steps.
                    val m = i * 5
                    val label = if (m == 0) "00" else "%02d".format(m)
                    val a = (-90f + i * 30f) * degree
                    val nx = cx + numeralRadius * cos(a)
                    val ny = cy + numeralRadius * sin(a) - (p.descent() + p.ascent()) / 2f
                    canvas.nativeCanvas.drawText(label, nx, ny, p)
                }
            }
            // --- arrows, running like a regular clock ---
            // OUTER hand = hours: 30 degrees per hour, and it glides through the
            // current hour (60 minutes of travel), exactly like a real hour hand.
            // INNER hand = minutes: 6 degrees per minute, sweeping continuously.
            val hourAngle = if (liveElapsed != null) {
                // Live: real clock reading of the elapsed time (mod 12 hours).
                (-90f + ((liveElapsed % 43200L).toFloat() / 3600f) * 30f) * degree
            } else {
                // Settable: hour value plus the minute fraction, so 2:30 shows
                // the hour hand halfway past the 2.
                val frac = dialSeconds.intValue / 60f
                (-90f + (dialMinutes.intValue % 12 + frac) * 30f) * degree
            }
            val minAngle = if (liveElapsed != null) {
                (-90f + liveMinutesNow * 6f) * degree
            } else (-90f + dialSeconds.intValue * 6f) * degree
            // Both arrows stop short of their numerals by a visible gap, so an
            // arrow never reads as touching (or crossing) the number it points
            // at. Hour numerals sit at r*0.78 with roughly 10sp of height,
            // so r*0.66 leaves the last ~5dp clear; minute numerals sit at
            // sr*0.68 with 8sp of height, so sr*0.62 does the same.
            val hourLen = r * 0.66f
            drawLine(color = cs.onSurface,
                start = Offset(cx + r * 0.14f * cos(hourAngle), cy + r * 0.14f * sin(hourAngle)),
                end = Offset(cx + hourLen * cos(hourAngle), cy + hourLen * sin(hourAngle)),
                strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
            // Minute hand keeps its own gap from the minute numerals.
            val minLenInner = sr * 0.62f
            drawLine(color = cs.error,
                start = Offset(cx + r * 0.06f * cos(minAngle), cy + r * 0.06f * sin(minAngle)),
                end = Offset(cx + minLenInner * cos(minAngle), cy + minLenInner * sin(minAngle)),
                strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            // Hub so the two arrows share a visible pivot.
            drawCircle(color = cs.onSurface, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }
        }
    }
@Composable
private fun PomodoroActivitiesDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    activities: List<Pair<CustomTimerEntity, TimerConfig>>
) {
    if (!show) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Saved Pomodoro Activities") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        text = {
            Column(Modifier.width(260.dp)) {
                if (activities.isEmpty()) {
                    Text("No saved activities yet.",
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    activities.forEach { pair ->
                        val t = pair.first
                        val cfg = pair.second
                        Row(Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(t.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.weight(1f))
                            Column {
                                Text("${cfg.workSeconds / 60}m ${cfg.workSeconds % 60}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(java.text.SimpleDateFormat("dd/MM HH:mm",
                                    java.util.Locale.getDefault()).format(t.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                }
            }
        }
    )
}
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

/**
 * Dashboard card for a mind-map-started (unlinked, profileId == 0) session.
 * Node timers are independent clocks from focus-profile timers: this card
 * renders whenever such a session runs, regardless of saved profiles.
 */
@Composable
private fun UnlinkedSessionCard(row: MultiTimerMonitor.TimerRow, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val secs = if (row.mode == TimerType.STOPWATCH) row.elapsedSeconds else row.remainingSeconds
            RotaryDurationDial(
                minutes = ((secs / 60L) % 60L).toInt(),
                seconds = (secs % 60L).toInt(),
                onMinutes = {}, onSeconds = {},
                ascent = row.mode == TimerType.STOPWATCH,
                dialSize = 64.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(row.nodeTitle, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                if (row.projectName.isNotBlank()) Text(row.projectName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${modeLabel(row.mode)} · ${row.status} · ${row.display}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TaskCard(node: NodeEntity?, projectTitle: String?, session: FocusSessionEntity?,
                     onToggleDone: (NodeEntity) -> Unit, onDismiss: () -> Unit, onPick: () -> Unit,
                     onClick: () -> Unit = {},
                     modifier: Modifier = Modifier, pomodoroLabel: String = "") {
    Card(modifier.clickable { onClick() }.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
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
                        if (pomodoroLabel.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(pomodoroLabel, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (node == null) TextButton(onClick = onPick) { Text("Choose a node") }
        }
    }
}
