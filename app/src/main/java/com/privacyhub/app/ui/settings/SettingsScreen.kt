package com.privacyhub.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.privacyhub.app.ui.repository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onGoDetoxSettings: () -> Unit) {
    val repo = repository()
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(repo) } })
    val s by vm.settings.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Card { Column(Modifier.padding(16.dp)) {
            Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                    FilterChip(selected = s.theme == value, onClick = { vm.update { it.copy(theme = value) } }, label = { Text(label) })
                }
            }
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Sound & notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            SwitchRow("Sound", s.soundEnabled) { v -> vm.update { it.copy(soundEnabled = v) } }
            SwitchRow("Session notifications", s.notificationEnabled) { v -> vm.update { it.copy(notificationEnabled = v) } }
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Mind Map", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Controls how much Mind Map talks to the rest of FocusMap. Independent toggles; both can be on or off together.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Intra-operability", s.mindMapIntraEnabled) { v -> vm.update { it.copy(mindMapIntraEnabled = v) } }
            Text("Mind Map stays self-contained — maps, nodes and editing all live inside the Mind Map section. No Planner, Focus or Detox links.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Inter-operability", s.mindMapInterEnabled) { v -> vm.update { it.copy(mindMapInterEnabled = v) } }
            Text("Mind Map works as a hub — nodes link out to Focus timers, Planner tasks and Detox profiles across sections.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Focus", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Controls how much Focus talks to the rest of FocusMap. Independent toggles; both can be on or off together.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Intra-operability", s.focusIntraEnabled) { v -> vm.update { it.copy(focusIntraEnabled = v) } }
            Text("Focus stays self-contained — the timer, your sessions and focus profiles. No Detox arming from the Focus screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Inter-operability", s.focusInterEnabled) { v -> vm.update { it.copy(focusInterEnabled = v) } }
            Text("Focus works as a hub — sessions can arm a Detox profile on the timer screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text("Timer mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            SwitchRow("Single Timer", s.focusSingleTimerEnabled) { v ->
                vm.update { it.copy(focusSingleTimerEnabled = v, focusMultiTimerEnabled = !v) } }
            Text("Only one timer runs at a time (focus or break). Starting another is blocked until you stop the running one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Multi Timer", s.focusMultiTimerEnabled) { v ->
                vm.update { it.copy(focusMultiTimerEnabled = v, focusSingleTimerEnabled = !v) } }
            Text("Run several timers side by side, each on its own profile (default). Turning one mode ON turns the other OFF.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Detox", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Controls how much Detox talks to the rest of FocusMap. Independent toggles; both can be on or off together.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Intra-operability", s.detoxIntraEnabled) { v -> vm.update { it.copy(detoxIntraEnabled = v) } }
            Text("Detox stays self-contained — profiles, rules and schedules. No cross-section links.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Inter-operability", s.detoxInterEnabled) { v -> vm.update { it.copy(detoxInterEnabled = v) } }
            Text("Detox arms from other sections — Focus timer links and Mind Map nodes can attach Detox profiles.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Planner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Controls how much Planner talks to the rest of FocusMap. Independent toggles; both can be on or off together.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Intra-operability", s.plannerIntraEnabled) { v -> vm.update { it.copy(plannerIntraEnabled = v) } }
            Text("Planner stays self-contained — calendar, tasks and agenda live inside Planner. No Mind Map, Focus or Detox links.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SwitchRow("Inter-operability", s.plannerInterEnabled) { v -> vm.update { it.copy(plannerInterEnabled = v) } }
            Text("Planner works as a hub — adding tasks links Mind Map nodes, Focus timers and Detox shields across sections.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }

        Card { Column(Modifier.padding(16.dp)) {
            Text("Detox settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Global detox rules: which apps are blocked during any detox session, and website rules.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onGoDetoxSettings, modifier = Modifier.fillMaxWidth()) { Text("Open detox settings") }
        } }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
