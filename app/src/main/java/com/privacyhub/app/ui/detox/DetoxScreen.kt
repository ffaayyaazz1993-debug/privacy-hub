package com.privacyhub.app.ui.detox

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.data.db.DetoxScheduleEntity
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.detox.DndController
import com.privacyhub.app.detox.DetoxScheduler
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

@Composable
fun DetoxScreen() {
    val context = LocalContext.current
    val repo = repository()
    val scope = rememberCoroutineScope()
    val profiles by repo.observeProfiles().collectAsStateWithLifecycle(emptyList())
    val activations by repo.observeActivations().collectAsStateWithLifecycle(emptyList())
    val schedules by repo.observeSchedules().collectAsStateWithLifecycle(emptyList())
    var refresh by remember { mutableStateOf(0) }
    var restrictedCount by remember { mutableStateOf(0) }
    var pickerFor by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<DetoxProfileEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<DetoxScheduleEntity?>(null) }
    var creatingSchedule by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Long?>(null) }

    val now = System.currentTimeMillis()
    val live = DetoxCoordinator.liveSources(activations, now)
    LaunchedEffect(live) { restrictedCount = repo.blockedPackages(live.map { it.profileId }).size }
    val accessibilityOn = remember(refresh) {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(context.packageName) == true
    }
    val dndOn = remember(refresh) { DndController.canUse(context) }

    Box(Modifier.fillMaxSize()) {
        // The dashboard sits in the scrolling column; the schedules section keeps
        // its place below it, and the plus button floats as on the Focus tab.
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 88.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DetoxDashboard(
                profiles = profiles,
                live = live,
                restrictedPackages = restrictedCount,
                schedulesCount = schedules.size,
                accessibilityOn = accessibilityOn,
                dndOn = dndOn,
                onOpenGuard = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                onOpenDnd = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                onQuickStart = { p, mins -> scope.launch { repo.startManualDetox(p.id, mins) } },
                onQuickEnd = { a -> scope.launch { repo.endManualDetox(a.id) } },
                onApps = { p -> pickerFor = p.id },
                onEdit = { editing = it },
                onDuplicate = { p -> scope.launch { repo.duplicateProfile(p.id) } },
                onSetDefault = { p -> scope.launch { repo.saveProfile(p.copy(isDefault = true)) } },
                onDelete = { p -> pendingDelete = p.id },
            )

            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Schedules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                Button(onClick = { creatingSchedule = true }, enabled = profiles.isNotEmpty()) { Text("New schedule") }
            }
            schedules.forEach { s ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall)
                        Text("Days ${s.weekdays} · ${String.format("%02d:%02d", s.startMinute / 60, s.startMinute % 60)}–${String.format("%02d:%02d", s.endMinute / 60, s.endMinute % 60)}",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { editingSchedule = s }) { Text("Edit") }
                            TextButton(onClick = { scope.launch { repo.deleteSchedule(s.id) } }) { Text("Delete") }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { creating = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New detox profile")
        }
    }

    // Destructive action confirmed at screen level, same rule as the Focus
    // dashboard: it cannot be triggered by a stray tap inside the list.
    pendingDelete?.let { delId ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this detox profile?") },
            text = { Text("The profile, its restricted apps and its sessions will be removed.") },
            confirmButton = {
                TextButton(onClick = { pendingDelete = null; scope.launch { repo.deleteProfile(delId) } }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    if (creating || editing != null) {
        ProfileEditorDialog(profile = editing, onDismiss = { creating = false; editing = null },
            onSave = { name, desc, pause, dnd, emergency, auto, pid ->
                val existing = editing
                scope.launch {
                    val id = repo.saveProfile((existing ?: DetoxProfileEntity(name = name, projectId = pid)).copy(
                        name = name, description = desc, pauseBehaviour = pause,
                        dndEnabled = dnd, emergencyEnabled = emergency, autoActivate = auto))
                    if (existing == null && id > 0) pickerFor = id
                    creating = false; editing = null
                }
            })
    }
    pickerFor?.let { pid ->
        AppPickerDialog(profileId = pid, onDismiss = { pickerFor = null },
            onAdd = { pkg, label -> scope.launch { repo.addBlockedApp(pid, pkg, label) } },
            onRemove = { pkg -> scope.launch { repo.removeBlockedApp(pid, pkg) } })
    }
    if (creatingSchedule || editingSchedule != null) {
        ScheduleEditorDialog(schedule = editingSchedule, profiles = profiles, onDismiss = { creatingSchedule = false; editingSchedule = null },
            onSave = { name, pid, days, start, end ->
                scope.launch {
                    repo.saveSchedule((editingSchedule ?: DetoxScheduleEntity(name = name, profileId = pid)).copy(
                        name = name, profileId = pid, weekdays = days, startMinute = start, endMinute = end))
                    DetoxScheduler.scheduleAll(context)
                    creatingSchedule = false; editingSchedule = null
                }
            })
    }
}

/**
 * The Detox dashboard: the same idea as the Focus dashboard — one hero card
 * holding every profile as its own card — with a deliberately different face.
 * Tertiary colours instead of primary, a shield-style status strip, per-card
 * quick-start chips instead of a timer dial, and no dial anywhere.
 */
@Composable
private fun DetoxDashboard(
    profiles: List<DetoxProfileEntity>,
    live: List<DetoxActivationEntity>,
    restrictedPackages: Int,
    schedulesCount: Int,
    accessibilityOn: Boolean,
    dndOn: Boolean,
    onOpenGuard: () -> Unit,
    onOpenDnd: () -> Unit,
    onQuickStart: (DetoxProfileEntity, Int) -> Unit,
    onQuickEnd: (DetoxActivationEntity) -> Unit,
    onApps: (DetoxProfileEntity) -> Unit,
    onEdit: (DetoxProfileEntity) -> Unit,
    onDuplicate: (DetoxProfileEntity) -> Unit,
    onSetDefault: (DetoxProfileEntity) -> Unit,
    onDelete: (DetoxProfileEntity) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val shown = profiles.filter { it.name.contains(query.trim(), ignoreCase = true) }
    val activeProfiles = live.map { it.profileId }.distinct().size
    Card(Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.tertiaryContainer)) {
        Column(Modifier.padding(14.dp)) {
            Text("DETOX DASHBOARD", style = MaterialTheme.typography.labelSmall,
                color = cs.onTertiaryContainer.copy(alpha = 0.7f))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Status dot: on only while at least one profile is restricted.
                Box(Modifier.size(8.dp).background(
                    if (live.isNotEmpty()) cs.tertiary else cs.outline, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(if (live.isEmpty()) "Detox is off"
                     else "Detox active — $activeProfiles profile(s)",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = cs.onTertiaryContainer)
            }
            Text("Profiles: ${profiles.size} · Schedules: $schedulesCount · $restrictedPackages apps restricted",
                style = MaterialTheme.typography.bodySmall, color = cs.onTertiaryContainer)
            if (!accessibilityOn || !dndOn) {
                Spacer(Modifier.height(4.dp))
                Text("Guard: ${if (accessibilityOn) "on" else "off — apps are NOT blocked"} · " +
                     "DND: ${if (dndOn) "available" else "not granted (optional)"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accessibilityOn) cs.onTertiaryContainer else cs.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!accessibilityOn) OutlinedButton(onClick = onOpenGuard) { Text("Enable guard") }
                    if (!dndOn) OutlinedButton(onClick = onOpenDnd) { Text("DND access") }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = query, onValueChange = { query = it },
                label = { Text("Search detox profiles") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            if (shown.isEmpty()) {
                Text(if (profiles.isEmpty()) "No detox profile yet" else "No profile matches",
                    style = MaterialTheme.typography.bodySmall, color = cs.onTertiaryContainer)
            } else {
                // Every profile is its own card with a gap between cards, so the
                // list reads as separate items instead of one continuous block.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { p ->
                        DetoxProfileCard(p, live, onQuickStart, onQuickEnd, onApps, onEdit,
                            onDuplicate, onSetDefault, onDelete)
                    }
                }
            }
        }
    }
}

/** One detox profile row: shield icon, status pill, quick start chips, actions. */
@Composable
private fun DetoxProfileCard(
    p: DetoxProfileEntity,
    live: List<DetoxActivationEntity>,
    onQuickStart: (DetoxProfileEntity, Int) -> Unit,
    onQuickEnd: (DetoxActivationEntity) -> Unit,
    onApps: (DetoxProfileEntity) -> Unit,
    onEdit: (DetoxProfileEntity) -> Unit,
    onDuplicate: (DetoxProfileEntity) -> Unit,
    onSetDefault: (DetoxProfileEntity) -> Unit,
    onDelete: (DetoxProfileEntity) -> Unit,
) {
    val repo = repository()
    val apps by repo.observeDetoxApps(p.id).collectAsStateWithLifecycle(emptyList())
    val activation = live.firstOrNull { it.profileId == p.id }
    val cs = MaterialTheme.colorScheme
    val endsLabel = activation?.let {
        java.text.DateFormat.getTimeInstance().format(java.util.Date(it.endsAt))
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp)
                    .background(if (activation != null) cs.tertiaryContainer else cs.surfaceVariant, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Block, contentDescription = null,
                        tint = if (activation != null) cs.tertiary else cs.onSurfaceVariant,
                        modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // A running manual session shows its end time; a
                    // schedule-driven one just reads active.
                    Text(if (activation == null) "idle" else "ACTIVE until $endsLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activation != null) cs.tertiary else cs.onSurfaceVariant)
                }
                if (p.isDefault) Text("Default", style = MaterialTheme.typography.labelSmall,
                    color = cs.tertiary)
            }
            Text("${p.description.ifBlank { "No description" }} · " +
                 "${if (p.pauseBehaviour == "KEEP") "keeps Detox on pause" else "suspends on pause"} · " +
                 "DND ${if (p.dndEnabled) "on" else "off"}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant)
            Text("${apps.size} restricted apps · auto ${if (p.autoActivate) "on" else "off"}",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val pad = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                if (activation != null) {
                    // Only a manual session can be ended from here; a
                    // schedule-driven one expires on its own.
                    if (activation.sourceType == "MANUAL") {
                        OutlinedButton(onClick = { onQuickEnd(activation) }, contentPadding = pad) {
                            Text("End now", maxLines = 1)
                        }
                    }
                } else {
                    listOf(30 to "30m", 60 to "1h", 90 to "1½h").forEach { (mins, label) ->
                        OutlinedButton(enabled = apps.isNotEmpty(),
                            onClick = { onQuickStart(p, mins) }, contentPadding = pad) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                // Apps stays inline — it is the primary configuration action.
                // Everything else goes into the overflow menu, the same pattern
                // the Focus dashboard row uses. A Row does not wrap, so five
                // text buttons beside the chips run off the right edge of a
                // small screen (verified on device: only Apps was visible).
                TextButton(onClick = { onApps(p) }) { Text("Apps") }
                Box {
                    var menuOpen by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Profile actions",
                            tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Edit") },
                            onClick = { menuOpen = false; onEdit(p) })
                        DropdownMenuItem(text = { Text("Duplicate") },
                            onClick = { menuOpen = false; onDuplicate(p) })
                        if (!p.isDefault) {
                            DropdownMenuItem(text = { Text("Set default") },
                                onClick = { menuOpen = false; onSetDefault(p) })
                        }
                        DropdownMenuItem(text = { Text("Delete", color = cs.error) },
                            onClick = { menuOpen = false; onDelete(p) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileEditorDialog(profile: DetoxProfileEntity?, onDismiss: () -> Unit,
                                onSave: (String, String, String, Boolean, Boolean, Boolean, Long?) -> Unit) {
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var desc by remember { mutableStateOf(profile?.description ?: "") }
    var keepOnPause by remember { mutableStateOf(profile?.pauseBehaviour != "SUSPEND") }
    var dnd by remember { mutableStateOf(profile?.dndEnabled ?: false) }
    var emergency by remember { mutableStateOf(profile?.emergencyEnabled ?: true) }
    var auto by remember { mutableStateOf(profile?.autoActivate ?: true) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (profile == null) "New Detox profile" else "Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                ToggleRow("Keep Detox active while Pomodoro is paused", keepOnPause) { keepOnPause = it }
                ToggleRow("Use Do Not Disturb during Detox", dnd) { dnd = it }
                ToggleRow("Allow emergency override", emergency) { emergency = it }
                ToggleRow("Auto-activate during Pomodoro", auto) { auto = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, desc, if (keepOnPause) "KEEP" else "SUSPEND", dnd, emergency, auto, profile?.projectId) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ScheduleEditorDialog(schedule: DetoxScheduleEntity?, profiles: List<DetoxProfileEntity>,
                                 onDismiss: () -> Unit,
                                 onSave: (String, Long, String, Int, Int) -> Unit) {
    var name by remember { mutableStateOf(schedule?.name ?: "") }
    var profileId by remember { mutableStateOf(schedule?.profileId ?: profiles.firstOrNull()?.id ?: -1L) }
    var days by remember { mutableStateOf(schedule?.weekdays?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.toSet() ?: setOf(0,1,2,3,4,5,6)) }
    var startH by remember { mutableStateOf(((schedule?.startMinute ?: 18*60) / 60).toString()) }
    var startM by remember { mutableStateOf(((schedule?.startMinute ?: 18*60) % 60).toString()) }
    var endH by remember { mutableStateOf(((schedule?.endMinute ?: 19*60) / 60).toString()) }
    var endM by remember { mutableStateOf(((schedule?.endMinute ?: 19*60) % 60).toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (schedule == null) "New Detox schedule" else "Edit schedule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                Text("Profile", style = MaterialTheme.typography.labelMedium)
                profiles.forEach { p -> FilterChip(selected = profileId == p.id, onClick = { profileId = p.id }, label = { Text(p.name) }) }
                Text("Days (Mon-first)", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf("M","T","W","T","F","S","S").forEachIndexed { i, d -> FilterChip(selected = i in days, onClick = { days = if (i in days) days - i else days + i }, label = { Text(d) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = startH, onValueChange = { startH = it }, label = { Text("Start h") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = startM, onValueChange = { startM = it }, label = { Text("m") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = endH, onValueChange = { endH = it }, label = { Text("End h") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = endM, onValueChange = { endM = it }, label = { Text("m") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && profileId > 0, onClick = {
                val sh = (startH.toIntOrNull() ?: 0).coerceIn(0,23); val sm = (startM.toIntOrNull() ?: 0).coerceIn(0,59)
                val eh = (endH.toIntOrNull() ?: 0).coerceIn(0,23); val em = (endM.toIntOrNull() ?: 0).coerceIn(0,59)
                onSave(name, profileId, days.sorted().joinToString(","), sh*60+sm, eh*60+em)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
