package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.MindMapSummary

/** Compact editor for the selected summary, styled like the boundary control panel. */
@Composable
fun SummaryPanel(
    s: MindMapSummary,
    initialText: String,
    onUpdate: (MindMapSummary) -> Unit,
    onSetText: (String) -> Unit,
    onEditText: () -> Unit,
    onAddSubtopic: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirm by remember { mutableStateOf(false) }
    val styleKey = "${s.id}|${s.bracketWidth}|${s.bracketGap}|${s.bracketColor}|${s.textSize}"
    var thickness by remember(styleKey) { mutableFloatStateOf(s.bracketWidth) }
    var width by remember(styleKey) { mutableFloatStateOf(s.bracketGap) }
    var colour by remember(styleKey) { mutableIntStateOf(s.bracketColor) }
    var textSize by remember(styleKey) { mutableFloatStateOf(s.textSize) }
    val palette = listOf(0 to "Theme", 0xFFE57373.toInt() to "Red", 0xFF81C784.toInt() to "Green",
        0xFF64B5F6.toInt() to "Blue", 0xFFFFB74D.toInt() to "Orange", 0xFFAB47BC.toInt() to "Purple")

    Card(modifier.fillMaxWidth().padding(8.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("SUMMARY CONTROL PANEL", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
            Text("Text: ${initialText.ifBlank { "(empty)" }}", style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onEditText,
                    Modifier.semantics { contentDescription = "Edit summary text" }) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Text("Edit")
                }
                OutlinedButton(onClick = { confirm = true },
                    Modifier.semantics { contentDescription = "Remove summary" }) { Text("Remove") }
                TextButton(onClick = onClose,
                    Modifier.semantics { contentDescription = "Close summary panel" }) { Text("Close") }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Bracket shape", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = s.bracketShape != "angled",
                    onClick = { onUpdate(s.copy(bracketShape = "curved")) }, label = { Text("Curved") })
                FilterChip(selected = s.bracketShape == "angled",
                    onClick = { onUpdate(s.copy(bracketShape = "angled")) }, label = { Text("Angled") })
            }
            Text("Thickness: ${thickness.toInt()} px", style = MaterialTheme.typography.bodySmall)
            Slider(value = thickness, valueRange = 1f..8f,
                onValueChange = { thickness = it },
                onValueChangeFinished = { onUpdate(s.copy(bracketWidth = thickness)) },
                modifier = Modifier.semantics { contentDescription = "Summary thickness" })
            Text("Width: ${width.toInt()} dp", style = MaterialTheme.typography.bodySmall)
            Slider(value = width, valueRange = 6f..32f,
                onValueChange = { width = it },
                onValueChangeFinished = { onUpdate(s.copy(bracketGap = width)) },
                modifier = Modifier.semantics { contentDescription = "Summary width" })
            Text("Colour / theme", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                palette.forEach { (argb, name) ->
                    val selected = colour == argb
                    val swatch = if (argb == 0) MaterialTheme.colorScheme.outlineVariant else Color(argb)
                    Box(Modifier.size(28.dp).clip(CircleShape).background(swatch)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable {
                            colour = argb
                            onUpdate(s.copy(bracketColor = argb))
                        }
                        .semantics { contentDescription = "$name summary colour" })
                }
            }
            Text("Text size: ${textSize.toInt()} sp", style = MaterialTheme.typography.bodySmall)
            Slider(value = textSize, valueRange = 10f..24f,
                onValueChange = { textSize = it },
                onValueChangeFinished = { onUpdate(s.copy(textSize = textSize)) },
                modifier = Modifier.semantics { contentDescription = "Summary text size" })
            FilterChip(selected = s.bold, onClick = { onUpdate(s.copy(bold = !s.bold)) },
                label = { Text("Bold text") })
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onAddSubtopic) { Text("Add Subtopic") }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Remove summary?") },
        text = { Text("Grouped topics are kept. Only the summary and its topic node are removed.") },
        confirmButton = {
            Button(onClick = { confirm = false; onDelete() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text("Remove")
            }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}
