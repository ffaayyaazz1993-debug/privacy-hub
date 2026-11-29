package com.privacyhub.app.ui.canvas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.NodeEntity

/** Compact control panel for boundary wrappers, including style controls. */
@Composable
fun BoundaryPanel(
    targets: List<NodeEntity>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
    onStyle: (Float, Float, Int, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = targets.map { it.boundaryNote.trim() }.filter { it.isNotEmpty() }.distinct()
    val first = targets.firstOrNull()
    val styleKey = first?.let {
        "${it.id}|${it.boundaryThickness}|${it.boundaryPadding}|${it.boundaryColor}|${it.boundaryTextSize}"
    } ?: ""
    var thickness by remember(styleKey) { mutableFloatStateOf(first?.boundaryThickness ?: 1.5f) }
    var padding by remember(styleKey) { mutableFloatStateOf(first?.boundaryPadding ?: 14f) }
    var color by remember(styleKey) { mutableIntStateOf(first?.boundaryColor ?: 0) }
    var fontSize by remember(styleKey) { mutableFloatStateOf(first?.boundaryTextSize ?: 11f) }
    val palette = listOf(0 to "Theme", 0xFFEF5350.toInt() to "Red", 0xFF66BB6A.toInt() to "Green",
        0xFF42A5F5.toInt() to "Blue", 0xFFFFB74D.toInt() to "Orange", 0xFFAB47BC.toInt() to "Purple")

    Card(modifier.fillMaxWidth().padding(8.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 340.dp)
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
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Thickness: ${thickness.toInt()} px", style = MaterialTheme.typography.bodySmall)
            Slider(value = thickness, valueRange = 1f..6f,
                onValueChange = { thickness = it },
                onValueChangeFinished = { onStyle(thickness, padding, color, fontSize) },
                modifier = Modifier.semantics { contentDescription = "Boundary thickness" })
            Text("Wrapper width: ${padding.toInt()} dp", style = MaterialTheme.typography.bodySmall)
            Slider(value = padding, valueRange = 8f..28f,
                onValueChange = { padding = it },
                onValueChangeFinished = { onStyle(thickness, padding, color, fontSize) },
                modifier = Modifier.semantics { contentDescription = "Boundary width" })
            Text("Label text: ${fontSize.toInt()} sp", style = MaterialTheme.typography.bodySmall)
            Slider(value = fontSize, valueRange = 9f..20f,
                onValueChange = { fontSize = it },
                onValueChangeFinished = { onStyle(thickness, padding, color, fontSize) },
                modifier = Modifier.semantics { contentDescription = "Boundary label text size" })
            Text("Colour / theme", style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                palette.forEach { (argb, name) ->
                    val selected = color == argb
                    val swatch = if (argb == 0) MaterialTheme.colorScheme.outlineVariant else Color(argb)
                    Box(Modifier.size(28.dp).clip(CircleShape).background(swatch)
                        .border(if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable {
                            color = argb
                            onStyle(thickness, padding, argb, fontSize)
                        }
                        .semantics { contentDescription = "$name boundary colour" })
                }
            }
        }
    }
}
