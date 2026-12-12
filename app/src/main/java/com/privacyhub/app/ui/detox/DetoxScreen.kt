package com.privacyhub.app.ui.detox

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.ui.maps.SectionBlockedPanel
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

/** True when the accessibility guard (DetoxGuardService) is enabled in
 *  system Accessibility settings. Only then can blocked apps be stopped
 *  automatically without a notification tap. */
private fun isGuardEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabled.split(':').any { it.contains("DetoxGuardService") }
}

/**
 * Detox dashboard. Green "Begin Your Detox" header, a plain list of created
 * profile names, and the "+" FAB. Tapping a name opens that profile inside;
 * the three-dot menu on each row renames or deletes it.
 */
@Composable
fun DetoxScreen(onOpenProfile: (Long) -> Unit = {}) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    // Warm cache: replays the last list on re-entry instead of a fresh Room SELECT.
    val profiles by repo.observeDetoxProfiles.collectAsStateWithLifecycle(emptyList())
    val detoxSettings by repo.observeSettingsWarm.collectAsStateWithLifecycle(UserSettingsEntity())
    val detoxBlocked = !detoxSettings.detoxIntraEnabled && !detoxSettings.detoxInterEnabled
        var showCreate by remember { mutableStateOf(false) }

        // Accessibility guard state, refreshed whenever the screen resumes
        // (the user returns here right after toggling it in system settings).
        val context = LocalContext.current
        var guardEnabled by remember { mutableStateOf(isGuardEnabled(context)) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) guardEnabled = isGuardEnabled(context)
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

    if (detoxBlocked) {
            SectionBlockedPanel("Detox")
            return
        }
        // Intra-operability wins when on (even if Inter is on too): the section tab
        // shows the full-screen lock screen instead of the detox profile list.
        if (detoxSettings.detoxIntraEnabled) {
            DetoxIntraLockScreen()
            return
        }
        // Row menu targets — dialogs resolve the profile from the live list by id.
    var renamingId by remember { mutableStateOf<Long?>(null) }
    var deletingId by remember { mutableStateOf<Long?>(null) }
    var editDraft by remember { mutableStateOf("") }
    val renaming = profiles.firstOrNull { it.id == renamingId }
    val deleting = profiles.firstOrNull { it.id == deletingId }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            NatureHeader()
                        Spacer(Modifier.height(12.dp))

                        // Auto-block guard: without the accessibility service enabled,
                        // Android stops the poller from opening the Toll Gate over other
                        // apps and blocked apps simply open. This card is the way in.
                        Card(
                            Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Auto-block guard",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (guardEnabled) "On - blocked apps are stopped automatically."
                                        else "Off - blocked apps can open freely. Turn the guard on so they are stopped automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (guardEnabled) {
                                    Text("On", color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                                } else {
                                    TextButton(onClick = {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }) { Text("Turn on") }
                                }
                            }
                        }

            // Profile names — tap opens, three-dot menu edits/deletes.
            profiles.forEach { p ->
                var menuOpen by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenProfile(p.id) }
                            .padding(vertical = 10.dp)
                    )
                    Box {
                        IconButton(onClick = { menuOpen = true },
                            modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Profile options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Edit", style = MaterialTheme.typography.labelMedium) },
                                onClick = { menuOpen = false; editDraft = p.name; renamingId = p.id }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error) },
                                onClick = { menuOpen = false; deletingId = p.id }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(88.dp))
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "New detox profile",
                modifier = Modifier.size(20.dp))
        }
    }

    // Create step: save the profile, then stay on the dashboard — the new
    // name shows immediately.
    if (showCreate) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New detox profile", style = MaterialTheme.typography.titleSmall) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Profile name", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.labelMedium,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = draft.isNotBlank(), onClick = {
                    val name = draft.trim()
                    showCreate = false
                    scope.launch { repo.saveProfile(DetoxProfileEntity(name = name)) }
                }) { Text("Create", style = MaterialTheme.typography.labelMedium) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        )
    }

    // Edit (rename): prefilled with the current name.
    if (renaming != null) {
        AlertDialog(
            onDismissRequest = { renamingId = null },
            title = { Text("Edit profile", style = MaterialTheme.typography.titleSmall) },
            text = {
                OutlinedTextField(
                    value = editDraft,
                    onValueChange = { editDraft = it },
                    label = { Text("Profile name", style = MaterialTheme.typography.labelSmall) },
                    textStyle = MaterialTheme.typography.labelMedium,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = editDraft.isNotBlank(), onClick = {
                    scope.launch { repo.saveProfile(renaming.copy(name = editDraft.trim())) }
                    renamingId = null
                }) { Text("Save", style = MaterialTheme.typography.labelMedium) }
            },
            dismissButton = {
                TextButton(onClick = { renamingId = null }) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        )
    }

    // Delete: confirm first; the cascade clears apps, schedules, activations
    // and node overrides that point at this profile.
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text("Delete profile?", style = MaterialTheme.typography.titleSmall) },
            text = {
                Text("\"${deleting.name}\" and its allowed apps, schedules and overrides " +
                    "will be removed.",
                    style = MaterialTheme.typography.labelMedium)
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.deleteProfile(deleting.id) }
                    deletingId = null
                }) {
                    Text("Delete", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingId = null }) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        )
    }
}

@Composable
private fun NatureHeader() {
    Card(
        modifier = Modifier.fillMaxWidth().height(130.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2E7D32)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "Menu",
                        tint = Color.White, modifier = Modifier.size(18.dp))
                    Icon(Icons.Filled.Settings, contentDescription = "Settings",
                        tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Begin your detox",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) {
                        Icon(Icons.Filled.Eco, contentDescription = "Nature",
                            tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
