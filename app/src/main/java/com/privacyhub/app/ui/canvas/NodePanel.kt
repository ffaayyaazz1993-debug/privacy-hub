package com.privacyhub.app.ui.canvas

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.domain.model.NodeEditing
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.util.formatDuration

fun statusLabel(s: NodeStatus): String = when (s) {
    NodeStatus.NOT_STARTED -> "Not started"
    NodeStatus.IN_PROGRESS -> "In progress"
    NodeStatus.COMPLETED -> "Completed"
    NodeStatus.NEEDS_REVISION -> "Needs revision"
}
fun statusColor(s: NodeStatus): Color = when (s) {
    NodeStatus.NOT_STARTED -> Color(0xFF9E9E9E)
    NodeStatus.IN_PROGRESS -> Color(0xFF42A5F5)
    NodeStatus.COMPLETED -> Color(0xFF66BB6A)
    NodeStatus.NEEDS_REVISION -> Color(0xFFFFA726)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodePanel(vm: CanvasViewModel, node: NodeEntity, onEdit: () -> Unit, onStartFocus: () -> Unit,
                   onPlanner: () -> Unit = {},
                   intraEnabled: Boolean = true, showFocus: Boolean = true, showPlanner: Boolean = true, showDetox: Boolean = true,
                   onChild: () -> Unit = {}, onSibling: () -> Unit = {},
                   onBoundary: () -> Unit = {},
              onHistory: () -> Unit, onRecall: () -> Unit, onReview: () -> Unit, onProgress: () -> Unit,
              onDetox: () -> Unit, renameSignal: Int = 0, showExtras: Boolean = false,
              modifier: Modifier = Modifier) {
    var renaming by remember { mutableStateOf(false) }
    var draft by remember(node.id) { mutableStateOf(node.title) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(node.title) { if (!renaming) draft = node.title }
    LaunchedEffect(renaming) { if (renaming) focusRequester.requestFocus() }
    LaunchedEffect(renameSignal) { if (renameSignal > 0) { draft = node.title; renaming = true } }
    fun commitRename() {
        val next = draft.trim()
        if (next.isNotEmpty() && next != node.title) vm.renameNode(node.id, next)
        renaming = false
    }
    Card(modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (renaming) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Node title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(focusRequester),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { commitRename() }),
                    )
                    TextButton(onClick = { renaming = false }) { Text("Cancel") }
                    TextButton(onClick = { commitRename() }) { Text("Save") }
                } else {
                    Text(node.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).clickable { renaming = true; draft = node.title }, maxLines = 1)
                    Text(statusLabel(node.status), style = MaterialTheme.typography.labelMedium, color = statusColor(node.status))
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                "Est ${node.estimatedSessions} · Done ${node.completedSessions} · ${formatDuration(node.totalFocusSeconds)} focused",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (node.estimatedSessions > 0) {
                val frac = (node.completedSessions.toFloat() / node.estimatedSessions).coerceIn(0f, 1f)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            if (showExtras) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showFocus) AssistChip(onClick = onStartFocus, label = { Text("Start focus") })
                    if (showPlanner) AssistChip(onClick = onPlanner, label = { Text("Planner") })
                    if (intraEnabled) AssistChip(onClick = onBoundary, label = { Text("Boundary") })
                    if (showDetox) AssistChip(onClick = onDetox, label = { Text("Detox profile") })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)

data class NodeAttachment(val name: String, val uri: String, val mime: String, val size: Long = 0L)

// No anonymous TypeToken subclass: R8 full mode strips the generic Signature
// attribute off anonymous classes, which crashed the Canvas screen in release
// builds ("TypeToken must be created with a type argument"). getParameterized
// builds the same java.lang.reflect.Type without any reflection signature.
private val attachmentType: java.lang.reflect.Type =
    TypeToken.getParameterized(List::class.java, NodeAttachment::class.java).type

private fun parseAttachments(json: String): List<NodeAttachment> = try {
    if (json.isBlank()) emptyList()
    else Gson().fromJson<List<NodeAttachment>>(json, attachmentType) ?: emptyList()
} catch (_: Exception) { emptyList() }

private fun fileSizeLabel(size: Long): String = when {
    size <= 0 -> ""
    size < 1024 -> "$size B"
    size < 1024 * 1024 -> "${size / 1024} KB"
    else -> "${size / (1024 * 1024)} MB"
}

@Composable
fun NodeEditDialog(node: NodeEntity, allNodes: List<NodeEntity>, onDismiss: () -> Unit,
                   onSave: (NodeEntity) -> Unit, onDelete: () -> Unit = {}) {
    var title by remember(node.id) { mutableStateOf(node.title) }
    var description by remember(node.id) { mutableStateOf(node.description) }
    var notes by remember(node.id) { mutableStateOf(node.notes) }
    var color by remember(node.id) { mutableStateOf(node.colorArgb) }
    var icon by remember(node.id) { mutableStateOf(node.icon) }
    val context = LocalContext.current
    val attachments = remember(node.id) { parseAttachments(node.attachments).toMutableStateList() }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        if (uri != null) {
            var name = "File"
            var size = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst()) {
                    if (ni >= 0) name = c.getString(ni) ?: name
                    if (si >= 0) size = c.getLong(si)
                }
            }
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            attachments.add(NodeAttachment(name, uri.toString(), mime, size))
        }
    }
    val titleOk = NodeEditing.validTitle(title)
    val colors = listOf(0, 0xFFE3F2FD.toInt(), 0xFFFFF3E0.toInt(), 0xFFE8F5E9.toInt(), 0xFFF3E5F5.toInt(), 0xFFFFEBEE.toInt())
    val colorNames = listOf("Default", "Blue", "Orange", "Green", "Purple", "Red")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit node") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()) {
                @Composable fun section(title: String) {
                    Text(title, style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                }
                section("Topic")
                OutlinedTextField(value = title, onValueChange = { title = it },
                    label = { Text("Title *") }, singleLine = true,
                    isError = titleOk == null, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))

                section("Details")
                OutlinedTextField(value = description, onValueChange = { description = it },
                    label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = notes, onValueChange = { notes = it },
                    label = { Text("Personal notes") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))

                Spacer(Modifier.height(10.dp))

                section("Appearance")
                Text("Node colour", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.forEachIndexed { index, c ->
                        FilterChip(selected = color == c, onClick = { color = c },
                            leadingIcon = {
                                Box(Modifier.size(12.dp)
                                    .background(if (c == 0) Color.LightGray else Color(c)))
                            },
                            label = { Text(colorNames[index]) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = icon, onValueChange = { icon = it.take(2) },
                    label = { Text("Icon (optional, 1 character)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))

                section("Attachments")
                TextButton(onClick = { filePicker.launch("*/*") }) { Text("Attach file") }
                if (attachments.isEmpty()) {
                    Text("No files attached", style = MaterialTheme.typography.bodySmall)
                } else {
                    attachments.forEachIndexed { index, a ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${a.name}${fileSizeLabel(a.size).let { if (it.isEmpty()) "" else " · $it" }}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(a.uri), a.mime)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(intent)
                            }) { Text("Open") }
                            TextButton(onClick = { attachments.removeAt(index) }) { Text("Remove") }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = titleOk != null, onClick = {
                onSave(node.copy(
                    title = titleOk!!, description = description, notes = notes,
                    colorArgb = color, icon = icon.trim(),
                    attachments = Gson().toJson(attachments.toList())
                ))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}


@Composable
fun DeleteNodeDialog(node: NodeEntity, allNodes: List<NodeEntity>, onDismiss: () -> Unit,
                     onDeleteSubtree: () -> Unit, onReparentChildren: () -> Unit) {
    val descendants = NodeEditing.descendantIds(allNodes, node.id).size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete node?") },
        text = {
            Column {
                Text("“${node.title}”${if (descendants > 0) " has $descendants descendant node(s)." else " has no descendants."}")
                Spacer(Modifier.height(6.dp))
                Text(
                    if (descendants > 0)
                        "Deleting this node and its descendants removes their focus sessions and review cards. " +
                            "Alternatively, move its children to its parent first and keep their history."
                    else "This node's own focus sessions and review cards will be removed.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDeleteSubtree) { Text(if (descendants > 0) "Delete $descendants + this" else "Delete") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReparentChildren) { Text("Move children up") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
