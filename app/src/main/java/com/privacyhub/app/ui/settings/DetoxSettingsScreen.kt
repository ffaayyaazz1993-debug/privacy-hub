package com.privacyhub.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.ui.detox.AppPickerDialog
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch

/**
 * Detox settings, reached from the Settings tab. Two tabs: Apps manages the
 * global restricted-app list (enforced on top of every profile while a detox
 * session is live), Web manages website rules.
 */
@Composable
fun DetoxSettingsScreen(onBack: () -> Unit) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    val globalApps by repo.observeGlobalApps().collectAsStateWithLifecycle(emptyList())
    val webRules by repo.observeWebRules().collectAsStateWithLifecycle(emptyList())
    var pickerOpen by remember { mutableStateOf(false) }
    var newHost by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Back to settings",
                    modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text("Detox settings",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Apps") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Web") })
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> Column {
                Text("Restricted apps",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Blocked whenever any detox session is live — on top of what each detox " +
                    "profile restricts. ${globalApps.size} app(s).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { pickerOpen = true }) { Text("Add apps") }
                Spacer(Modifier.height(10.dp))
                if (globalApps.isEmpty()) {
                    Text("No app is blocked globally yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    globalApps.forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label.ifBlank { app.packageName },
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                scope.launch { repo.removeGlobalApp(app.packageName) }
                            }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            else -> Column {
                Text("Websites",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Website rules are saved on this device and listed here. The guard blocks " +
                    "apps while detox is live; blocking sites inside browsers is not enforced " +
                    "yet — this list is the reference for that pass.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newHost,
                        onValueChange = { newHost = it },
                        label = { Text("Site (example.com)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = newHost.isNotBlank(),
                        onClick = {
                            val host = newHost.trim()
                            if (host.isNotBlank()) {
                                scope.launch { repo.addWebRule(host, host) }
                                newHost = ""
                            }
                        }
                    ) { Text("Add") }
                }
                Spacer(Modifier.height(10.dp))
                if (webRules.isEmpty()) {
                    Text("No website rule yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    webRules.forEach { rule ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(rule.host, modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { on ->
                                    scope.launch { repo.setWebRuleEnabled(rule.id, on) }
                                }
                            )
                            TextButton(onClick = {
                                scope.launch { repo.deleteWebRule(rule.id) }
                            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        AppPickerDialog(
            profileId = 0L,
            onDismiss = { pickerOpen = false },
            onAdd = { pkg, label -> scope.launch { repo.addGlobalApp(pkg, label) } },
            onRemove = { pkg -> scope.launch { repo.removeGlobalApp(pkg) } },
            global = true
        )
    }
}