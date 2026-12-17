package com.privacyhub.app.ui.picker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.ui.repository
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.outlined.ListAlt

/**
 * Planner project picker used by the Focus section (Inter mode). Picking a
 * project assigns it to the focus profile being edited.
 */
@Composable
fun ProjectPickScreen(onPick: (ProjectEntity) -> Unit, onBack: () -> Unit) {
    val repo = repository()
    // Mind Map profiles only: planner-only groupings are not mind maps.
            // The repository-level StateFlow is the same source the Mind Map tab
            // renders from, so both screens can never disagree.
            val projects by repo.observeMindMaps.collectAsStateWithLifecycle(emptyList())

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Text("Select project", style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(64.dp))
        }
        if (projects.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No projects yet.\nCreate one from Home → Planner first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                items(projects, key = { it.id }) { p ->
                    Surface(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp)
                            .clickable { onPick(p) },
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.ListAlt, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.title, style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                if (p.description.isNotBlank()) {
                                    Text(p.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
