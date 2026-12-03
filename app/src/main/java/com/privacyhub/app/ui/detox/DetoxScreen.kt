package com.privacyhub.app.ui.detox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Divider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

@Composable
fun DetoxScreen() {
    val repo = repository()
    val scope = rememberCoroutineScope()
    val profiles by repo.observeProfiles().collectAsStateWithLifecycle(emptyList())
    val activations by repo.observeActivations().collectAsStateWithLifecycle(emptyList())
    var pickerFor by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<DetoxProfileEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val live = DetoxCoordinator.liveSources(activations, now)

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 88.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Title card.
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Digital Detox",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text("Apps blocked while a detox session is live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f))
                }
            }
            Spacer(Modifier.height(16.dp))

            if (profiles.isEmpty()) {
                Text("No detox profile yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                profiles.forEach { p ->
                    DetoxProfileCard(p, live,
                        onQuickStart = { _, mins -> scope.launch { repo.startManualDetox(p.id, mins) } },
                        onQuickEnd = { a -> scope.launch { repo.endManualDetox(a.id) } },
                        onApps = { pickerFor = p.id },
                        onEdit = { editing = it },
                        onDuplicate = { scope.launch { repo.duplicateProfile(p.id) } },
                        onSetDefault = { scope.launch { repo.saveProfile(p.copy(isDefault = true)) } },
                        onDelete = {})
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
}

/** One detox profile card — inspired by the Focus profile card. */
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
                        maxLines = 1)
                    Text(if (activation == null) "idle" else "ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activation != null) cs.tertiary else cs.onSurfaceVariant)
                }
                if (p.isDefault) Text("Default", style = MaterialTheme.typography.labelSmall,
                    color = cs.tertiary)
            }
            Text("${apps.size} restricted apps · auto ${if (p.autoActivate) "on" else "off"}",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val pad = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                if (activation != null) {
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
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") })
                // Live preview.
                Text("Preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Block, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                    Text(if (name.isBlank()) "Profile name" else name, style = MaterialTheme.typography.bodyMedium)
                }
                Text("Status: IDLE", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Toggles: auto ${if (auto) "on" else "off"}, emergency ${if (emergency) "on" else "off"}, DND ${if (dnd) "on" else "off"}, keep ${if (keepOnPause) "on pause" else "suspend"}")
                Divider(Modifier.fillMaxWidth().padding(vertical = 8.dp))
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


