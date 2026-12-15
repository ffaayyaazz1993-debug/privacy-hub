package com.privacyhub.app.ui.settings

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.ui.repository

/**
 * Settings interface: Appearance and Sound & notifications first, then two
 * collapsible groups - Intraoperability and Interoperability. Each group
 * carries all four sections (Mind Map, Focus, Detox, Planner) with their
 * on/off switches; the group only decides which of the two independent
 * toggles a section shows (intra = self-contained, inter = talks to the
 * other sections). Focus is itself collapsible: expand it for the Single /
 * Multi Timer mode switches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val repo = repository()
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(repo) } })
    val s by vm.settings.collectAsStateWithLifecycle()

    var intraOpen by remember { mutableStateOf(true) }
    var interOpen by remember { mutableStateOf(false) }
    var intraTimerOpen by remember { mutableStateOf(false) }
    var interTimerOpen by remember { mutableStateOf(false) }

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

        // ---- Intraoperability (collapsible) ----
        CollapsibleCard(
            title = "Intraoperability",
            subtitle = "Each section keeps to itself: its own data, its own rules, no links to the other sections.",
            expanded = intraOpen,
            onHeaderClick = { intraOpen = !intraOpen }
        ) {
            ToggleBlock(
                label = "Mind Map",
                description = "Mind Map stays self-contained — maps, nodes and editing all live inside the Mind Map section. No Planner, Focus or Detox links.",
                checked = s.mindMapIntraEnabled,
                onChange = { v -> vm.update { it.copy(mindMapIntraEnabled = v) } }
            )
            ToggleBlock(
                label = "Focus",
                description = "Focus stays self-contained — the timer, your sessions and focus profiles. No Detox arming from the Focus screen.",
                checked = s.focusIntraEnabled,
                onChange = { v -> vm.update { it.copy(focusIntraEnabled = v) } },
                expandable = true,
                expanded = intraTimerOpen,
                onExpand = { intraTimerOpen = !intraTimerOpen }
            ) {
                TimerModeBlock(s, vm)
            }
            ToggleBlock(
                label = "Detox",
                description = "Detox stays self-contained — profiles, rules and schedules. No cross-section links.",
                checked = s.detoxIntraEnabled,
                onChange = { v -> vm.update { it.copy(detoxIntraEnabled = v) } }
            )
            ToggleBlock(
                label = "Planner",
                description = "Planner stays self-contained — calendar, tasks and agenda live inside Planner. No Mind Map, Focus or Detox links.",
                checked = s.plannerIntraEnabled,
                onChange = { v -> vm.update { it.copy(plannerIntraEnabled = v) } }
            )
        }

        // ---- Interoperability (collapsible) ----
        CollapsibleCard(
            title = "Interoperability",
            subtitle = "Each section works as a hub: it links out to the other sections (Focus timers arm Detox, Planner tasks attach Mind Map nodes, ...).",
            expanded = interOpen,
            onHeaderClick = { interOpen = !interOpen }
        ) {
            ToggleBlock(
                label = "Mind Map",
                description = "Mind Map works as a hub — nodes link out to Focus timers, Planner tasks and Detox profiles across sections.",
                checked = s.mindMapInterEnabled,
                onChange = { v -> vm.update { it.copy(mindMapInterEnabled = v) } }
            )
            ToggleBlock(
                label = "Focus",
                description = "Focus works as a hub — sessions can arm a Detox profile on the timer screen.",
                checked = s.focusInterEnabled,
                onChange = { v -> vm.update { it.copy(focusInterEnabled = v) } },
                expandable = true,
                expanded = interTimerOpen,
                onExpand = { interTimerOpen = !interTimerOpen }
            ) {
                TimerModeBlock(s, vm)
            }
            ToggleBlock(
                label = "Detox",
                description = "Detox arms from other sections — Focus timer links and Mind Map nodes can attach Detox profiles.",
                checked = s.detoxInterEnabled,
                onChange = { v -> vm.update { it.copy(detoxInterEnabled = v) } }
            )
            ToggleBlock(
                label = "Planner",
                description = "Planner works as a hub — adding tasks links Mind Map nodes, Focus timers and Detox shields across sections.",
                checked = s.plannerInterEnabled,
                onChange = { v -> vm.update { it.copy(plannerInterEnabled = v) } }
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** Collapsible group: header row (title + chevron) expands to [content]. */
@Composable
private fun CollapsibleCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onHeaderClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Card {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onHeaderClick),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.rotate(if (expanded) 180f else 0f))
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            }
        }
    }
}

/**
 * One section row: label + on/off switch. When [expandable], a second
 * chevron opens [extra] (the Focus timer-mode block) without touching the
 * switch.
 */
@Composable
private fun ToggleBlock(
    label: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onExpand: () -> Unit = {},
    extra: @Composable () -> Unit = {}
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onChange)
            if (expandable) {
                Spacer(Modifier.height(0.dp))
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse timer modes" else "Expand timer modes",
                    modifier = Modifier.padding(start = 4.dp).clickable(onClick = onExpand)
                        .rotate(if (expanded) 180f else 0f))
            }
        }
        if (expandable && expanded) {
            Spacer(Modifier.height(8.dp))
            extra()
        }
    }
}

/** The Focus timer-mode switches, shared by both groups. */
@Composable
private fun TimerModeBlock(s: UserSettingsEntity, vm: SettingsViewModel) {
    Column {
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

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}