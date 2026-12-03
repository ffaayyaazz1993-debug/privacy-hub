package com.privacyhub.app.ui.detox

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

@Composable
fun DetoxScreen() {
    val repo = repository()
    val scope = rememberCoroutineScope()
    // Detox keeps exactly two things on screen: the profile search field and
    // the plus button that creates a profile. Everything else (dashboard
    // cards, status strip, schedules) is coming back in a later pass.
    var pickerFor by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<DetoxProfileEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Title card — the only thing besides the search field until the
            // full dashboard comes back in a later pass.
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
            OutlinedTextField(value = query, onValueChange = { query = it },
                label = { Text("Search detox profiles") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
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


