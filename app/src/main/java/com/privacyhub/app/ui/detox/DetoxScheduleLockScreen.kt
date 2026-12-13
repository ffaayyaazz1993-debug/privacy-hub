package com.privacyhub.app.ui.detox

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.data.db.DetoxScheduleEntity
import com.privacyhub.app.detox.DetoxScheduler
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val SCHEDULE_DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val SCHEDULE_PROTECTED_PACKAGES = setOf("com.android.settings", "com.android.systemui")

private fun scheduleLaunchableApps(context: Context): List<Triple<String, String, Drawable>> {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcherIntent, 0).mapNotNull { result ->
        val packageName = result.activityInfo.packageName
        if (packageName == context.packageName ||
            packageName in SCHEDULE_PROTECTED_PACKAGES ||
            packageName.contains("launcher", ignoreCase = true) ||
            packageName.contains("systemui", ignoreCase = true)
        ) null else Triple(packageName, result.loadLabel(pm).toString(), result.loadIcon(pm))
    }.distinctBy { it.first }.sortedBy { it.second.lowercase(Locale.getDefault()) }
}

private fun scheduleTimeLabel(minutes: Int): String {
    val hour = (minutes / 60) % 24
    val minute = minutes % 60
    val suffix = if (hour < 12) "AM" else "PM"
    val displayHour = when (val h = hour % 12) { 0 -> 12; else -> h }
    return "%d:%02d %s".format(Locale.getDefault(), displayHour, minute, suffix)
}

private fun parseWeekdays(value: String): Set<Int> =
    value.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..6 }.toSet()

@Composable
fun DetoxScheduleLockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = repository()
    val scope = rememberCoroutineScope()
    val schedules by repo.observeSchedules().collectAsState(initial = emptyList())
    val installedApps = remember(context) { scheduleLaunchableApps(context) }

    var selectedTab by remember { mutableStateOf(0) }
    var currentProfile by remember { mutableStateOf<DetoxProfileEntity?>(null) }
    var selectedApps by remember { mutableStateOf(setOf<Pair<String, String>>()) }
    var loadingProfile by remember { mutableStateOf(true) }

    var showEditor by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<DetoxScheduleEntity?>(null) }
    var scheduleName by remember { mutableStateOf("") }
    var startMinute by remember { mutableStateOf(18 * 60) }
    var endMinute by remember { mutableStateOf(19 * 60) }
    var repeatDays by remember { mutableStateOf((0..6).toSet()) }
    var saving by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTab) {
        loadingProfile = true
        val loaded = withContext(Dispatchers.IO) {
            val profile = repo.getProfileForScheduleLock(selectedTab)
            val apps = repo.observeDetoxApps(profile.id).first().map { it.packageName to it.label }.toSet()
            profile to apps
        }
        currentProfile = loaded.first
        selectedApps = loaded.second
        loadingProfile = false
    }

    val visibleSchedules = schedules.filter { it.profileId == currentProfile?.id }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .padding(bottom = 88.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Schedule Lock",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 52.dp)
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart).size(42.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        }
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScheduleTabButton("Phone Lock", selectedTab == 0, Modifier.weight(1f)) { selectedTab = 0 }
            ScheduleTabButton("App Lock", selectedTab == 1, Modifier.weight(1f)) { selectedTab = 1 }
        }
        Spacer(Modifier.height(16.dp))

        Text(
            "Schedule Profile",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))

        if (loadingProfile) {
            Text("Loading schedules…", style = MaterialTheme.typography.bodyMedium)
        } else {
            if (selectedTab == 1) {
                Card(modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Apps protected by App Lock", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (selectedApps.isEmpty()) "Choose apps when creating a schedule."
                            else selectedApps.joinToString { it.second },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else {
                Text("Phone Lock protects the launchable apps on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
            }

            if (visibleSchedules.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No schedules yet", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        val lockType = if (selectedTab == 0) "Phone Lock" else "App Lock"
                        Text("Tap + to create a " + lockType + " schedule.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                visibleSchedules.forEach { schedule ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                editingSchedule = schedule
                                scheduleName = schedule.name
                                startMinute = schedule.startMinute
                                endMinute = schedule.endMinute
                                repeatDays = parseWeekdays(schedule.weekdays)
                                formError = null
                                showEditor = true
                            }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(schedule.name, fontWeight = FontWeight.SemiBold)
                                Text(scheduleTimeLabel(schedule.startMinute) + " – " + scheduleTimeLabel(schedule.endMinute),
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(parseWeekdays(schedule.weekdays).sorted().joinToString(" • ") { SCHEDULE_DAYS[it] },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                editingSchedule = schedule
                                scheduleName = schedule.name
                                startMinute = schedule.startMinute
                                endMinute = schedule.endMinute
                                repeatDays = parseWeekdays(schedule.weekdays)
                                formError = null
                                showEditor = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit " + schedule.name)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { repo.deleteSchedule(schedule.id) }
                                    DetoxScheduler.cancelSchedule(context, schedule.id)
                                    DetoxScheduler.scheduleAll(context)
                                }
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete " + schedule.name,
                                    tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    FloatingActionButton(
        onClick = {
            editingSchedule = null
            scheduleName = ""
            startMinute = 18 * 60
            endMinute = 19 * 60
            repeatDays = (0..6).toSet()
            formError = null
            showEditor = true
        },
        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
    ) {
        Icon(Icons.Rounded.Add, contentDescription = "Create schedule lock profile")
    }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { if (!saving) showEditor = false },
            title = { Text(if (editingSchedule == null) "New Schedule" else "Edit Schedule") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = scheduleName, onValueChange = { scheduleName = it; formError = null },
                        label = { Text("Schedule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (selectedTab == 1) {
                        OutlinedButton(onClick = { showAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Choose Apps (" + selectedApps.size + ")")
                        }
                    }
                    Text("Start Time", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(context, { _, hour, minute -> startMinute = hour * 60 + minute },
                                startMinute / 60, startMinute % 60, false).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(scheduleTimeLabel(startMinute)) }
                    Text("End Time", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(context, { _, hour, minute -> endMinute = hour * 60 + minute },
                                endMinute / 60, endMinute % 60, false).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(scheduleTimeLabel(endMinute)) }
                    Text("Repeat", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SCHEDULE_DAYS.forEachIndexed { index, day ->
                            FilterChip(
                                selected = index in repeatDays,
                                onClick = { repeatDays = if (index in repeatDays) repeatDays - index else repeatDays + index },
                                label = { Text(day) }
                            )
                        }
                    }
                    formError?.let { Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = !saving, onClick = {
                    val profile = currentProfile
                    when {
                        scheduleName.isBlank() -> formError = "Enter a schedule name."
                        repeatDays.isEmpty() -> formError = "Select at least one repeat day."
                        startMinute == endMinute -> formError = "Start Time and End Time cannot be the same."
                        profile == null -> formError = "Profile is still loading."
                        selectedTab == 1 && selectedApps.isEmpty() -> formError = "Choose at least one app for App Lock."
                        else -> {
                            saving = true
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        val targets = if (selectedTab == 0) installedApps.map { it.first to it.second }
                                            else selectedApps.toList()
                                        repo.clearProfileApps(profile.id)
                                        targets.forEach { (pkg, label) -> repo.addBlockedApp(profile.id, pkg, label) }
                                        val updated = (editingSchedule ?: DetoxScheduleEntity(
                                            name = scheduleName.trim(), profileId = profile.id
                                        )).copy(
                                            name = scheduleName.trim(),
                                            profileId = profile.id,
                                            startMinute = startMinute,
                                            endMinute = endMinute,
                                            weekdays = repeatDays.sorted().joinToString(","),
                                            enabled = true
                                        )
                                        repo.saveSchedule(updated)
                                    }
                                    DetoxScheduler.scheduleAll(context)
                                    showEditor = false
                                    editingSchedule = null
                                } catch (error: Exception) {
                                    formError = error.message ?: "Could not save schedule."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }
                }) { Text(if (saving) "Saving…" else "Save Schedule") }
            },
            dismissButton = { TextButton(onClick = { if (!saving) showEditor = false }) { Text("Cancel") } }
        )
    }

    if (showAppPicker) {
        ScheduleAppPickerDialog(apps = installedApps, initiallySelected = selectedApps, onDismiss = { result ->
            selectedApps = result
            showAppPicker = false
        })
    }
}

@Composable
private fun ScheduleTabButton(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = if (selected) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
    ) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ScheduleAppPickerDialog(
    apps: List<Triple<String, String, Drawable>>,
    initiallySelected: Set<Pair<String, String>>,
    onDismiss: (Set<Pair<String, String>>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedPackages by remember { mutableStateOf(initiallySelected.map { it.first }.toSet()) }
    val filtered = apps.filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }

    AlertDialog(
        onDismissRequest = { onDismiss(apps.filter { it.first in selectedPackages }.map { it.first to it.second }.toSet()) },
        title = { Text("Choose apps to lock (" + selectedPackages.size + ")") },
        text = {
            Column {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search apps") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(filtered, key = { it.first }) { (pkg, label, icon) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedPackages = if (pkg in selectedPackages) selectedPackages - pkg else selectedPackages + pkg
                            }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(bitmap = remember(pkg) { icon.toBitmap(48, 48).asImageBitmap() },
                                contentDescription = null, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(label, modifier = Modifier.weight(1f), maxLines = 1)
                            Checkbox(checked = pkg in selectedPackages, onCheckedChange = {
                                selectedPackages = if (pkg in selectedPackages) selectedPackages - pkg else selectedPackages + pkg
                            })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss(apps.filter { it.first in selectedPackages }.map { it.first to it.second }.toSet())
            }) { Text("Done") }
        }
    )
}
