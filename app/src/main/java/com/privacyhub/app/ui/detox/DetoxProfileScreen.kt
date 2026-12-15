package com.privacyhub.app.ui.detox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.detox.DetoxPollService
import com.privacyhub.app.domain.detox.DetoxSource
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.TimeZone
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Duration the picker falls back to: a 5-minute first session. */
private const val DEFAULT_DURATION_MINUTES = 5

/**
 * Inside a detox profile — the screen a created name opens into. The console
 * card mirrors the reference "Your detox": duration chip, calendar-backed
 * ends-at chip, power slider, "Apps: <profile>" scope and a green Start —
 * every element is operational.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetoxProfileScreen(profileId: Long, onBack: () -> Unit) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val profiles by repo.observeProfiles().collectAsStateWithLifecycle(emptyList())
    val profile = profiles.firstOrNull { it.id == profileId }
    val apps by repo.observeDetoxApps(profileId).collectAsStateWithLifecycle(emptyList())
    val activations by repo.observeActivations().collectAsStateWithLifecycle(emptyList())
    val activation = activations.firstOrNull { it.profileId == profileId }

    var pickerOpen by remember { mutableStateOf(false) }
            var datePickerOpen by remember { mutableStateOf(false) }
            var selectedDuration by remember { mutableStateOf(DEFAULT_DURATION_MINUTES) }
        // The duration chip persists on the profile now: the Focus profile screen reads
        // it to bound its Ascent dial, so the choice must outlive this screen. Room
        // re-emits after the write, so this only adopts values from elsewhere.
        LaunchedEffect(profileId, profile?.durationMinutes) {
            profile?.let { if (selectedDuration != it.durationMinutes) selectedDuration = it.durationMinutes }
        }
        // End timestamp chosen from the calendar chip. Kept separate from the
        // duration dropdown so touching the calendar never rewrites the picker.
        var calendarEndAt by remember { mutableStateOf<Long?>(null) }
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis())

    if (profile == null) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Text("Profile not found", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onBack) { Text("Back") }
        }
        return
    }

    val durations = listOf(
        5 to "5 min", 10 to "10 min", 15 to "15 min", 20 to "20 min",
        25 to "25 min", 30 to "30 min", 35 to "35 min", 40 to "40 min",
        45 to "45 min", 50 to "50 min", 60 to "1 hour",
        75 to "1 hour 15 min", 90 to "1 hour 30 min"
    )
    fun labelForMillis(millis: Long): String =
                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))

            val isActive = activation != null
            val startEnabled = isActive || apps.isNotEmpty()
            val endsAtMillis = when {
                isActive -> activation.endsAt
                calendarEndAt != null -> calendarEndAt!!
                else -> System.currentTimeMillis() + selectedDuration * 60_000L
            }
            val endsAtLabel = when {
                            isActive && activation.endsAt <= 0L -> "No end time"
                            // A zero-to-infinite profile never pretends to have a date.
                            !isActive && profile.isInfinite -> "No end time"
                            isActive -> labelForMillis(activation.endsAt)
                            calendarEndAt != null -> labelForMillis(calendarEndAt!!)
                            else -> labelForMillis(System.currentTimeMillis() + selectedDuration * 60_000L)
                        }

            /** Minutes the next Start will run: the calendar end wins if one was picked. */
            val effectiveMinutes = if (calendarEndAt != null)
                ((calendarEndAt!! - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(1)
            else selectedDuration

            // One shared handler for the power icon and the Start/End button, so both
            // always agree and both tear the guard down on end.
            fun endDetox() {
                val active = activation ?: return
                scope.launch {
                    repo.endManualDetox(active.id)
                    // Deterministic teardown: stop the guard process now, not on its
                    // next poll tick.
                    DetoxPollService.stop(context)
                }
            }

            fun startDetox() {
                            scope.launch {
                                // Zero to Infinity passes 0: startManualDetox stores endsAt = 0,
                                // the coordinator's "no end time" sentinel.
                                val minutes = if (profile.isInfinite) 0 else effectiveMinutes
                                repo.startManualDetox(profileId, minutes)
                                DetoxPollService.start(context)
                            }
                        }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // Top bar: back + profile name.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back",
                    modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(profile.name, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.weight(1f))
            if (profile.isDefault) {
                Text("Default", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary)
            }
        }
        Spacer(Modifier.height(10.dp))

        // ---- The "Your detox" console card (all elements operational) ----
        Card(
            modifier = Modifier.fillMaxWidth()
                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Your detox", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text("${apps.size} app(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))

                // Duration chip — picks session length.
                                // A lock raised by a focus timer runs on that timer's clock
                                // (activateForPomodoro endsAt = session plan), so the stored
                                // profile duration governs standalone runs only. While a
                                // timer-linked lock is live the chip says so and stops
                                // offering edits that would not affect the running block.
                                val timerLinked = activation != null &&
                                    activation.sourceType == DetoxSource.POMODORO.key
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ChipDropdown(
                                            value = if (timerLinked) "With timer"
                                            else durations.firstOrNull { it.first == selectedDuration }?.second
                                            ?: "$selectedDuration min",
                                        options = durations.map { it.second },
                                        onSelect = { idx ->
                                            val minutes = durations[idx].first
                                            selectedDuration = minutes
                                            // Write through to the profile so the choice survives this
                                            // screen and the Focus profile link can read it.
                                            scope.launch { repo.saveProfile(profile.copy(durationMinutes = minutes)) }
                                        },
                                        modifier = Modifier.weight(1.2f),
                                                                                enabled = !timerLinked && !profile.isInfinite
                                                                            )
                    // Ends-at chip — opens the calendar dialog (reference behaviour).
                    Box(modifier = Modifier.weight(1f)) {
                        val endsPrefix = if (isActive) "Ends at " else "Phoneless till "
                        Row(
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp))
                                .clickable { datePickerOpen = true }
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(endsPrefix + endsAtLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isActive) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1)
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp))
                        }
                    }
                                    }
                                    if (timerLinked) {
                                        Text(
                                            "Running with your focus timer — it ends when that session ends. " +
                                                "This profile's own duration applies when you start it standalone.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))

                                                    // Timer mode: which clock a run of this profile uses. INFINITE
                                                    // ("Zero to Infinity") runs until the user ends it (endsAt = 0),
                                                    // COUNTDOWN uses the duration chip above. The choice persists on
                                                    // the profile, so it survives leaving this screen.
                                                    Text("Timer mode", style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(Modifier.height(6.dp))
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        TimerModePill(
                                                            label = "Zero to Infinity",
                                                            selected = profile.isInfinite,
                                                            enabled = !timerLinked,
                                                            onClick = { scope.launch {
                                                                repo.saveProfile(profile.copy(
                                                                    timerType = DetoxProfileEntity.TIMER_TYPE_INFINITE))
                                                            } }
                                                        )
                                                        TimerModePill(
                                                            label = "Predefined time",
                                                            selected = !profile.isInfinite,
                                                            enabled = !timerLinked,
                                                            onClick = { scope.launch {
                                                                repo.saveProfile(profile.copy(
                                                                    timerType = DetoxProfileEntity.TIMER_TYPE_COUNTDOWN))
                                                            } }
                                                        )
                                                    }
                                                    Spacer(Modifier.height(14.dp))

                                                    // Power row with slider bar.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp)
                            .background(
                                if (isActive) Color(0xFF2E7D32)
                                else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .clickable(enabled = startEnabled) {
                                                            if (isActive) endDetox() else startDetox()
                                                        },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew,
                            contentDescription = if (isActive) "End detox" else "Start detox",
                            tint = if (isActive) Color.White
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier.weight(1f).height(4.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(2.dp))
                    ) {
                        if (isActive) {
                            Box(Modifier.fillMaxWidth().height(4.dp)
                                .background(Color(0xFF2E7D32), RoundedCornerShape(2.dp)))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(8.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
                }
                Spacer(Modifier.height(14.dp))

                // Scope (tap manages this profile's allowed apps) + Start.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.clickable { pickerOpen = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Apps: ${profile.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (apps.isNotEmpty()) Color(0xFF2E7D32)
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "Manage allowed apps",
                            tint = if (apps.isNotEmpty()) Color(0xFF2E7D32)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp))
                    }
                    val pad = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    Button(
                        onClick = { if (isActive) endDetox() else startDetox() },
                        enabled = startEnabled,
                        contentPadding = pad,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isActive) MaterialTheme.colorScheme.error
                                else Color(0xFF2E7D32),
                            contentColor = Color.White
                        )
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null,
                                tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(if (isActive) "End now" else "Start",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                if (!isActive && apps.isEmpty()) {
                    Text("Tap \"Apps: ${profile.name}\" above to add allowed apps — Start stays disabled until then.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Standalone Detox Lock block. It lives on every profile (new or
        // existing) but shares nothing with the console above: its own runs,
        // its own countdown, its own log.
        DetoxLockCard(profileId = profileId)
        Spacer(Modifier.height(24.dp))
    }

    if (datePickerOpen) {
        DatePickerDialog(
            onDismissRequest = { datePickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerOpen = false
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        // The picker returns UTC midnight — convert to a local
                        // calendar day, then use 23:59 of that day as the end.
                        val utc = Calendar.getInstance().apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                            timeInMillis = millis
                        }
                        val y = utc.get(Calendar.YEAR)
                        val m = utc.get(Calendar.MONTH)
                        val d = utc.get(Calendar.DAY_OF_MONTH)
                        val end = Calendar.getInstance().apply {
                            set(y, m, d, 23, 59, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        // Store the chosen end only; never rewrite the duration dropdown with the
                                                // derived minute count, which is what surfaced values
                                                // like "674 min".
                                                calendarEndAt = end.timeInMillis
                                                selectedDuration = DEFAULT_DURATION_MINUTES
                                            }
                }) { Text("OK", style = MaterialTheme.typography.labelMedium) }
            },
            dismissButton = {
                TextButton(onClick = { datePickerOpen = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelMedium)
                }
            }
        ) { DatePicker(state = dateState) }
    }

    if (pickerOpen) {
        AppPickerDialog(profileId = profileId, onDismiss = { pickerOpen = false },
            onAdd = { pkg, label -> scope.launch { repo.addBlockedApp(profileId, pkg, label) } },
            onRemove = { pkg -> scope.launch { repo.removeBlockedApp(profileId, pkg) } })
    }
}

/** Small outline chip for the two timer modes; the selected one is filled. */
@Composable
private fun TimerModePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

/** Compact dropdown chip: "<value> ⌄" that opens an option menu. */
@Composable
private fun ChipDropdown(
    value: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.ExpandMore,
    enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                .clickable(enabled = enabled) { open = true }
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(value, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Icon(icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { idx, opt ->
                DropdownMenuItem(
                    text = { Text(opt, style = MaterialTheme.typography.labelMedium) },
                    onClick = { open = false; onSelect(idx) }
                )
            }
        }
    }
}
