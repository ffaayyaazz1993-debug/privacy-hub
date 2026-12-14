package com.privacyhub.app.ui.detox

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.detox.DetoxPollService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAB_PHONE = "Phone Lock"
private const val TAB_APP = "App Lock"
private const val TAB_SCHEDULE = "Schedule Lock"
private const val TAB_DUMB = "Dumb Phone"

private const val PHONE_PROFILE = "Phone Lock"
private const val APP_PROFILE = "App Lock"

private val PROTECTED_PKGS = setOf("com.android.settings", "com.android.systemui")

private const val WHEEL_ROW_DP = 56

private fun isDetoxAccessibilityEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getInt(
        context.contentResolver,
        Settings.Secure.ACCESSIBILITY_ENABLED,
        0
    ) == 1
    if (!enabled) return false
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ).orEmpty()
    val expected = ComponentName(context, com.privacyhub.app.detox.DetoxGuardService::class.java)
        .flattenToString()
    return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
}

private fun launchableApps(context: Context): List<Triple<String, String, Drawable>> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            if (pkg == context.packageName || pkg in PROTECTED_PKGS ||
                pkg.contains("launcher") || pkg.contains("systemui")
            ) null
            else Triple(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm))
        }
        .sortedBy { it.second.lowercase() }
}

private fun timeLabel(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetoxIntraLockScreen() {
    val repo = repository()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(TAB_PHONE) }
    var hours by remember { mutableStateOf(0) }
    var minutes by remember { mutableStateOf(0) }
    var chosenApps by remember { mutableStateOf(setOf<Pair<String, String>>()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var lockEndsAt by remember { mutableStateOf<Long?>(null) }
    var starting by remember { mutableStateOf(false) }
    var fabMenuOpen by remember { mutableStateOf(false) }

    val totalMinutes = hours * 60 + minutes
    val canLock = totalMinutes > 0 && (selectedTab == TAB_PHONE || chosenApps.isNotEmpty())
    val showScheduleLock = selectedTab == TAB_SCHEDULE

    if (showScheduleLock) {
        DetoxScheduleLockScreen(onBack = { selectedTab = TAB_PHONE })
    } else if (selectedTab == TAB_DUMB) {
        DumbPhoneScreen(onBack = { selectedTab = TAB_PHONE })
    } else {
        Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(72.dp))
            Text(
                if (showScheduleLock) "Schedule Lock" else "Lock Now",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            TabRow(selectedTabIndex = if (selectedTab == TAB_APP) 1 else 0) {
                Tab(selected = selectedTab == TAB_PHONE, onClick = { selectedTab = TAB_PHONE }) {
                    Text(TAB_PHONE)
                }
                Tab(selected = selectedTab == TAB_APP, onClick = { selectedTab = TAB_APP }) {
                    Text(TAB_APP)
                }
            }
            Spacer(Modifier.height(28.dp))

            if (selectedTab == TAB_SCHEDULE) {
                Text("Schedule Lock feature coming soon", style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Top) {
                    NumberWheel(range = 24, label = "Hours", onValueChange = { hours = it })
                    NumberWheel(range = 60, label = "Minutes", onValueChange = { minutes = it })
                }
                Spacer(Modifier.height(28.dp))

                if (selectedTab == TAB_APP) {
                    TextButton(onClick = { pickerOpen = true }) {
                        Text(if (chosenApps.isEmpty()) "Choose apps" else "${chosenApps.size} apps chosen",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Text("Whole phone will be locked", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                lockEndsAt?.let { ends ->
                    Spacer(Modifier.height(16.dp))
                    Text("Lock running — ends at ${timeLabel(ends)}", style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }

                Spacer(Modifier.height(24.dp))
                Button(onClick = {
                    if (starting) return@Button
                    if (!isDetoxAccessibilityEnabled(context)) {
                        Toast.makeText(
                            context,
                            "Enable FocusMap Digital Detox in Accessibility settings to block apps.",
                            Toast.LENGTH_LONG
                        ).show()
                        try {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Could not open Accessibility settings.", Toast.LENGTH_LONG).show()
                        }
                        return@Button
                    }
                    starting = true
                    val phone = selectedTab == TAB_PHONE
                    val picked = chosenApps
                    scope.launch {
                        try {
                            val endsAt = withContext(Dispatchers.IO) {
                                val targets = if (phone) launchableApps(context).map { it.first to it.second }
                                else picked.toList()
                                val profileName = if (phone) PHONE_PROFILE else APP_PROFILE
                                val existing = repo.profilesByName(profileName).firstOrNull()
                                val profileId = if (existing != null) {
                                    repo.saveProfile(existing.copy(durationMinutes = totalMinutes))
                                    existing.id
                                } else {
                                    repo.saveProfile(DetoxProfileEntity(name = profileName, durationMinutes = totalMinutes))
                                        .let { 0L }
                                    repo.profilesByName(profileName).firstOrNull()?.id ?: 0L
                                }
                                repo.clearProfileApps(profileId)
                                targets.forEach { (pkg, label) -> repo.addBlockedApp(profileId, pkg, label) }
                                repo.startLockNowDetox(profileId, totalMinutes).endsAt
                            }
                            lockEndsAt = endsAt
                            // Manual Lock Now must explicitly start the foreground
                            // guard; without it the activation is stored but no app
                            // enforcement runs until another feature starts the poller.
                            DetoxPollService.start(context)
                            Toast.makeText(
                                context,
                                if (endsAt != null) "Detox lock activated" else "Detox lock started",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                "Could not start Detox lock: ${e.message ?: "Please try again"}",
                                Toast.LENGTH_LONG
                            ).show()
                        } finally {
                            starting = false
                        }
                    }
                }, enabled = canLock, modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) {
                    Text(if (showScheduleLock) "Schedule Lock" else "Lock Now",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.height(48.dp))
            }
        }

        // Keep the popup anchored to the FAB so it opens beside the plus button,
        // not at the top-left of the available window.
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp)
        ) {
            FloatingActionButton(
                onClick = { fabMenuOpen = true },
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add schedule", modifier = Modifier.size(20.dp))
            }
            DropdownMenu(
                expanded = fabMenuOpen,
                onDismissRequest = { fabMenuOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Scheduler", style = MaterialTheme.typography.labelMedium) },
                    onClick = { fabMenuOpen = false; selectedTab = TAB_SCHEDULE }
                )
                DropdownMenuItem(
                    text = { Text("Dumb Phone", style = MaterialTheme.typography.labelMedium) },
                    onClick = { fabMenuOpen = false; selectedTab = TAB_DUMB }
                )
            }
        }

    }
    }

    if (pickerOpen) {
        AppLockPickerDialog(
            initiallySelected = chosenApps,
            onDismiss = { picked -> chosenApps = picked; pickerOpen = false }
        )
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) { Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 10.dp)
        ) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun NumberWheel(range: Int, label: String, onValueChange: (Int) -> Unit) {
    // Keep the pager effectively infinite and start on a page divisible by
    // lcm(24, 60) so both wheels display 00 initially and can wrap in either
    // scroll direction without reaching an edge during normal use.
    val initialPage = (Int.MAX_VALUE / 2 / 120) * 120
    val state = rememberPagerState(initialPage = initialPage) { Int.MAX_VALUE }
    LaunchedEffect(state.currentPage) { onValueChange(state.currentPage % range) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.height((WHEEL_ROW_DP * 3).dp).width(72.dp),
            contentAlignment = Alignment.Center
        ) {
            VerticalPager(
                state = state,
                pageSize = PageSize.Fixed(WHEEL_ROW_DP.dp),
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val dist = kotlin.math.abs(
                    (page - state.currentPage) - state.currentPageOffsetFraction
                )
                val selected = dist < 0.4f
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "%02d".format(page % range),
                        fontSize = lerp(24.sp, 40.sp, 1f - dist.coerceIn(0f, 1f)),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = 0.15f + 0.35f * (1f - dist.coerceIn(0f, 1f))
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppLockPickerDialog(
    initiallySelected: Set<Pair<String, String>>,
    onDismiss: (Set<Pair<String, String>>) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedPkgs by remember {
        mutableStateOf(initiallySelected.map { it.first }.toSet())
    }
    val labelsByPkg = remember { initiallySelected.associate { it.first to it.second } }
    val apps = remember(query) {
        launchableApps(context)
            .filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }
    }
    AlertDialog(
        onDismissRequest = {
            val picked = apps.filter { it.first in selectedPkgs }
                .map { it.first to it.second }
                .toSet()
            onDismiss(picked)
        },
        title = { Text("Choose apps to lock (${selectedPkgs.size} selected)") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(apps, key = { it.first }) { (pkg, label, icon) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selectedPkgs = if (pkg in selectedPkgs) selectedPkgs - pkg
                                else selectedPkgs + pkg
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                bitmap = remember(pkg) { icon.toBitmap(48, 48).asImageBitmap() },
                                contentDescription = null,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                                Text(
                                    labelsByPkg[pkg] ?: pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Checkbox(
                                checked = pkg in selectedPkgs,
                                onCheckedChange = {
                                    selectedPkgs = if (pkg in selectedPkgs) selectedPkgs - pkg
                                    else selectedPkgs + pkg
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val picked = apps.filter { it.first in selectedPkgs }
                    .map { it.first to it.second }
                    .toSet()
                onDismiss(picked)
            }) { Text("Done") }
        }
    )
}

/** Dialog for adding/editing a schedule. */
@Composable
private fun ScheduleDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var startMinute by remember { mutableStateOf(0) }
    var endMinute by remember { mutableStateOf(60) }
    var weekdays by remember { mutableStateOf("0,1,2,3,4,5,6") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Schedule") },
        text = {
            Column(Modifier.padding(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Schedule name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Start:")
                    OutlinedTextField(
                        value = "${startMinute / 60}",
                        onValueChange = { it.toIntOrNull()?.let { startMinute = it * 60 } },
                        modifier = Modifier.width(60.dp)
                    )
                    Text("End:")
                    OutlinedTextField(
                        value = "${endMinute / 60}",
                        onValueChange = { it.toIntOrNull()?.let { endMinute = it * 60 } },
                        modifier = Modifier.width(60.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Repeat: $weekdays")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(name, startMinute, endMinute, weekdays)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}