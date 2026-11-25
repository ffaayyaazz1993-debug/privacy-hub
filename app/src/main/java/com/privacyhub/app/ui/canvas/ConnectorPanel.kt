package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.RelationshipConnector
import kotlinx.coroutines.delay

/** Bottom-panel editor for the selected relationship connector: seven organised sections. */
@Composable
fun ConnectorPanel(c: RelationshipConnector, onUpdate: (RelationshipConnector) -> Unit,
                   onEditLabel: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var label by remember(c.id, c.label) { mutableStateOf(c.label) }
    var width by remember(c.id, c.lineWidth) { mutableFloatStateOf(c.lineWidth) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val colors = listOf(
        0 to "Theme", 0xFFE57373.toInt() to "Red", 0xFF81C784.toInt() to "Green",
        0xFF64B5F6.toInt() to "Blue", 0xFFFFB74D.toInt() to "Orange"
    )
    val heading: @Composable (String) -> Unit = { title ->
        Text(title, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
    }

    LaunchedEffect(saved) { if (saved) { delay(1800); saved = false } }

    Card(modifier.imePadding().fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 440.dp)
            .verticalScroll(rememberScrollState()).padding(12.dp)) {
            Text("RELATIONSHIP CONNECTOR", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold)

            // 1. Label
            Spacer(Modifier.height(8.dp)); heading("1. Label")
            OutlinedTextField(value = label, onValueChange = { label = it },
                label = { Text("Description (optional)") }, maxLines = 3,
                modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onUpdate(c.copy(label = label.trim())); saved = true }) {
                    Text("Save Label")
                }
                if (saved) {
                    Spacer(Modifier.padding(8.dp))
                    Text("Saved", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 2. Line shape
            heading("2. Line Shape")
            Row(Modifier.fillMaxWidth()) {
                FilterChip(selected = c.lineShape == "curved",
                    onClick = { onUpdate(c.copy(lineShape = "curved")) },
                    label = { Text("Curved") }, modifier = Modifier.weight(1f))
                Spacer(Modifier.padding(4.dp))
                FilterChip(selected = c.lineShape == "straight",
                    onClick = { onUpdate(c.copy(lineShape = "straight")) },
                    label = { Text("Straight") }, modifier = Modifier.weight(1f))
                Spacer(Modifier.padding(4.dp))
                FilterChip(selected = c.lineShape == "angled",
                    onClick = { onUpdate(c.copy(lineShape = "angled")) },
                    label = { Text("Angled") }, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 3. Line style
            heading("3. Line Style")
            Row(Modifier.fillMaxWidth()) {
                FilterChip(selected = c.linePattern != "dashed",
                    onClick = { onUpdate(c.copy(linePattern = "solid")) },
                    label = { Text("Solid") }, modifier = Modifier.weight(1f))
                Spacer(Modifier.padding(4.dp))
                FilterChip(selected = c.linePattern == "dashed",
                    onClick = { onUpdate(c.copy(linePattern = "dashed")) },
                    label = { Text("Dashed") }, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 4. Arrowheads
            heading("4. Arrowheads")
            Row(Modifier.fillMaxWidth()) {
                FilterChip(selected = c.startArrow == "arrow", onClick = {
                    onUpdate(c.copy(startArrow = if (c.startArrow == "arrow") "none" else "arrow")) },
                    label = { Text("Start Arrow") }, modifier = Modifier.weight(1f))
                Spacer(Modifier.padding(4.dp))
                FilterChip(selected = c.endArrow == "arrow", onClick = {
                    onUpdate(c.copy(endArrow = if (c.endArrow == "arrow") "none" else "arrow")) },
                    label = { Text("End Arrow") }, modifier = Modifier.weight(1f))
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 5. Line width — Room is written only when the slider drag finishes
            heading("5. Line Width: ${width.toInt()} px")
            Slider(value = width, valueRange = 1f..12f,
                onValueChange = { width = it },
                onValueChangeFinished = { onUpdate(c.copy(lineWidth = width)) },
                modifier = Modifier.fillMaxWidth())
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 6. Theme / colour
            heading("6. Theme / Colour")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                colors.forEach { (argb, name) ->
                    val selected = c.lineColor == argb
                    val swatch = if (argb == 0) MaterialTheme.colorScheme.outlineVariant else Color(argb)
                    Box(Modifier.size(34.dp).clip(CircleShape).background(swatch)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onUpdate(c.copy(lineColor = argb)) }
                        .semantics { contentDescription = "$name connector colour" })
                    Spacer(Modifier.padding(horizontal = 6.dp))
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 7. Connector actions
            heading("7. Connector Actions")
            Row(Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = {
                    onUpdate(c.copy(controlDx = 0f, controlDy = 0f,
                        sourceAnchor = 0.5f, targetAnchor = 0.5f, labelPosition = 0.5f))
                }, modifier = Modifier.weight(1f)) { Text("Reset Geometry") }
                Spacer(Modifier.padding(4.dp))
                OutlinedButton(onClick = {
                    onUpdate(c.copy(lineColor = 0, lineWidth = 2.5f, lineShape = "curved",
                        linePattern = "solid", startArrow = "none", endArrow = "none"))
                }, modifier = Modifier.weight(1f)) { Text("Reset Style") }
            }
            Row(Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onEditLabel, modifier = Modifier.weight(1f)) {
                    Text("Edit Label")
                }
                Spacer(Modifier.padding(4.dp))
                Button(onClick = { confirmDelete = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f)) { Text("Delete Connector") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(onDismissRequest = { confirmDelete = false },
            title = { Text("Delete connector?") },
            text = { Text("Only the connector is removed. Both topics remain unchanged.") },
            confirmButton = {
                Button(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
    }
}
