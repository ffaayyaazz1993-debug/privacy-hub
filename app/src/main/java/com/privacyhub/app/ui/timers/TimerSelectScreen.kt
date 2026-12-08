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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.gson.Gson
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.domain.model.NodePriority
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.MultiTimerMonitor
import com.privacyhub.app.service.FocusSessionService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
fun TimerSelectScreen(nodeId: Long, onBack: () -> Unit) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var node by remember { mutableStateOf<NodeEntity?>(null) }
    var projectName by remember { mutableStateOf("") }

    // The sheet reopens at whatever the user configured last, not at Descent:
    // a silent reset reads as "the Pomodoro option disappeared".
    val saved = remember(context) { SheetPrefs.load(context) }
    var priority by remember { mutableStateOf(NodePriority.NONE) }
    var ascent by remember { mutableStateOf(saved.ascent) }
    var rounds by remember { mutableIntStateOf(saved.rounds) }
    var minutes by remember { mutableIntStateOf(saved.minutes) }
    val detoxProfiles by repo.observeProfiles().collectAsStateWithLifecycle(initialValue = emptyList())
    // Shield choice for this session: 0 = auto (resolve the chain at start),
    // DetoxCoordinator.NO_SHIELD = no block, otherwise that profile's id.
    // Auto starts as "unknown" until the LaunchedEffect resolves what the
    // chain would actually pick, so the row names the real profile instead of
    // a vague "Auto".
    var shieldChoice by remember { mutableStateOf(saved.shieldChoice) }
    fun saveSheet() = SheetPrefs.save(context,
        SheetPrefs.State(ascent, minutes, rounds, shieldChoice))
    var autoShieldName by remember { mutableStateOf<String?>(null) }
    val gson = remember { Gson() }
    // Collapsible interoperability sections below. Saved focus profiles and
    // planned sessions are pick-one shortcuts, not the full editors.
    val savedProfiles by repo.observeCustomTimers().collectAsStateWithLifecycle(initialValue = emptyList())
    var focusProfile by remember { mutableStateOf<com.privacyhub.app.data.db.CustomTimerEntity?>(null) }
    val plannedSessions by repo.planned.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    var linkedPlannedId by remember { mutableStateOf(0L) }
    var lastShieldChoice by remember { mutableStateOf(0L) }
    var focusOpen by remember { mutableStateOf(true) }
    var detoxOpen by remember { mutableStateOf(true) }
    var plannerOpen by remember { mutableStateOf(false) }
    LaunchedEffect(shieldChoice) {
        if (shieldChoice != DetoxCoordinator.NO_SHIELD) lastShieldChoice = shieldChoice
    }
    fun isElapsedRecord(t: com.privacyhub.app.data.db.CustomTimerEntity): Boolean {
        if (t.configJson.isBlank()) return false
        val cfg = runCatching { gson.fromJson(t.configJson, TimerConfig::class.java) }.getOrNull() ?: return false
        return cfg.elapsedRecord || (cfg.profileId != 0L && cfg.profileId != t.id)
    }
    fun applyProfile(p: com.privacyhub.app.data.db.CustomTimerEntity) {
        val cfg = runCatching { gson.fromJson(p.configJson, TimerConfig::class.java) }.getOrNull() ?: TimerConfig()
        focusProfile = p
        ascent = p.timerType == TimerType.STOPWATCH
        if (cfg.workSeconds > 0) minutes = (cfg.workSeconds / 60).coerceIn(1, 600)
        rounds = cfg.rounds.coerceIn(1, 8)
        saveSheet()
    }
    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(nodeId) {
        val n = repo.nodes.get(nodeId) ?: return@LaunchedEffect
        node = n
        projectName = repo.projects.get(n.projectId)?.title ?: ""
        priority = NodePriority.from(n.priority)
        // What no-override resolution would pick: the node's own binding
        // first, then project and global defaults. Shown beside "Auto" so the
        // user sees the shield they are actually accepting.
        autoShieldName = repo.resolveDetoxProfile(n.projectId, n.id, null)?.name
    }

    fun shieldLabel(): String = when {
        shieldChoice == DetoxCoordinator.NO_SHIELD -> "None"
        shieldChoice != 0L -> detoxProfiles.firstOrNull { it.id == shieldChoice }?.name ?: "None"
        autoShieldName != null -> "Auto · $autoShieldName"
        else -> "Auto"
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

            Spacer(Modifier.height(12.dp))
            SectionHeader(title = "Focus profile",
                summary = focusProfile?.name ?: "Custom timer",
                expanded = focusOpen) { focusOpen = !focusOpen }
            if (focusOpen) {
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
                            Text(if (ascent) "Ascent" else "Descent",
                                fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Start)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                                modifier = Modifier.width(20.dp).height(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = modeMenu, onDismissRequest = { modeMenu = false }) {
                            DropdownMenuItem(text = { Text("Ascent") },
                                onClick = { ascent = true; saveSheet(); modeMenu = false })
                            DropdownMenuItem(text = { Text("Descent") },
                                onClick = { ascent = false; saveSheet(); modeMenu = false })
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
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                            .clickable { focusMenu = true }
                            .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(minutes.toString(),
                                fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Start)
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                                modifier = Modifier.width(20.dp).height(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = focusMenu, onDismissRequest = { focusMenu = false }) {
                            listOf(1, 5, 10, 15, 25, 30, 45, 60, 90).forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("$m min") },
                                    onClick = { minutes = m; saveSheet(); focusMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            // Focus-profile shortcut row: inherit a saved profile's timer
            // settings (interoperability only — the full editor stays in Focus).
            Spacer(Modifier.height(10.dp))
            var profileMenu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().height(40.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                .clickable { profileMenu = true }
                .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Focus profile", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(focusProfile?.name ?: "Custom (none)", fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                    modifier = Modifier.width(20.dp).height(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                DropdownMenu(expanded = profileMenu, onDismissRequest = { profileMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Custom (none)") },
                        onClick = { focusProfile = null; profileMenu = false }
                    )
                    savedProfiles.filterNot { isElapsedRecord(it) }.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.name) },
                            onClick = { applyProfile(p); profileMenu = false }
                        )
                    }
                }
            }

            // Pomodoro count: not a mode of its own - it multiplies whichever
            // mode is selected. One block is a plain Ascent/Descent session;
            // above one, the focus length blocks with 5-minute breaks. Own row
            // for the same reason the Shield row is its own - the three-dropdown
            // row is already full, and a fourth control in it wraps values
            // mid-word on a phone.
            Spacer(Modifier.height(8.dp))
            var countMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().height(40.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .clickable { countMenu = true }
                    .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pomodoro count", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text("$rounds", fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f).padding(start = 8.dp))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                        modifier = Modifier.width(20.dp).height(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    DropdownMenu(expanded = countMenu, onDismissRequest = { countMenu = false }) {
                        (1..8).forEach { n ->
                            DropdownMenuItem(
                                text = { Text("$n") },
                                onClick = { rounds = n; saveSheet(); countMenu = false }
                            )
                        }
                    }
                }
                Text(when {
                        rounds > 1 ->
                            "$rounds × $minutes min focus with 5 min breaks · " +
                                "ends ${minutes * rounds + 5 * (rounds - 1)} min from start."
                        ascent ->
                            "One open stopwatch. A count above 1 chains $minutes min " +
                                "blocks with 5 min breaks."
                        else -> "One $minutes min countdown. A count above 1 chains blocks."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp))

            Spacer(Modifier.height(8.dp))
            if (ascent && rounds == 1) {
                Text("Counts up from 00:00:00 until you stop it — or until a count above 1 " +
                    "chains it into $minutes min blocks.",
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                OutlinedTextField(value = minutes.toString(),
                    onValueChange = { minutes = (it.toIntOrNull() ?: minutes).coerceIn(1, 600); saveSheet() },
                    label = { Text("Custom minutes") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            }

            Spacer(Modifier.height(10.dp))
            SectionHeader(title = "Detox",
                summary = if (shieldChoice == DetoxCoordinator.NO_SHIELD) "Off" else shieldLabel(),
                expanded = detoxOpen) { detoxOpen = !detoxOpen }
            if (detoxOpen) {
                Row(Modifier.fillMaxWidth().height(44.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Detox block", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Switch(
                        checked = shieldChoice != DetoxCoordinator.NO_SHIELD,
                        onCheckedChange = { on ->
                            if (on) shieldChoice = lastShieldChoice
                            else shieldChoice = DetoxCoordinator.NO_SHIELD
                            saveSheet()
                        })
                }
                if (shieldChoice != DetoxCoordinator.NO_SHIELD) {
                    Spacer(Modifier.height(8.dp))
                    var shieldMenu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().height(40.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                        .clickable { shieldMenu = true }
                        .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Shield", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(shieldLabel(), fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f).padding(start = 8.dp))
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                            modifier = Modifier.width(20.dp).height(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        DropdownMenu(expanded = shieldMenu, onDismissRequest = { shieldMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (autoShieldName != null) "Auto · $autoShieldName" else "Auto") },
                                onClick = { shieldChoice = 0L; saveSheet(); shieldMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = { shieldChoice = DetoxCoordinator.NO_SHIELD; saveSheet(); shieldMenu = false }
                            )
                            if (detoxProfiles.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No profiles yet — create one in Detox",
                                        style = MaterialTheme.typography.labelMedium) },
                                    onClick = { shieldMenu = false }
                                )
                            }
                            detoxProfiles.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.name) },
                                    onClick = { shieldChoice = p.id; saveSheet(); shieldMenu = false }
                                )
                            }
                        }
                    }
                    Text(
                        text = when {
                            shieldChoice == DetoxCoordinator.NO_SHIELD ->
                                "No block while this timer runs."
                            shieldChoice != 0L ->
                                "Blocking with this profile while this timer runs."
                            autoShieldName != null ->
                                "Auto uses this node's binding, then its project, then the default."
                            else ->
                                "Auto found no profile — this timer runs unblocked."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                }
            }

            Spacer(Modifier.height(10.dp))
            SectionHeader(title = "Planner",
                summary = plannedSessions.firstOrNull { it.id == linkedPlannedId }
                    ?.let { "Linked" } ?: "Not linked",
                expanded = plannerOpen) { plannerOpen = !plannerOpen }
            if (plannerOpen) {
                val plannedLabel: (com.privacyhub.app.data.db.PlannedSessionEntity) -> String = { ps ->
                    val date = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(ps.scheduledAt))
                    "${ps.title.ifBlank { "Planned session" }} · $date · ${ps.durationMinutes} min"
                }
                val upcoming = plannedSessions.filter { it.scheduledAt >= System.currentTimeMillis() }
                var planMenu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().height(40.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .clickable { planMenu = true }
                    .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Planned session", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(plannedSessions.firstOrNull { it.id == linkedPlannedId }
                        ?.let { plannedLabel(it) } ?: "None",
                        fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f).padding(start = 8.dp))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null,
                        modifier = Modifier.width(20.dp).height(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    DropdownMenu(expanded = planMenu, onDismissRequest = { planMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { linkedPlannedId = 0L; planMenu = false }
                        )
                        upcoming.forEach { ps ->
                            DropdownMenuItem(
                                text = { Text(plannedLabel(ps)) },
                                onClick = { linkedPlannedId = ps.id; planMenu = false }
                            )
                        }
                    }
                }
                Text("Starting the timer links it to the planned session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp))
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
                    // The count multiplies the mode, it is not a mode itself: one round is
                    // a plain Ascent/Descent session, more rounds chain focus
                    // blocks with breaks into one pomodoro session.
                    val mode = when {
                        rounds > 1 -> TimerType.POMODORO
                        ascent -> TimerType.STOPWATCH
                        else -> TimerType.COUNTDOWN
                    }
                    // The chain's clock must cover work plus the breaks between
                    // rounds, or the timer ends while the last block is running.
                    val planned = when (mode) {
                        TimerType.STOPWATCH -> 0
                        TimerType.POMODORO -> minutes * 60 * rounds + 300 * (rounds - 1)
                        else -> minutes * 60
                    }
                    val autoName = when (mode) {
                        TimerType.POMODORO -> "${n.title} - Pomodoro ×$rounds"
                        else -> "${n.title} - ${if (ascent) "Ascent" else "Descent"}"
                    }
                    // The shield decision rides in the session config: null
                    // profile id means "auto" (the manager re-resolves the
                    // chain), NO_SHIELD bypasses it, any other id is explicit.
                    // detoxEnabled=true is the sheet's own signal that a detox
                    // decision was made here.
                    val cfg = TimerConfig(
                        workSeconds = minutes * 60,
                        restSeconds = if (mode == TimerType.POMODORO) 300 else 0,
                        rounds = if (mode == TimerType.POMODORO) rounds else 1,
                        detoxEnabled = true,
                        detoxProfileId = if (shieldChoice == 0L) null else shieldChoice,
                        profileId = focusProfile?.id ?: 0L
                    )
                    val sid = MultiTimerMonitor.manager.startTimer(autoName, n.projectId, n.id,
                        SessionType.FOCUS, planned, mode, gson.toJson(cfg),
                        profileId = focusProfile?.id ?: 0L)
                    if (linkedPlannedId != 0L) {
                        runCatching { repo.planned.linkToFocusSession(linkedPlannedId, sid) }
                    }
                    FocusSessionService.start(context)
                    onBack()
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Start Timer") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Collapsible section header for the node-start sheet's interop panels. */
@Composable
private fun SectionHeader(title: String, summary: String?, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle() }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f))
        if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Filled.ArrowDropDown,
            contentDescription = if (expanded) "Collapse" else "Expand",
            modifier = Modifier.graphicsLayer { rotationZ = if (expanded) 180f else 0f })
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}