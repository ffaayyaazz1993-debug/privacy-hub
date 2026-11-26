package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.MindMapSummary

/** Compact editor for the selected summary. Independent of the connector panel. */
@Composable
fun SummaryPanel(s: MindMapSummary, initialText: String, onUpdate: (MindMapSummary) -> Unit,
                 onSetText: (String) -> Unit, onAddSubtopic: () -> Unit,
                 onScope: (String, Int) -> Unit, onDelete: () -> Unit,
                 modifier: Modifier = Modifier) {
    var text by remember(s.id, initialText) { mutableStateOf(initialText) }
    var confirm by remember { mutableStateOf(false) }
    val palette = listOf(0 to "Theme", 0xFFE57373.toInt() to "Red", 0xFF81C784.toInt() to "Green",
        0xFF64B5F6.toInt() to "Blue", 0xFFFFB74D.toInt() to "Orange")

    Card(modifier.fillMaxWidth().padding(8.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("SUMMARY CONTROL PANEL", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = false,
                maxLines = 2, label = { Text("Summary text") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { onSetText(text) }) { Text("Save Text") }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Bracket", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = s.bracketShape != "angled",
                    onClick = { onUpdate(s.copy(bracketShape = "curved")) },
                    label = { Text("Curved") })
                FilterChip(selected = s.bracketShape == "angled",
                    onClick = { onUpdate(s.copy(bracketShape = "angled")) },
                    label = { Text("Angled") })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                palette.forEach { (argb, name) ->
                    val selected = s.bracketColor == argb
                    val swatch = if (argb == 0) MaterialTheme.colorScheme.outlineVariant else Color(argb)
                    Box(Modifier.size(28.dp).clip(CircleShape).background(swatch)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onUpdate(s.copy(bracketColor = argb)) }
                        .semantics { contentDescription = "$name summary bracket colour" })
                }
            }
            Text("Thickness: ${s.bracketWidth.toInt()} px", style = MaterialTheme.typography.bodySmall)
            androidx.compose.material3.Slider(value = s.bracketWidth, valueRange = 1f..8f,
                onValueChange = { onUpdate(s.copy(bracketWidth = it)) })
            Text("Text size: ${s.textSize.toInt()} sp", style = MaterialTheme.typography.bodySmall)
            androidx.compose.material3.Slider(value = s.textSize, valueRange = 10f..24f,
                onValueChange = { onUpdate(s.copy(textSize = it)) })
            FilterChip(selected = s.bold, onClick = { onUpdate(s.copy(bold = !s.bold)) },
                label = { Text("Bold text") })
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Scope", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onScope("start", -1) }) { Text("Upper −") }
                OutlinedButton(onClick = { onScope("start", 1) }) { Text("Upper +") }
                OutlinedButton(onClick = { onScope("end", 1) }) { Text("Lower +") }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onAddSubtopic) { Text("Add Subtopic") }
                Button(onClick = { confirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("Delete Summary") }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Delete summary?") },
        text = { Text("Grouped topics are kept. Only the summary and its topic node are removed.") },
        confirmButton = { Button(onClick = { confirm = false; onDelete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}
