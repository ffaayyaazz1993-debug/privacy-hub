package com.privacyhub.app.ui.detox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.DetoxLockRunEntity
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Durations the lock chip offers. Its own copy, so this block stays standalone. */
private val LOCK_DURATIONS = listOf(
    5 to "5 min", 10 to "10 min", 15 to "15 min", 20 to "20 min",
    25 to "25 min", 30 to "30 min", 35 to "35 min", 40 to "40 min",
    45 to "45 min", 50 to "50 min", 60 to "1 hour",
    75 to "1 hour 15 min", 90 to "1 hour 30 min"
)

private const val DAY_MS = 86_400_000L

/**
 * Standalone "Detox Lock" block under the Your detox console, shown on every
 * detox profile. It owns its run log and its own countdown: nothing here reads
 * or writes the detox guard, a focus session, or the profile's stored duration,
 * and starting a lock here blocks nothing — it is a commitment timer with its
 * own streak and history, kept deliberately apart from the rest of the app.
 */
@Composable
fun DetoxLockCard(profileId: Long) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    val runs by repo.observeLockRuns(profileId).collectAsStateWithLifecycle(emptyList())

    // Local pick, per profile. Not the profile's durationMinutes: this block
    // must not couple to the console above it.
    var minutes by rememberSaveable(profileId) { mutableIntStateOf(25) }
    var randomPick by rememberSaveable(profileId) { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }

    val running = runs.firstOrNull { it.status == "RUNNING" }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // A lock nobody is watching still has to end: the first tick on return
    // completes an expired run, so the log never keeps a stale "running" row.
    LaunchedEffect(running?.id) {
        val run = running ?: return@LaunchedEffect
        while (true) {
            val t = System.currentTimeMillis()
            now = t
            if (t >= run.startedAt + run.plannedMinutes * 60_000L) {
                repo.finishLockRun(run.id, "COMPLETED")
                break
            }
            delay(1000)
        }
    }

    val streak = streakOf(runs)
    val doneDays = runs.filter { it.status == "COMPLETED" }
        .map { dayStartOf(it.startedAt) }.toSet()
    val finishedSecs = runs.filter { it.status != "RUNNING" && it.endedAt > 0 }
        .sumOf { ((it.endedAt - it.startedAt) / 1000).coerceAtLeast(0L) }
    val todayMs = System.currentTimeMillis()
    val today = dayStartOf(todayMs)
    val green = Color(0xFF2E7D32)

    Card(
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Detox Lock", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f))
                if (streak > 0) {
                    Text("$streak-day streak", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = green)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Standalone: its own lock and log. Running it changes nothing else in this app.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))

            // Week strip: the last seven days, ticked when a lock completed.
            Row(Modifier.fillMaxWidth()) {
                for (i in 6 downTo 0) {
                    val day = today - i * DAY_MS
                    val done = day in doneDays
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(28.dp)
                                .background(if (done) green else MaterialTheme.colorScheme.surfaceVariant,
                                    CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (done) "✓" else "•",
                                color = if (done) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            SimpleDateFormat("EEE", Locale.getDefault()).format(Date(day)).take(2),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (i == 0) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (running == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(40.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(10.dp))
                                .clickable { pickerOpen = true }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(LOCK_DURATIONS.firstOrNull { it.first == minutes }?.second ?: "$minutes min",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = pickerOpen, onDismissRequest = { pickerOpen = false }) {
                            LOCK_DURATIONS.forEach { (mins, label) ->
                                DropdownMenuItem(
                                    text = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                    onClick = {
                                        minutes = mins
                                        randomPick = false
                                        pickerOpen = false
                                    })
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = {
                        minutes = LOCK_DURATIONS.random().first
                        randomPick = true
                    }) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Random", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (randomPick) {
                    Spacer(Modifier.height(6.dp))
                    Text("Random time picked — no need to choose one yourself.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { scope.launch { repo.startLockRun(profileId, minutes, randomPick) } },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = green, contentColor = Color.White)
                ) {
                    Text("Start lock · ${LOCK_DURATIONS.firstOrNull { it.first == minutes }?.second ?: "$minutes min"}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = Color.White)
                }
            } else {
                val leftMs = (running.startedAt + running.plannedMinutes * 60_000L - now).coerceAtLeast(0L)
                Text("${remainingLabel(leftMs)} left",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = green)
                Text("Locking for ${running.plannedMinutes} min" +
                    (if (running.random) " · random time" else ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { scope.launch { repo.finishLockRun(running.id, "ABANDONED") } },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
                ) {
                    Text("End early", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Spacer(Modifier.height(14.dp))

            Text("Runs ${runs.size} · Locked ${formatLockedTime(finishedSecs)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))

            if (runs.isEmpty()) {
                Text("No locks yet. Start your first one above.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                runs.take(5).forEach { run ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(runWhenLabel(run.startedAt, todayMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        Text("${run.plannedMinutes} min",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(when (run.status) {
                            "COMPLETED" -> "Completed"
                            "ABANDONED" -> "Ended early"
                            else -> "Running"
                        }, style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when (run.status) {
                                "COMPLETED" -> green
                                "ABANDONED" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            })
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

private fun dayStartOf(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Consecutive completed days ending today (or yesterday, if today is not done yet). */
private fun streakOf(runs: List<DetoxLockRunEntity>): Int {
    val doneDays = runs.filter { it.status == "COMPLETED" }
        .map { dayStartOf(it.startedAt) }.toSet()
    if (doneDays.isEmpty()) return 0
    var cursor = dayStartOf(System.currentTimeMillis())
    if (cursor !in doneDays) cursor -= DAY_MS
    var streak = 0
    while (cursor in doneDays) {
        streak++
        cursor -= DAY_MS
    }
    return streak
}

private fun remainingLabel(msLeft: Long): String {
    val totalSec = (msLeft.coerceAtLeast(0L) + 999L) / 1000L
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun formatLockedTime(seconds: Long): String {
    if (seconds < 60L) return "0 min"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${seconds / 60} min"
}

private fun runWhenLabel(startedAt: Long, now: Long): String {
    val today = dayStartOf(now)
    val day = dayStartOf(startedAt)
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(startedAt))
    return when {
        day == today -> "Today $time"
        day == today - DAY_MS -> "Yesterday $time"
        else -> SimpleDateFormat("EEE h:mm a", Locale.getDefault()).format(Date(startedAt))
    }
}
