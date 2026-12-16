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
import androidx.compose.runtime.LaunchedEffect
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
 * carries all four sections (order: Planner, Mind Map, Focus, Detox) with
 * their on/off switches.
 *
 * Intraoperability is mutually exclusive: one section ON turns the other
 * three OFF, and while any intra section is ON the other sections' switches
 * are disabled. The same applies between the groups - an ON intra section
 * locks the whole Interoperability group (its switches and the Focus timer
 * expander), and turning any inter section ON clears the intra flags.
 *
 * Focus is itself collapsible: expand it for the Single / Multi Timer mode
 * switches.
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

    val plannerIntra = s.plannerIntraEnabled
    val mindMapIntra = s.mindMapIntraEnabled
    val focusIntra = s.focusIntraEnabled
    val detoxIntra = s.detoxIntraEnabled
    val intraCount = listOf(plannerIntra, mindMapIntra, focusIntra, detoxIntra).count { it }
    val anyInter = s.plannerInterEnabled || s.mindMapInterEnabled || s.focusInterEnabled || s.detoxInterEnabled

    // Legacy rows (independent toggles) can violate the rules: normalise once
    // on load. Inter wins the cross-group rule, so intra clears first; within
    // intra keep the first section in the new order (Planner, Mind Map,
    // Focus, Detox) and clear the rest.
    LaunchedEffect(plannerIntra, mindMapIntra, focusIntra, detoxIntra,
                    s.plannerInterEnabled, s.mindMapInterEnabled, s.focusInterEnabled, s.detoxInterEnabled) {
        when {
            anyInter && intraCount > 0 -> vm.update { it.copy(
                plannerIntraEnabled = false, mindMapIntraEnabled = false,
                focusIntraEnabled = false, detoxIntraEnabled = false) }
            intraCount > 1 -> vm.update { it.copy(
                mindMapIntraEnabled = !it.plannerIntraEnabled && it.mindMapIntraEnabled,
                focusIntraEnabled = !it.plannerIntraEnabled && !it.mindMapIntraEnabled && it.focusIntraEnabled,
                detoxIntraEnabled = !it.plannerIntraEnabled && !it.mindMapIntraEnabled &&
                    !it.focusIntraEnabled && it.detoxIntraEnabled) }
        }
    }

    /** One intra section ON: the other three OFF, and the inter group clears. */
    fun setIntraSection(section: String, on: Boolean) {
        vm.update { cur ->
            if (!on) {
                when (section) {
                    "planner" -> cur.copy(plannerIntraEnabled = false)
                    "mindmap" -> cur.copy(mindMapIntraEnabled = false)
                    "focus" -> cur.copy(focusIntraEnabled = false)
                    else -> cur.copy(detoxIntraEnabled = false)
                }
            } else cur.copy(
                plannerIntraEnabled = section == "planner",
                mindMapIntraEnabled = section == "mindmap",
                focusIntraEnabled = section == "focus",
                detoxIntraEnabled = section == "detox",
                // INTRA on means INTER cannot stay on.
                plannerInterEnabled = false, mindMapInterEnabled = false,
                focusInterEnabled = false, detoxInterEnabled = false)
        }
    }

    /** One inter section ON: the intra group must clear. */
    fun setInterSection(section: String, on: Boolean) {
        vm.update { cur ->
            val clearedIntra = if (on) cur.copy(
                plannerIntraEnabled = false, mindMapIntraEnabled = false,
                focusIntraEnabled = false, detoxIntraEnabled = false) else cur
            when (section) {
                "planner" -> clearedIntra.copy(plannerInterEnabled = on)
                "mindmap" -> clearedIntra.copy(mindMapInterEnabled = on)
                "focus" -> clearedIntra.copy(focusInterEnabled = on)
                else -> clearedIntra.copy(detoxInterEnabled = on)
            }
        }
    }

    // Group locks: a live intra section disables every inter control and
    // vice versa.
    val intraLocked = anyInter
    val interLocked = intraCount > 0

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

        // ---- Intraoperability (collapsible, order: Planner, Mind Map, Focus, Detox) ----
        CollapsibleCard(
            title = "Intraoperability",
            subtitle = "Each section keeps to itself: its own data, its own rules, no links to the other sections. One section can be on at a time.",
            expanded = intraOpen,
            onHeaderClick = { intraOpen = !intraOpen },
            lockedHint = if (intraLocked) "Interoperability is active - turn it off there to switch intra sections." else null
        ) {
            ToggleBlock(
                label = "Planner",
                description = "Planner stays self-contained — calendar, tasks and agenda live inside Planner. No Mind Map, Focus or Detox links.",
                checked = s.plannerIntraEnabled,
                                enabled = !intraLocked && (s.plannerIntraEnabled || !(mindMapIntra || focusIntra || detoxIntra)),
                                onChange = { v -> setIntraSection("planner", v) }
            )
            ToggleBlock(
                label = "Mind Map",
                description = "Mind Map stays self-contained — maps, nodes and editing all live inside the Mind Map section. No Planner, Focus or Detox links.",
                checked = s.mindMapIntraEnabled,
                                enabled = !intraLocked && (s.mindMapIntraEnabled || !(plannerIntra || focusIntra || detoxIntra)),
                                onChange = { v -> setIntraSection("mindmap", v) }
            )
            ToggleBlock(
                label = "Focus",
                description = "Focus stays self-contained — the timer, your sessions and focus profiles. No Detox arming from the Focus screen.",
                checked = s.focusIntraEnabled,
                                enabled = !intraLocked && (s.focusIntraEnabled || !(plannerIntra || mindMapIntra || detoxIntra)),
                                onChange = { v -> setIntraSection("focus", v) },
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
                                enabled = !intraLocked && (s.detoxIntraEnabled || !(plannerIntra || mindMapIntra || focusIntra)),
                                onChange = { v -> setIntraSection("detox", v) }
            )
        }

        // ---- Interoperability (collapsible) ----
        CollapsibleCard(
            title = "Interoperability",
            subtitle = "Each section works as a hub: it links out to the other sections (Focus timers arm Detox, Planner tasks attach Mind Map nodes, ...).",
            expanded = interOpen,
            onHeaderClick = { interOpen = !interOpen },
            lockedHint = if (interLocked) "Intraoperability is active - turn that section off to switch inter sections." else null
        ) {
            ToggleBlock(
                label = "Planner",
                description = "Planner works as a hub — adding tasks links Mind Map nodes, Focus timers and Detox shields across sections.",
                checked = s.plannerInterEnabled,
                enabled = !interLocked,
                onChange = { v -> setInterSection("planner", v) }
            )
            ToggleBlock(
                label = "Mind Map",
                description = "Mind Map works as a hub — nodes link out to Focus timers, Planner tasks and Detox profiles across sections.",
                checked = s.mindMapInterEnabled,
                enabled = !interLocked,
                onChange = { v -> setInterSection("mindmap", v) }
            )
            ToggleBlock(
                label = "Focus",
                description = "Focus works as a hub — sessions can arm a Detox profile on the timer screen.",
                checked = s.focusInterEnabled,
                enabled = !interLocked,
                onChange = { v -> setInterSection("focus", v) },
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
                enabled = !interLocked,
                onChange = { v -> setInterSection("detox", v) }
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
    lockedHint: String? = null,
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
            if (lockedHint != null) {
                Text(lockedHint, style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error)
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            }
        }
    }
}

/**
 * One section row: label + on/off switch. [enabled] false grays the row out
 * (a rule from another section owns the state). When [expandable], a second
 * chevron opens [extra] (the Focus timer-mode block) without touching the
 * switch.
 */
@Composable
private fun ToggleBlock(
    label: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    expandable: Boolean = false,
    expanded: Boolean = false,
    onExpand: () -> Unit = {},
    extra: @Composable () -> Unit = {}
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
            if (expandable) {
                Spacer(Modifier.height(0.dp))
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse timer modes" else "Expand timer modes",
                    modifier = Modifier.padding(start = 4.dp)
                        .clickable(enabled = enabled, onClick = onExpand)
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