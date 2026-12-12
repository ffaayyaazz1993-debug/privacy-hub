package com.privacyhub.app.ui.detox

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** Profile reused by the phone-wide lock; its detox_apps are set to every launchable app. */
private const val PHONE_PROFILE = "Phone Lock"
/** Profile reused by the app-scoped lock; its detox_apps are set to the chosen apps. */
private const val APP_PROFILE = "App Lock"

/** Never block the system settings app or the launcher/shell (mirrors AppPickerDialog). */
private val PROTECTED_PKGS = setOf("com.android.settings", "com.android.systemui")

private const val WHEEL_ROW_DP = 56

/** Launchable apps as (package, label, icon), sorted by label. */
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

/**
 * Detox Intra-operability lock screen. Replaces the detox dashboard while
 * Settings -> Detox -> Intra-operability is ON (Intra wins over Inter).
 *
 * The lock is the REAL detox mechanism: a detox profile whose blocked apps
 * are the target packages, plus a MANUAL activation (the same path the
 * profile screen's Start button uses) and the DetoxPollService poller.
 */
@Composable
fun DetoxIntraLockScreen() {
    val repo = repository()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(TAB_PHONE) }
    var days by remember { mutableStateOf(0) }
    var hours by remember { mutableStateOf(0) }
    var minutes by remember { mutableStateOf(0) }
    // (package, label) pairs; held in memory so the choice survives recomposition.
    var chosenApps by remember { mutableStateOf(setOf<Pair<String, String>>()) }
    var pickerOpen by remember { mutableStateOf(false) }
    // Ends-at of the lock this screen started, shown as a status line.
    var lockEndsAt by remember { mutableStateOf<Long?>(null) }
    var starting by remember { mutableStateOf(false) }

    val totalMinutes = days * 1440 + hours * 60 + minutes
    val canLock = totalMinutes > 0 &&
        (selectedTab == TAB_PHONE || chosenApps.isNotEmpty())

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Heading pushed well down from the status bar.
        Spacer(Modifier.height(72.dp))
        Text(
            "Lock Now",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))

        // Phone Lock / App Lock selector.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TabChip(TAB_PHONE, selected = selectedTab == TAB_PHONE) { selectedTab = TAB_PHONE }
            TabChip(TAB_APP, selected = selectedTab == TAB_APP) { selectedTab = TAB_APP }
        }
        Spacer(Modifier.height(28.dp))

        // Three rolling number wheels: Days / Hours / Minutes.
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            NumberWheel(range = 100, label = "Days", onValueChange = { days = it })
            NumberWheel(range = 24, label = "Hours", onValueChange = { hours = it })
            NumberWheel(range = 60, label = "Minutes", onValueChange = { minutes = it })
        }
        Spacer(Modifier.height(28.dp))

        // Clearance row: app picker vs whole-phone hint.
        if (selectedTab == TAB_APP) {
            TextButton(onClick = { pickerOpen = true }) {
                Text(
                    if (chosenApps.isEmpty()) "Choose apps" else "${chosenApps.size} apps chosen",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Text(
                "Whole phone will be locked",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        lockEndsAt?.let { ends ->
            Spacer(Modifier.height(16.dp))
            Text(
                "Lock running — ends at ${timeLabel(ends)}",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF2E7D32),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                if (starting) return@Button
                starting = true
                val phone = selectedTab == TAB_PHONE
                val picked = chosenApps
                scope.launch {
                    try {
                        val endsAt = withContext(Dispatchers.IO) {
                            val targets = if (phone) launchableApps(context)
                                .map { it.first to it.second }
                            else picked.toList()
                            val profileName = if (phone) PHONE_PROFILE else APP_PROFILE
                            // Reuse the named profile so repeated locks update one row.
                            val existing = repo.profilesByName(profileName).firstOrNull()
                            val profileId = if (existing != null) {
                                repo.saveProfile(existing.copy(durationMinutes = totalMinutes))
                                existing.id
                            } else {
                                repo.saveProfile(
                                    DetoxProfileEntity(
                                        name = profileName,
                                        durationMinutes = totalMinutes
                                    )
                                )
                            }
                            // Blocked apps are exactly the chosen packages.
                            repo.clearProfileApps(profileId)
                            targets.forEach { (pkg, label) ->
                                repo.addBlockedApp(profileId, pkg, label)
                            }
                            // Existing activation path (same as the profile screen's Start).
                            val activation = repo.startManualDetox(profileId, totalMinutes)
                            DetoxPollService.start(context)
                            activation.endsAt
                        }
                        lockEndsAt = endsAt
                        Toast.makeText(context, "Lock started", Toast.LENGTH_SHORT).show()
                    } finally {
                        starting = false
                    }
                }
            },
            enabled = canLock,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
        ) {
            Text(
                "Lock Now",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        // Bottom breathing room so scrolling can reveal the whole column.
        Spacer(Modifier.height(48.dp))
    }

    if (pickerOpen) {
        AppLockPickerDialog(
            initiallySelected = chosenApps,
            onDismiss = { picked -> chosenApps = picked; pickerOpen = false }
        )
    }
}

/** Phone Lock / App Lock selector chip: filled when selected, outlined otherwise. */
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

/**
 * One rolling number wheel (luggage-lock style): a VerticalPager with a
 * fixed page size, the centred value large/bold and its neighbours small and
 * faded. The pager provides the snap-on-release behaviour for free.
 */
@Composable
private fun NumberWheel(range: Int, label: String, onValueChange: (Int) -> Unit) {
    val state = rememberPagerState(initialPage = 0) { range }
    LaunchedEffect(state.currentPage) { onValueChange(state.currentPage) }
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
                        text = "%02d".format(page),
                        // Interpolate the size/fade between the centre and the neighbours.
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

/**
 * Checkbox list of launchable apps for the App Lock mode. Selection is kept
 * in memory (package -> label) and handed back to the screen on close, so it
 * survives recomposition of the lock screen.
 */
@Composable
private fun AppLockPickerDialog(
    initiallySelected: Set<Pair<String, String>>,
    onDismiss: (Set<Pair<String, String>>) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    // Immutable set + reassign: mutating a MutableSet inside a state holder
    // does not trigger recomposition, so the counter would never update.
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
                androidx.compose.material3.OutlinedTextField(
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