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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.ui.repository

/**
 * Settings interface: Appearance and Sound & notifications first, then the
 * four sections (Mind Map, Focus, Detox, Planner) split across two tabs -
 * Intraoperability and Interoperability. Each tab carries all four
 * sections; the tab only decides which of the two independent toggles a
 * section shows (intra = self-contained, inter = talks to the other
 * sections).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val repo = repository()
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(repo) } })
    val s by vm.settings.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
        val intra = tab == 0

        // Pinned structure: title + Appearance + Sound stay fixed, the tab row
            // stays visible, and only the four section cards scroll. The tab row must
            // never scroll away - while reading a long card the user needs to switch
            // tabs without hunting for the tabs.
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))

                Card { Column(Modifier.padding(16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (value, label) ->
                            FilterChip(selected = s.theme == value, onClick = { vm.update { it.copy(theme = value) } }, label = { Text(label) })
                        }
                    }
                } }
                Spacer(Modifier.height(12.dp))

                Card { Column(Modifier.padding(16.dp)) {
                    Text("Sound & notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SwitchRow("Sound", s.soundEnabled) { v -> vm.update { it.copy(soundEnabled = v) } }
                    SwitchRow("Session notifications", s.notificationEnabled) { v -> vm.update { it.copy(notificationEnabled = v) } }
                } }
                Spacer(Modifier.height(12.dp))

        // ---- Intraoperability / Interoperability ----
        TabRow(selectedTabIndex = tab, modifier = Modifier.fillMaxWidth()) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Intraoperability") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Interoperability") })
        }
        Text(
            if (intra) "Each section keeps to itself: its own data, its own rules, no links to the other sections."
            else "Each section works as a hub: it links out to the other sections (Focus timers arm Detox, Planner tasks attach Mind Map nodes, ...).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    // The four sections scroll under the pinned tabs.
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                    SectionCard(
            title = "Mind Map",
            checked = if (intra) s.mindMapIntraEnabled else s.mindMapInterEnabled,
            onToggle = { v -> vm.update { it.copy(
                mindMapIntraEnabled = if (intra) v else it.mindMapIntraEnabled,
                mindMapInterEnabled = if (!intra) v else it.mindMapInterEnabled) } },
            toggleLabel = if (intra) "Intra-operability" else "Inter-operability",
            toggleDescription = if (intra)
                "Mind Map stays self-contained — maps, nodes and editing all live inside the Mind Map section. No Planner, Focus or Detox links."
            else
                "Mind Map works as a hub — nodes link out to Focus timers, Planner tasks and Detox profiles across sections."
        )

        SectionCard(
            title = "Focus",
            checked = if (intra) s.focusIntraEnabled else s.focusInterEnabled,
            onToggle = { v -> vm.update { it.copy(
                focusIntraEnabled = if (intra) v else it.focusIntraEnabled,
                focusInterEnabled = if (!intra) v else it.focusInterEnabled) } },
            toggleLabel = if (intra) "Intra-operability" else "Inter-operability",
            toggleDescription = if (intra)
                "Focus stays self-contained — the timer, your sessions and focus profiles. No Detox arming from the Focus screen."
            else
                "Focus works as a hub — sessions can arm a Detox profile on the timer screen.",
            extra = {
                Column {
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
                }
            }
        )

        SectionCard(
            title = "Detox",
            checked = if (intra) s.detoxIntraEnabled else s.detoxInterEnabled,
            onToggle = { v -> vm.update { it.copy(
                detoxIntraEnabled = if (intra) v else it.detoxIntraEnabled,
                detoxInterEnabled = if (!intra) v else it.detoxInterEnabled) } },
            toggleLabel = if (intra) "Intra-operability" else "Inter-operability",
            toggleDescription = if (intra)
                "Detox stays self-contained — profiles, rules and schedules. No cross-section links."
            else
                "Detox arms from other sections — Focus timer links and Mind Map nodes can attach Detox profiles."
        )

        SectionCard(
            title = "Planner",
            checked = if (intra) s.plannerIntraEnabled else s.plannerInterEnabled,
            onToggle = { v -> vm.update { it.copy(
                plannerIntraEnabled = if (intra) v else it.plannerIntraEnabled,
                plannerInterEnabled = if (!intra) v else it.plannerInterEnabled) } },
            toggleLabel = if (intra) "Intra-operability" else "Inter-operability",
            toggleDescription = if (intra)
                "Planner stays self-contained — calendar, tasks and agenda live inside Planner. No Mind Map, Focus or Detox links."
            else
                "Planner works as a hub — adding tasks links Mind Map nodes, Focus timers and Detox shields across sections."
                        )

                        Spacer(Modifier.height(16.dp))
                        }
                    }
                }

/** One section card inside a tab: title, the tab's toggle and its description. */
@Composable
private fun SectionCard(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    toggleLabel: String,
    toggleDescription: String,
    extra: @Composable () -> Unit = {}
) {
    Card { Column(Modifier.padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Controls how much $title talks to the rest of FocusMap. Independent toggles; both can be on or off together.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        SwitchRow(toggleLabel, checked, onToggle)
        Text(toggleDescription,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        extra()
    } }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}