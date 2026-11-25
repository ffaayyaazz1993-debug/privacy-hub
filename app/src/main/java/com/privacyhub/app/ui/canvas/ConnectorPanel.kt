package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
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

@Composable
private fun CompactToggle(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.clip(shape)
        .background(if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant)
        .border(1.dp, if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Bottom-panel editor for the selected relationship connector: seven organised sections. */
@Composable
fun ConnectorPanel(c: RelationshipConnector, onUpdate: (RelationshipConnector) -> Unit,
                   onEditLabel: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var label by remember(c.id, c.label) { mutableStateOf(c.label) }
    var width by remember(c.id, c.lineWidth) { mutableFloatStateOf(c.lineWidth) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val buttonPad = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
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
                Button(onClick = { onUpdate(c.copy(label = label.trim())); saved = true },
                    contentPadding = buttonPad) {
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
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                CompactToggle("Curved", c.lineShape == "curved") { onUpdate(c.copy(lineShape = "curved")) }
                Spacer(Modifier.padding(4.dp))
                CompactToggle("Straight", c.lineShape == "straight") { onUpdate(c.copy(lineShape = "straight")) }
                Spacer(Modifier.padding(4.dp))
                CompactToggle("Angled", c.lineShape == "angled") { onUpdate(c.copy(lineShape = "angled")) }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 3. Line style
            heading("3. Line Style")
            Row(Modifier.fillMaxWidth()) {
                CompactToggle("Solid", c.linePattern != "dashed") { onUpdate(c.copy(linePattern = "solid")) }
                Spacer(Modifier.padding(4.dp))
                CompactToggle("Dashed", c.linePattern == "dashed") { onUpdate(c.copy(linePattern = "dashed")) }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            // 4. Arrowheads
            heading("4. Arrowheads")
            Row(Modifier.fillMaxWidth()) {
                CompactToggle("Start Arrow", c.startArrow == "arrow") {
                    onUpdate(c.copy(startArrow = if (c.startArrow == "arrow") "none" else "arrow")) }
                Spacer(Modifier.padding(4.dp))
                CompactToggle("End Arrow", c.endArrow == "arrow") {
                    onUpdate(c.copy(endArrow = if (c.endArrow == "arrow") "none" else "arrow")) }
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

            // 7. Connector actions — one horizontally scrollable action strip
            heading("7. Connector Actions")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                OutlinedButton(onClick = {
                    onUpdate(c.copy(controlDx = 0f, controlDy = 0f,
                        sourceAnchor = 0.5f, targetAnchor = 0.5f, labelPosition = 0.5f))
                }, contentPadding = buttonPad) { Text("Reset Geometry") }
                Spacer(Modifier.padding(4.dp))
                OutlinedButton(onClick = {
                    onUpdate(c.copy(lineColor = 0, lineWidth = 2.5f, lineShape = "curved",
                        linePattern = "solid", startArrow = "none", endArrow = "none"))
                }, contentPadding = buttonPad) { Text("Reset Style") }
                Spacer(Modifier.padding(4.dp))
                OutlinedButton(onClick = onEditLabel, contentPadding = buttonPad) {
                    Text("Edit Label")
                }
                Spacer(Modifier.padding(4.dp))
                Button(onClick = { confirmDelete = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error),
                    contentPadding = buttonPad) { Text("Delete Connector") }
            }

        }
    }

    if (confirmDelete) {
        AlertDialog(onDismissRequest = { confirmDelete = false },
            title = { Text("Delete connector?") },
            text = { Text("Only the connector is removed. Both topics remain unchanged.") },
            confirmButton = {
                Button(onClick = { confirmDelete = false; onDelete() },
                    contentPadding = buttonPad) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false },
                contentPadding = buttonPad) { Text("Cancel") } })
    }
}
