package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.NodeEntity

/** Compact control panel for boundary wrappers. Editing happens via the Edit button. */
@Composable
fun BoundaryPanel(
    targets: List<NodeEntity>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = targets.map { it.boundaryNote.trim() }.filter { it.isNotEmpty() }.distinct()
    Card(modifier.fillMaxWidth().padding(8.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 200.dp)
                .verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("BOUNDARY CONTROL PANEL", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
            Text("${targets.size} node${if (targets.size == 1) "" else "s"} selected",
                style = MaterialTheme.typography.bodySmall)
            Text(if (labels.isEmpty()) "No boundary label set."
                 else "Label: ${labels.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onEdit, Modifier.semantics { contentDescription = "Edit boundary" }) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Text("Edit")
                }
                OutlinedButton(onClick = onRemove,
                    Modifier.semantics { contentDescription = "Remove boundary" }) { Text("Remove") }
                TextButton(onClick = onClose,
                    Modifier.semantics { contentDescription = "Close boundary panel" }) { Text("Close") }
            }
        }
    }
}
