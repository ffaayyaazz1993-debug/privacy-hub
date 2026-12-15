package com.privacyhub.app.ui.detox

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.detox.DetoxPollService
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Presets offered on the create screen; the full list stays on the profile console. */
private val CREATE_PRESETS = listOf(5, 10, 25, 30)

/**
 * Detox profile form (Detox dashboard "+" → create; an existing profile
 * row opens the same form in edit mode).
 *
 * Everything a profile needs lives here: the name, the timer mode
 * (Zero to Infinity or a predefined countdown) and the apps to detox.
 * Save inserts a new profile - or updates the existing one and syncs its
 * apps - and returns to the dashboard.
 */
@Composable
fun DetoxProfileCreateScreen(profileId: Long = 0L, onBack: () -> Unit) {
    val repo = repository()
    val scope = rememberCoroutineScope()

    val editing = profileId != 0L
    val context = LocalContext.current
    val profiles by repo.observeDetoxProfiles.collectAsStateWithLifecycle(emptyList())
    val profile = profiles.firstOrNull { it.id == profileId }
    val dbApps by repo.observeDetoxApps(profileId).collectAsStateWithLifecycle(emptyList())
    // Live activation of THIS profile - drives Start/End. Other profiles'
    // activations are not ours to end.
    val activations by repo.observeActivations().collectAsStateWithLifecycle(emptyList())
    val live = activations.firstOrNull {
        it.profileId == profileId && DetoxCoordinator.isSourceLive(it, System.currentTimeMillis())
    }

    var name by remember { mutableStateOf("") }
    var infinite by remember { mutableStateOf(false) }
    var minutes by remember { mutableStateOf(25) }
    var loaded by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var saved by remember { mutableStateOf(false) }

    // Edit mode: adopt the row once. Read both flows with first() - a
    // LaunchedEffect keyed on the collected states sees the profile arrive
    // before the apps flow's first emission, which prefills nothing.
    LaunchedEffect(profileId) {
        if (!editing) return@LaunchedEffect
        val p = repo.observeDetoxProfiles.first().firstOrNull { it.id == profileId } ?: return@LaunchedEffect
        val apps = repo.observeDetoxApps(profileId).first()
        if (loaded) return@LaunchedEffect
        name = p.name
        infinite = p.isInfinite
        minutes = p.durationMinutes
        chosen.value = apps.associate { it.packageName to it.label }
        loaded = true
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back",
                    modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(if (editing) "Edit detox profile" else "New detox profile",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))

        // ---- Name ----
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Profile name", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. Study, Night, Instagram break") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // ---- Timer mode: the two clocks a profile can run on ----
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Timer mode", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                TimerModeOption(
                    title = "Zero to Infinity",
                    subtitle = "Counts up from zero and runs until you end detox yourself",
                    selected = infinite,
                    onClick = { infinite = true }
                )
                Spacer(Modifier.height(8.dp))
                TimerModeOption(
                    title = "Predefined time",
                    subtitle = if (infinite) "Ends on its own after the time you pick"
                               else "$minutes min — picks end on their own",
                    selected = !infinite,
                    onClick = { infinite = false }
                )
                if (!infinite) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CREATE_PRESETS.forEach { m ->
                            val on = m == minutes
                            Box(
                                Modifier.background(
                                    if (on) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp)
                                ).clickable { minutes = m }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("$m min",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (on) Color.White
                                            else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // ---- Apps to detox ----
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Detox apps", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (chosen.value.isEmpty()) "No app selected yet."
                    else chosen.value.values.sorted().joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { pickerOpen = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp, vertical = 6.dp)
                ) { Text(if (chosen.value.isEmpty()) "Choose apps" else "Edit apps (${chosen.value.size})",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---- Start / End detox (edit mode only: there is a row to activate) ----
        if (editing && profile != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Detox activation", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (live != null) {
                            if (live.endsAt <= 0L) "Live now - runs until you end it (no end time)"
                            else "Live now"
                        } else if (profile.isInfinite)
                            "Zero to Infinity - starts now and runs until you end it."
                        else
                            "Starts now and ends on its own after ${profile.durationMinutes} min.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                if (live != null) {
                                    repo.endManualDetox(live.id)
                                    DetoxPollService.stop(context)
                                } else {
                                    // infinite -> 0 (endsAt = 0, the coordinator's
                                    // no-end sentinel); countdown -> the stored minutes.
                                    repo.startManualDetox(
                                        profileId,
                                        if (profile.isInfinite) 0 else profile.durationMinutes)
                                    DetoxPollService.start(context)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (live != null) MaterialTheme.colorScheme.error
                                            else Color(0xFF2E7D32))
                    ) {
                        Text(
                            if (live != null) "End detox" else "Start detox",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // ---- Save ----
        Button(
            onClick = {
                if (saved || name.isBlank()) return@Button
                saved = true
                val finalName = name.trim()
                val timerType = if (infinite) DetoxProfileEntity.TIMER_TYPE_INFINITE
                                else DetoxProfileEntity.TIMER_TYPE_COUNTDOWN
                val apps = chosen.value.toMap()
                scope.launch {
                    val id = if (editing && profile != null) {
                        repo.saveProfile(profile.copy(
                            name = finalName, timerType = timerType, durationMinutes = minutes))
                        // apps sync: add newly picked, drop deselected.
                        val current = dbApps.map { it.packageName }.toSet()
                        apps.forEach { (pkg, label) ->
                            if (pkg !in current) repo.addBlockedApp(profileId, pkg, label)
                        }
                        dbApps.forEach { if (it.packageName !in apps) repo.removeBlockedApp(profileId, it.packageName) }
                        profileId
                    } else {
                        val newId = repo.saveProfile(DetoxProfileEntity(
                            name = finalName, timerType = timerType, durationMinutes = minutes))
                        apps.forEach { (pkg, label) -> repo.addBlockedApp(newId, pkg, label) }
                        newId
                    }
                    onBack()
                }
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
        ) {
            Text(if (editing) "Save changes" else "Save profile",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (pickerOpen) {
        CreateAppPickerDialog(
            selected = chosen.value,
            onToggle = { pkg, label ->
                val m = chosen.value.toMutableMap()
                if (m.containsKey(pkg)) m.remove(pkg) else m[pkg] = label
                chosen.value = m
            },
            onDismiss = { pickerOpen = false }
        )
    }
}

/** One selectable timer-mode row with a radio dot. */
@Composable
private fun TimerModeOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(18.dp)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    CircleShape
                )
                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null,
                tint = Color.White, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Local app picker for the create screen: the profile row does not exist yet. */
@Composable
private fun CreateAppPickerDialog(
    selected: Map<String, String>,
    onToggle: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps = remember(query) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .mapNotNull { ri ->
                val pkg = ri.activityInfo.packageName
                if (pkg == context.packageName || pkg.contains("launcher") ||
                    pkg.contains("systemui")) null
                else Triple(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
            }
            .sortedBy { it.second.lowercase() }
            .filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose apps to detox (${selected.size} selected)") },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it },
                    label = { Text("Search apps") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                LazyColumn(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    items(apps, key = { it.first }) { (pkg, label, icon) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                bitmap = remember(pkg) { icon.toBitmap(48, 48).asImageBitmap() },
                                contentDescription = null, modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(pkg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            Checkbox(
                                checked = selected.containsKey(pkg),
                                onCheckedChange = { onToggle(pkg, label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}