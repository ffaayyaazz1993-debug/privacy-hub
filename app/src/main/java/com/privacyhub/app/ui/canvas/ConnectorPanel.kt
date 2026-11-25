package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.RelationshipConnector

/** Compact Material 3 format panel for the selected relationship connector. */
@Composable
fun ConnectorPanel(c: RelationshipConnector, onUpdate: (RelationshipConnector) -> Unit,
                   onEditLabel: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var label by remember(c.id, c.label) { mutableStateOf(c.label) }
    val colors = listOf(0 to "Theme", 0xFFE57373.toInt() to "Red", 0xFF81C784.toInt() to "Green",
        0xFF64B5F6.toInt() to "Blue", 0xFFFFB74D.toInt() to "Orange")
    Card(modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text("Relationship connector", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = label, onValueChange = { label = it }, singleLine = true,
                label = { Text("Label (optional)") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Button(onClick = { onUpdate(c.copy(label = label.trim())) }) { Text("Save label") }
                Spacer(Modifier.padding(4.dp))
                FilterChip(selected = c.lineShape == "curved", onClick = { onUpdate(c.copy(lineShape = "curved")) },
                    label = { Text("Curved") })
                FilterChip(selected = c.lineShape == "straight", onClick = { onUpdate(c.copy(lineShape = "straight")) },
                    label = { Text("Straight") })
                FilterChip(selected = c.lineShape == "angled", onClick = { onUpdate(c.copy(lineShape = "angled")) },
                    label = { Text("Angled") })
                FilterChip(selected = c.linePattern == "dashed", onClick = {
                    onUpdate(c.copy(linePattern = if (c.linePattern == "dashed") "solid" else "dashed")) },
                    label = { Text("Dashed") })
                FilterChip(selected = c.startArrow == "arrow", onClick = {
                    onUpdate(c.copy(startArrow = if (c.startArrow == "arrow") "none" else "arrow")) },
                    label = { Text("Start arrow") })
                FilterChip(selected = c.endArrow == "arrow", onClick = {
                    onUpdate(c.copy(endArrow = if (c.endArrow == "arrow") "none" else "arrow")) },
                    label = { Text("End arrow") })
                AssistChip(onClick = {
                    onUpdate(c.copy(lineWidth = when (c.lineWidth) {
                        2.5f -> 5f; 5f -> 8f; else -> 2.5f })) },
                    label = { Text("Width ${c.lineWidth.toInt()}") })
                colors.forEach { (argb, name) ->
                    AssistChip(onClick = { onUpdate(c.copy(lineColor = argb)) }, label = { Text(name) })
                }
                TextButton(onClick = { onUpdate(c.copy(controlDx = 0f, controlDy = 0f,
                    sourceAnchor = 0.5f, targetAnchor = 0.5f, labelPosition = 0.5f)) }) {
                    Text("Reset geometry")
                }
                TextButton(onClick = { onUpdate(c.copy(lineColor = 0, lineWidth = 2.5f, lineShape = "curved",
                    linePattern = "solid", startArrow = "none", endArrow = "none")) }) { Text("Reset style") }
                TextButton(onClick = onEditLabel) { Text("Edit label") }
                TextButton(onClick = onDelete) { Text("Delete connector") }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
