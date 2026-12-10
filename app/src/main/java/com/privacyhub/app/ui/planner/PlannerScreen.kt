package com.privacyhub.app.ui.planner

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.AccessAlarm
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyhub.app.data.db.PlannedSessionEntity
import com.privacyhub.app.data.db.TodoItemEntity
import com.privacyhub.app.data.db.TaskListEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.data.db.RoutineEntity
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.FocusSessionManager
import com.privacyhub.app.service.FocusSessionService
import com.privacyhub.app.ui.repository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class PlannerView { MONTH, WEEK, THREE_DAY, DAY, TODO }

private const val DAY_MS = 86_400_000L
private const val HOUR_DP = 52f
private const val WEEK_HOUR_DP = 60f

private fun viewLabel(view: PlannerView): String = when (view) {
    PlannerView.MONTH -> "Month"
    PlannerView.WEEK -> "Week"
    PlannerView.THREE_DAY -> "3 days"
    PlannerView.DAY -> "Day"
    PlannerView.TODO -> "Todo"
}

// ---------- Task recurrence: rule encoding + in-memory expansion ----------
// Rule grammar: "TYPE:PARAMS|END_TYPE:END_VALUE"
//   TYPE: DAILY | WEEKLY:1,3 | MONTHLY | YEARLY
//         N_DAILY:n | N_WEEKLY:n:1,3 | N_MONTHLY:n | N_YEARLY:n
//   END:  NEVER:0 | ON:epochMillis | AFTER:n

/** ISO weekday, Monday=1..Sunday=7. */
internal fun isoWeekdayOf(ms: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return ((c.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
}

/** CustomRecurrencePicker weekdays are Sun-first; encode them ISO (Mon=1..Sun=7). */
private fun isoWeekdaysOf(weekdays: BooleanArray): String =
    (0..6).filter { weekdays[it] }.map { if (it == 0) 7 else it }.sorted().joinToString(",")

internal fun encodeRepeatRule(choice: String, every: Int, unit: String, weekdays: BooleanArray,
                              endType: String, endDate: Long, occurrences: Int): String {
    if (choice == "Does not repeat") return ""
    val core = when (choice) {
        "Every day" -> "DAILY"
        "Every week" -> "WEEKLY:" + isoWeekdaysOf(weekdays).ifEmpty { "1,2,3,4,5,6,7" }
        "Every month" -> "MONTHLY"
        "Every year" -> "YEARLY"
        else -> when (unit) { // Custom
            "Day" -> "N_DAILY:$every"
            "Week" -> "N_WEEKLY:$every:" + isoWeekdaysOf(weekdays)
                .ifEmpty { "${isoWeekdayOf(System.currentTimeMillis())}" }
            "Month" -> "N_MONTHLY:$every"
            "Year" -> "N_YEARLY:$every"
            else -> ""
        }
    }
    if (core.isEmpty()) return ""
    val end = when (endType) {
        "On" -> "ON:$endDate"
        "After" -> "AFTER:$occurrences"
        else -> "NEVER:0"
    }
    return "$core|$end"
}

/** Decoded repeat rule, in the picker's vocabulary (Sun-first weekday array). */
internal data class DecodedRepeat(val choice: String, val every: Int, val unit: String,
                                  val weekdays: BooleanArray, val endType: String,
                                  val endDate: Long, val occurrences: Int) {
    override fun equals(other: Any?): Boolean = other is DecodedRepeat &&
        other.choice == choice && other.every == every && other.unit == unit &&
        other.weekdays.contentEquals(weekdays) && other.endType == endType &&
        other.endDate == endDate && other.occurrences == occurrences
    override fun hashCode(): Int = choice.hashCode()
}

/** Rebuilds picker state from a stored rule so Edit can pre-fill the repeat dialog. */
internal fun decodeRepeatRule(rule: String, fallbackDate: Long): DecodedRepeat {
    val none = DecodedRepeat("Does not repeat", 1, "Week", BooleanArray(7), "Never", fallbackDate, 1)
    if (rule.isBlank()) return none
    val parts = rule.split("|")
    val core = parts[0].split(":")
    val end = parts.getOrNull(1)?.split(":") ?: listOf("NEVER", "0")
    val endType = if (end[0] == "ON") "On" else if (end[0] == "AFTER") "After" else "Never"
    val endDate = if (end[0] == "ON") (end[1].toLongOrNull() ?: fallbackDate) else fallbackDate
    val occurrences = if (end[0] == "AFTER") (end[1].toIntOrNull() ?: 1) else 1
    fun bools(iso: Set<Int>) = BooleanArray(7) { i -> if (i == 0) 7 in iso else i in iso }
    fun isos(idx: Int) = core.getOrNull(idx).orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    return when (core[0]) {
        "DAILY" -> DecodedRepeat("Every day", 1, "Day", BooleanArray(7), endType, endDate, occurrences)
        "WEEKLY" -> DecodedRepeat("Every week", 1, "Week", bools(isos(1)), endType, endDate, occurrences)
        "MONTHLY" -> DecodedRepeat("Every month", 1, "Month", BooleanArray(7), endType, endDate, occurrences)
        "YEARLY" -> DecodedRepeat("Every year", 1, "Year", BooleanArray(7), endType, endDate, occurrences)
        "N_DAILY" -> DecodedRepeat("Custom", core.getOrNull(1)?.toIntOrNull() ?: 1, "Day", BooleanArray(7), endType, endDate, occurrences)
        "N_WEEKLY" -> DecodedRepeat("Custom", core.getOrNull(1)?.toIntOrNull() ?: 1, "Week", bools(isos(2)), endType, endDate, occurrences)
        "N_MONTHLY" -> DecodedRepeat("Custom", core.getOrNull(1)?.toIntOrNull() ?: 1, "Month", BooleanArray(7), endType, endDate, occurrences)
        "N_YEARLY" -> DecodedRepeat("Custom", core.getOrNull(1)?.toIntOrNull() ?: 1, "Year", BooleanArray(7), endType, endDate, occurrences)
        else -> none
    }
}

/** Subtasks persist as JSON [{"t":"text","d":done}, ...]; blank = none. */
internal fun decodeSubtasks(json: String): List<Pair<String, Boolean>> {
    if (json.isBlank()) return emptyList()
    return try {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Pair(o.optString("t"), o.optBoolean("d"))
        }
    } catch (_: Exception) { emptyList() }
}

internal fun encodeSubtasks(items: List<Pair<String, Boolean>>): String {
    if (items.isEmpty()) return ""
    val arr = org.json.JSONArray()
    items.forEach { (t, d) ->
        arr.put(org.json.JSONObject().put("t", t).put("d", d))
    }
    return arr.toString()
}

/** Returns the JSON with the subtask at [index] flipped. */
internal fun toggleSubtaskJson(json: String, index: Int): String {
    val items = decodeSubtasks(json).toMutableList()
    if (index !in items.indices) return json
    items[index] = items[index].let { it.copy(second = !it.second) }
    return encodeSubtasks(items)
}

internal fun reminderLabel(minutes: Int): String = when (minutes) {
    10 -> "10 minutes before"
    30 -> "30 minutes before"
    60 -> "1 hour before"
    1440 -> "1 day before"
    else -> "Off"
}

internal fun repeatLabel(rule: String): String {
    if (rule.isBlank()) return ""
    val seg = rule.split("|")[0].split(":")
    return when (seg[0]) {
        "DAILY" -> "Repeats daily"
        "WEEKLY" -> "Repeats weekly"
        "MONTHLY" -> "Repeats monthly"
        "YEARLY" -> "Repeats yearly"
        "N_DAILY" -> "Repeats every ${seg.getOrNull(1)} days"
        "N_WEEKLY" -> "Repeats every ${seg.getOrNull(1)} weeks"
        "N_MONTHLY" -> "Repeats every ${seg.getOrNull(1)} months"
        "N_YEARLY" -> "Repeats every ${seg.getOrNull(1)} years"
        else -> ""
    }
}

/**
 * Materialises recurring task instances between fromMs and toMs. The stored
 * row keeps its first occurrence as the base; copies carry shifted
 * scheduledAt so the calendar grid shows them like Google Calendar does.
 */
internal fun expandRepeating(base: TodoItemEntity, fromMs: Long, toMs: Long): List<TodoItemEntity> {
    val start = base.scheduledAt ?: return listOf(base)
    if (base.repeatRule.isBlank()) return listOf(base)
    val parts = base.repeatRule.split("|")
    val core = parts[0].split(":")
    val endSeg = parts.getOrNull(1)?.split(":") ?: listOf("NEVER", "0")
    val totalCap = if (endSeg[0] == "AFTER") (endSeg[1].toIntOrNull() ?: 500).coerceAtLeast(1) else 500
    val endDateMs = if (endSeg[0] == "ON") endSeg[1].toLongOrNull() ?: Long.MAX_VALUE else Long.MAX_VALUE
    val type = core[0]
    val every: Int
    val weekdays: Set<Int>
    when (type) {
        "DAILY", "MONTHLY", "YEARLY" -> { every = 1; weekdays = emptySet() }
        "N_DAILY", "N_MONTHLY", "N_YEARLY" -> {
            every = (core.getOrNull(1)?.toIntOrNull() ?: 1).coerceAtLeast(1); weekdays = emptySet()
        }
        "WEEKLY" -> { every = 1; weekdays = core.getOrNull(1).orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.toSet() }
        "N_WEEKLY" -> {
            every = (core.getOrNull(1)?.toIntOrNull() ?: 1).coerceAtLeast(1)
            weekdays = core.getOrNull(2).orEmpty().split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
                .ifEmpty { setOf(isoWeekdayOf(start)) }
        }
        else -> return listOf(base)
    }
    val timeOfDay = start - dayStartOf(start)
    val out = mutableListOf(base)
    val cal = Calendar.getInstance().apply { timeInMillis = start }
    var produced = 1
    while (produced < totalCap) {
        when (type) {
            "DAILY", "N_DAILY" -> cal.add(Calendar.DAY_OF_YEAR, every)
            "WEEKLY", "N_WEEKLY" -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                var guard = 0
                while (guard < 400) {
                    val iso = isoWeekdayOf(cal.timeInMillis)
                    val weeks = ((dayStartOf(cal.timeInMillis) - dayStartOf(start)) / (7 * DAY_MS)).toInt()
                    if (iso in weekdays && (every == 1 || weeks % every == 0)) break
                    cal.add(Calendar.DAY_OF_YEAR, 1); guard++
                }
            }
            "MONTHLY", "N_MONTHLY" -> cal.add(Calendar.MONTH, every)
            "YEARLY", "N_YEARLY" -> cal.add(Calendar.YEAR, every)
        }
        val t = dayStartOf(cal.timeInMillis) + timeOfDay
        if (t > toMs || t > endDateMs) break
        out.add(base.copy(scheduledAt = t))
        produced++
    }
    return out
}

private fun statusColor(status: String): Color = when (status) {
    "COMPLETED" -> Color(0xFF2E7D32)
    "MISSED" -> Color(0xFFC62828)
    "RESCHEDULED" -> Color(0xFFEF6C00)
    else -> Color(0xFF1976D2)
}

private fun statusRank(status: String): Int = when (status) {
    "MISSED" -> 0
    "PLANNED" -> 1
    "RESCHEDULED" -> 2
    else -> 3
}

private fun dayStartOf(ms: Long): Long = Calendar.getInstance().apply {
    timeInMillis = ms
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun minuteOfDay(ms: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
}

private fun mondayIndex(ms: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
}

private fun weekStartOf(ms: Long): Long = dayStartOf(ms) - mondayIndex(ms) * DAY_MS

private fun shiftAnchor(anchor: Long, view: PlannerView, dir: Int): Long {
    val c = Calendar.getInstance().apply { timeInMillis = anchor }
    when (view) {
        PlannerView.MONTH -> c.add(Calendar.MONTH, dir)
        PlannerView.WEEK -> c.add(Calendar.DAY_OF_YEAR, 7 * dir)
        PlannerView.THREE_DAY -> c.add(Calendar.DAY_OF_YEAR, 3 * dir)
        PlannerView.DAY -> c.add(Calendar.DAY_OF_YEAR, dir)
        PlannerView.TODO -> c.add(Calendar.DAY_OF_YEAR, dir)
    }
    return dayStartOf(c.timeInMillis)
}

private fun periodTitle(view: PlannerView, anchor: Long): String = when (view) {
    PlannerView.MONTH -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(anchor))
    PlannerView.WEEK -> {
        val start = weekStartOf(anchor)
        val end = start + 6 * DAY_MS
        val f = SimpleDateFormat("d MMM", Locale.getDefault())
        f.format(Date(start)) + " - " + f.format(Date(end))
    }
    PlannerView.THREE_DAY -> {
        val end = anchor + 2 * DAY_MS
        val f = SimpleDateFormat("d MMM", Locale.getDefault())
        f.format(Date(anchor)) + " - " + f.format(Date(end))
    }
    PlannerView.DAY -> SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(anchor))
    PlannerView.TODO -> "To-do"
}

private fun lanesFor(day: List<PlannedSessionEntity>): Map<Long, Pair<Int, Int>> {
    val result = mutableMapOf<Long, Pair<Int, Int>>()
    val sorted = day.sortedBy { it.scheduledAt }
    var cluster = mutableListOf<PlannedSessionEntity>()
    var clusterEnd = -1
    fun flush() {
        if (cluster.isEmpty()) return
        val laneEnds = mutableListOf<Int>()
        val assign = mutableMapOf<Long, Int>()
        for (s in cluster) {
            val sm = minuteOfDay(s.scheduledAt)
            val em = sm + s.durationMinutes
            var lane = laneEnds.indexOfFirst { it <= sm }
            if (lane < 0) { laneEnds.add(em); lane = laneEnds.lastIndex } else laneEnds[lane] = em
            assign[s.id] = lane
        }
        val n = laneEnds.size.coerceAtLeast(1)
        cluster.forEach { result[it.id] = (assign[it.id] ?: 0) to n }
        cluster = mutableListOf()
    }
    for (s in sorted) {
        val sm = minuteOfDay(s.scheduledAt)
        val em = sm + s.durationMinutes
        if (cluster.isNotEmpty() && sm >= clusterEnd) { flush(); clusterEnd = -1 }
        cluster.add(s)
        clusterEnd = maxOf(clusterEnd, em)
    }
    flush()
    return result
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlannerScreen(pickedNode: NodeEntity? = null, onAddTask: () -> Unit = {},
                  onConsumePickedNode: () -> Unit = {}) {
    val repo = repository()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val routines by repo.routines.observeAll().collectAsStateWithLifecycle(emptyList())
    val planned by repo.planned.observeAll().collectAsStateWithLifecycle(emptyList())
    val tasks by repo.todos.observeScheduled().collectAsStateWithLifecycle(emptyList())
    val projects by repo.projects.observeAll().collectAsStateWithLifecycle(emptyList())
    val nodes by repo.nodes.observeAll().collectAsStateWithLifecycle(emptyList())
    val manager = remember(repo) { FocusSessionManager(repo) }
    val plannerSettings by repo.observeSettings()
        .collectAsStateWithLifecycle(UserSettingsEntity())
    val intraEnabled = plannerSettings.plannerIntraEnabled
    val interEnabled = plannerSettings.plannerInterEnabled
    val plannerBlocked = !intraEnabled && !interEnabled

    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val timeFmt = remember(is24) { SimpleDateFormat(if (is24) "HH:mm" else "h:mm a", Locale.getDefault()) }

    var viewOrdinal by rememberSaveable { mutableIntStateOf(PlannerView.MONTH.ordinal) }
    val view = PlannerView.values()[viewOrdinal]
    var anchor by remember { mutableLongStateOf(dayStartOf(System.currentTimeMillis())) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var detailId by remember { mutableStateOf<Long?>(null) }
    var createAt by remember { mutableStateOf<Long?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetDay by remember { mutableLongStateOf(dayStartOf(System.currentTimeMillis())) }
    var sheetWithDate by remember { mutableStateOf(true) }
    var sheetInitialTitle by remember { mutableStateOf("") }
    var sheetProjectId by remember { mutableStateOf<Long?>(null) }
        var showRoutines by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
            repo.markMissed(System.currentTimeMillis())
            runCatching { repo.ensureDefaultTaskList() }
            while (true) { delay(30_000); tick = System.currentTimeMillis() }
        }

    val byDay = remember(planned) { planned.groupBy { dayStartOf(it.scheduledAt) } }
        // Recurring tasks are stored once and expanded in memory over a window
        // around the visible period, so Month/Week/3-day views show every instance.
        val windowFrom = remember(anchor) {
            val c = Calendar.getInstance().apply { timeInMillis = anchor }
            c.add(Calendar.DAY_OF_YEAR, -40); dayStartOf(c.timeInMillis)
        }
        val windowTo = remember(anchor) {
            val c = Calendar.getInstance().apply { timeInMillis = anchor }
            c.add(Calendar.DAY_OF_YEAR, 40); dayStartOf(c.timeInMillis)
        }
        val tasksByDay = remember(tasks, windowFrom, windowTo) {
            tasks.filter { it.scheduledAt != null }
                .flatMap { expandRepeating(it, windowFrom, windowTo) }
                .groupBy { dayStartOf(it.scheduledAt!!) }
        }
    // Intra-only surfaces (task dots/blocks/list) respect the intra toggle; inter
    // mode keeps the planned-session calendar shared with the rest of the app.
    val intraTasksByDay = if (intraEnabled) tasksByDay else emptyMap()
    val nodeTitle = remember(nodes) { nodes.associate { it.id to it.title } }
    fun displayTitle(p: PlannedSessionEntity): String =
        p.title.ifBlank { nodeTitle[p.nodeId] ?: "Session" }

    Box(Modifier.fillMaxSize()) {
        if (plannerBlocked) {
            PlannerBlockedPanel()
        } else {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Planner", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { anchor = dayStartOf(System.currentTimeMillis()) }) { Text("Today") }
                TextButton(onClick = { showRoutines = true }) { Text("Routines") }
            }
    // Calendar (Month/Week/Day) via dropdown; Todo stays a plain segment next to it.
    var calExpanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(36.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val calSelected = view != PlannerView.TODO
        Box(
            Modifier.weight(if (calSelected) 1f else 1.4f).fillMaxSize()
                .background(
                    if (calSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(16.dp))
                .clickable { calExpanded = true },
            contentAlignment = Alignment.Center
        ) {
            Text(
                            (if (calSelected) viewLabel(view) else "Calendar") + " ▾",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (calSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        DropdownMenu(expanded = calExpanded, onDismissRequest = { calExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Month") },
                                onClick = { viewOrdinal = PlannerView.MONTH.ordinal; calExpanded = false })
                            DropdownMenuItem(
                                text = { Text("Week") },
                                onClick = { viewOrdinal = PlannerView.WEEK.ordinal; calExpanded = false })
                            DropdownMenuItem(
                                text = { Text("3 days") },
                                onClick = { viewOrdinal = PlannerView.THREE_DAY.ordinal; calExpanded = false })
                            DropdownMenuItem(
                                text = { Text("Day") },
                                onClick = { viewOrdinal = PlannerView.DAY.ordinal; calExpanded = false })
                        }
        }
        val todoSelected = view == PlannerView.TODO
        Box(
            Modifier.weight(if (todoSelected) 1f else 0.7f).fillMaxSize()
                .background(
                    if (todoSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    RoundedCornerShape(16.dp))
                .clickable { viewOrdinal = PlannerView.TODO.ordinal },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Todo",
                style = MaterialTheme.typography.labelMedium,
                color = if (todoSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
            Spacer(Modifier.height(8.dp))
                        // The < title > period row is calendar-only; the To-do view hides it.
                        if (view != PlannerView.TODO) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { anchor = shiftAnchor(anchor, view, -1) }) {
                                Text("<", style = MaterialTheme.typography.titleLarge)
                            }
                            Text(periodTitle(view, anchor),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                            TextButton(onClick = { anchor = shiftAnchor(anchor, view, 1) }) {
                                Text(">", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        }
                        Spacer(Modifier.height(6.dp))

            when (view) {
                PlannerView.MONTH -> {
                    MonthGrid(anchor, byDay, intraTasksByDay) { day ->
                        anchor = day
                        if (intraEnabled) { sheetDay = day; sheetWithDate = true; sheetInitialTitle = ""; sheetOpen = true }
                        else scope.launch { snackbar.showSnackbar("Enable Intra-operability (Settings > Planner) to add planner tasks") }
                    }
                    Spacer(Modifier.height(10.dp))
                    val daySessions = byDay[anchor].orEmpty().sortedBy { it.scheduledAt }
                    val dayTasks = intraTasksByDay[anchor].orEmpty().sortedBy { it.scheduledAt }
                    if (intraEnabled) {
                    Text("Tasks - " + SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(anchor)),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        if (dayTasks.isEmpty()) Text("No planner tasks for this day.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else dayTasks.forEach { task ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = task.done, onCheckedChange = { checked ->
                                    scope.launch { repo.todos.update(task.copy(done = checked,
                                        completedAt = if (checked) System.currentTimeMillis() else 0L)) }
                                })
                                Column(Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (task.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                                    Text(task.scheduledAt?.let {
                                            timeFmt.format(Date(it)) + (if (task.durationMinutes > 0) " - ${task.durationMinutes}m" else "")
                                        } ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    }
                    Text("Sessions - " + SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(anchor)),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (daySessions.isEmpty()) {
                            Text("Nothing planned this day.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            daySessions.forEach { p ->
                                AgendaRow(p, displayTitle(p), timeFmt) { detailId = p.id }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                PlannerView.WEEK -> WeekColumns(anchor, byDay, intraTasksByDay, ::displayTitle, { detailId = it }, dayCount = 7)
                                PlannerView.THREE_DAY -> WeekColumns(anchor, byDay, intraTasksByDay, ::displayTitle, { detailId = it }, dayCount = 3)
                PlannerView.DAY -> DayTimeline(anchor, byDay[anchor].orEmpty(), intraTasksByDay[anchor].orEmpty(), tick, ::displayTitle, timeFmt,
                    onBlock = { detailId = it.id },
                    onSlot = { if (intraEnabled) { sheetDay = it; sheetWithDate = true; sheetInitialTitle = ""; sheetOpen = true } })
                PlannerView.TODO -> TodoSection(repo, scope, snackbar, pickedNode, onAddTask, onConsumePickedNode, intraEnabled, interEnabled) { draft, projectId ->
                    // Intra: open the shared task creation sheet; typed title carries over,
                    // task stays unscheduled (Todo list only) since no date was picked.
                    sheetInitialTitle = draft
                    sheetProjectId = projectId
                    sheetDay = dayStartOf(System.currentTimeMillis())
                    sheetWithDate = false
                    sheetOpen = true
                }
            }
        }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp))

        val detail = detailId?.let { id -> planned.firstOrNull { it.id == id } }
        if (detail != null) {
            val sheetState = rememberModalBottomSheetState()
            ModalBottomSheet(onDismissRequest = { detailId = null }, sheetState = sheetState) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(displayTitle(detail), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    val endMs = detail.scheduledAt + detail.durationMinutes * 60_000L
                    Text(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(detail.scheduledAt)) + " - " +
                        timeFmt.format(Date(detail.scheduledAt)) + " to " + timeFmt.format(Date(endMs)),
                        style = MaterialTheme.typography.bodyMedium)
                    Text("${detail.durationMinutes} min - ${detail.status}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = statusColor(detail.status), fontWeight = FontWeight.Bold)
                    val routine = detail.routineId?.let { rid -> routines.firstOrNull { it.id == rid } }
                    Text((projects.firstOrNull { it.id == detail.projectId }?.title ?: "") +
                        (routine?.let { " - " + it.title } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                    if (detail.status != "COMPLETED") {
                        Button(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val sid = manager.startTimer(
                                            name = displayTitle(detail),
                                            projectId = detail.projectId, nodeId = detail.nodeId,
                                            type = SessionType.FOCUS,
                                            plannedSeconds = detail.durationMinutes * 60,
                                            timerType = TimerType.COUNTDOWN,
                                            configJson = "", profileId = 0L)
                                        repo.planned.linkToFocusSession(detail.id, sid)
                                        FocusSessionService.start(context)
                                    }
                                    detailId = null
                                    snackbar.showSnackbar("Focus started")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2E7D32), contentColor = Color.White)
                        ) { Text("Start focus now", fontWeight = FontWeight.Bold, color = Color.White) }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                scope.launch { repo.reschedulePlanned(detail.id, detail.scheduledAt + DAY_MS) }
                                detailId = null
                            }, modifier = Modifier.weight(1f)) { Text("+1 day") }
                            TextButton(onClick = {
                                val gone = detail
                                scope.launch {
                                    repo.planned.deleteById(gone.id)
                                    detailId = null
                                    val res = snackbar.showSnackbar("Session deleted", actionLabel = "Undo",
                                        duration = SnackbarDuration.Short)
                                    if (res == SnackbarResult.ActionPerformed) repo.planned.insert(gone)
                                }
                            }, modifier = Modifier.weight(1f)) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        Text("Done - this session was completed.", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        if (sheetOpen) {
            TaskCreateSheet(
                day = sheetDay,
                withDate = sheetWithDate,
                initialTitle = sheetInitialTitle,
                onSave = { title, day, allDay, hour, minute, deadlineDay, hasDeadline, details, repeatRule, listId, subtasks ->
                                                                    // The sheet always carries a date row, so every task created
                                                                    // here is scheduled: all-day at midnight, timed at the picked hour.
                                                                    val start = dayStartOf(day) + if (allDay) 0L else hour * 3600000L + minute * 60000L
                                                                    val deadline = if (hasDeadline) dayStartOf(deadlineDay) else null
                                                                    scope.launch {
                                                                        repo.todos.insert(TodoItemEntity(title = title, scheduledAt = start,
                                                                            durationMinutes = if (allDay) 0 else 25, deadlineAt = deadline,
                                                                            details = details, repeatRule = repeatRule, listId = listId,
                                                                            projectId = sheetProjectId, subtasks = subtasks))
                                                                    }
                                                                    sheetOpen = false
                                                                },
                onDismiss = { sheetOpen = false })
        }

        createAt?.let { slot ->
            var title by remember(slot) { mutableStateOf("") }
            var proj by remember(slot) { mutableStateOf(projects.firstOrNull()?.id) }
            var node by remember(slot) { mutableStateOf<Long?>(null) }
            var dur by remember(slot) { mutableIntStateOf(25) }
            AlertDialog(
                onDismissRequest = { createAt = null },
                title = { Text("New session") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("At " + SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(slot)) +
                            " - " + timeFmt.format(Date(slot)),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = title, onValueChange = { title = it },
                            label = { Text("Title (optional)") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("Project", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            projects.take(3).forEach { p ->
                                FilterChip(selected = proj == p.id, onClick = { proj = p.id; node = null },
                                    label = { Text(p.title, maxLines = 1) })
                            }
                        }
                        Text("Node", style = MaterialTheme.typography.labelMedium)
                        nodes.filter { proj == null || it.projectId == proj }.take(6).forEach { n ->
                            FilterChip(selected = node == n.id, onClick = { node = n.id },
                                label = { Text(n.title, maxLines = 1) })
                        }
                        Text("Minutes", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 25, 30, 45, 60, 90).forEach { m ->
                                FilterChip(selected = dur == m, onClick = { dur = m }, label = { Text("$m") })
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = node != null && proj != null, onClick = {
                        val nid = node ?: return@TextButton
                        val pid = proj ?: return@TextButton
                        scope.launch {
                            repo.planned.insert(PlannedSessionEntity(
                                routineId = null, projectId = pid, nodeId = nid,
                                scheduledAt = slot, durationMinutes = dur, title = title))
                        }
                        createAt = null
                    }) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { createAt = null }) { Text("Cancel") } }
            )
        }

        if (showRoutines) {
            RoutinesDialog(routines, projects, nodes, onDismiss = { showRoutines = false })
        }
    }
}

@Composable
private fun AgendaRow(p: PlannedSessionEntity, title: String, timeFmt: SimpleDateFormat, onClick: () -> Unit) {
    val endMs = p.scheduledAt + p.durationMinutes * 60_000L
    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onClick() }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(statusColor(p.status), CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(timeFmt.format(Date(p.scheduledAt)) + " - " + timeFmt.format(Date(endMs)) +
                    " - " + p.durationMinutes + "m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(p.status, style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold, color = statusColor(p.status))
        }
    }
}



@Composable
private fun MonthGrid(anchor: Long, byDay: Map<Long, List<PlannedSessionEntity>>,
                      taskByDay: Map<Long, List<TodoItemEntity>>, onDay: (Long) -> Unit) {
    val anchorMonth = Calendar.getInstance().apply { timeInMillis = anchor }.get(Calendar.MONTH)
    val firstCal = Calendar.getInstance().apply {
        timeInMillis = anchor; set(Calendar.DAY_OF_MONTH, 1)
    }
    val first = dayStartOf(firstCal.timeInMillis)
    val startDay = first - mondayIndex(first) * DAY_MS
    val today = dayStartOf(System.currentTimeMillis())
    Column {
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { d ->
                Text(d, Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val day = startDay + (row * 7 + col) * DAY_MS
                    val inMonth = Calendar.getInstance().apply { timeInMillis = day }
                        .get(Calendar.MONTH) == anchorMonth
                    val daySessions = byDay[day].orEmpty()
                    val dayTasks = taskByDay[day].orEmpty()
                    val dots = daySessions.sortedBy { statusRank(it.status) }.take(2)
                    val taskDot = dayTasks.isNotEmpty()
                    val isToday = day == today
                    val isSelected = day == anchor
                    Column(
                        Modifier.weight(1f).clickable { onDay(day) }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(30.dp)
                                .then(if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                .then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape) else Modifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isToday -> MaterialTheme.colorScheme.primary
                                    inMonth -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                })
                        }
                        Spacer(Modifier.height(3.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(6.dp)) {
                            dots.forEach { s ->
                                Box(Modifier.size(6.dp).background(statusColor(s.status), CircleShape))
                            }
                            if (taskDot) Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionBlock(p: PlannedSessionEntity, title: String, timeFmt: SimpleDateFormat,
                         modifier: Modifier = Modifier, showTime: Boolean = true, onClick: () -> Unit) {
    val c = statusColor(p.status)
    Column(
        modifier.background(c.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
            .clickable { onClick() }.padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showTime) {
            Text(timeFmt.format(Date(p.scheduledAt)) + " - " + p.durationMinutes + "m",
                style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f),
                maxLines = 1)
        }
    }
}

@Composable
private fun TaskBlock(title: String, scheduledAt: Long, durationMinutes: Int, timeFmt: SimpleDateFormat,
                      modifier: Modifier = Modifier, showTime: Boolean = true, onClick: () -> Unit,
                      done: Boolean = false) {
    Column(modifier.background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(6.dp))
        .clickable { onClick() }.padding(horizontal = 6.dp, vertical = 3.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
        if (showTime) Text(timeFmt.format(Date(scheduledAt)) + (if (durationMinutes > 0) " - ${durationMinutes}m" else ""),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f), maxLines = 1)
    }
}

/**
 * Google-Calendar style multi-day grid: fixed day-header row (weekday + date
 * numbers, today highlighted), a left hourly time gutter, and `dayCount`
 * vertically-scrolling day columns with hour rules. Sessions take the left
 * half of a day column, intra tasks the right half. Week view passes 7
 * (columns start Monday); the 3-day view passes 3 (columns start at anchor).
 */
@Composable
private fun WeekColumns(anchor: Long, byDay: Map<Long, List<PlannedSessionEntity>>,
                        taskByDay: Map<Long, List<TodoItemEntity>>,
                        titleOf: (PlannedSessionEntity) -> String, onBlock: (Long) -> Unit,
                        dayCount: Int = 7) {
    val context = LocalContext.current
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val hourLabelFmt = remember(is24) { SimpleDateFormat(if (is24) "HH" else "h a", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    // Week view starts on Monday; the 3-day view starts at the anchor day.
        val start = if (dayCount == 7) weekStartOf(anchor) else anchor
        val today = dayStartOf(System.currentTimeMillis())
    val totalH = (24 * WEEK_HOUR_DP).dp
    val gutterW = 52.dp
    val density = LocalDensity.current
    val nowMinute = minuteOfDay(System.currentTimeMillis())
    val initialPx = with(density) { ((nowMinute / 60 - 1).coerceAtLeast(0) * WEEK_HOUR_DP).dp.roundToPx() }
    val weekScroll = remember(anchor) { ScrollState(initialPx) }

    Column(Modifier.fillMaxSize()) {
        // Day headers: weekday + date, today highlighted; scrolls independently below.
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.Bottom) {
            Spacer(Modifier.width(gutterW))
            for (i in 0 until dayCount) {
                val day = start + i * DAY_MS
                Column(
                    Modifier.weight(1f).padding(bottom = 4.dp)
                        .then(if (day == today) Modifier.background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(8.dp)) else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(SimpleDateFormat("EEE", Locale.getDefault()).format(Date(day)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                        color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Row(Modifier.fillMaxSize().verticalScroll(weekScroll)) {
            // Left time gutter: one hourly label per row, aligned to the hour rules.
            Column(Modifier.width(gutterW)) {
                for (h in 0 until 24) {
                    Box(Modifier.fillMaxWidth().height(WEEK_HOUR_DP.dp)) {
                        Text(hourLabelFmt.format(Date(start + h * 3_600_000L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 0.dp))
                    }
                }
            }
            // Day columns.
            for (i in 0 until dayCount) {
                val day = start + i * DAY_MS
                val daySessions = byDay[day].orEmpty()
                val dayTasks = taskByDay[day].orEmpty()
                val lanes = lanesFor(daySessions)
                Box(Modifier.weight(1f).height(totalH)) {
                    // Hour rules + a right-edge divider for each column.
                    for (h in 0 until 24) {
                        Box(Modifier.fillMaxWidth().height(0.5.dp)
                            .offset(y = (h * WEEK_HOUR_DP).dp)
                            .background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    Box(Modifier.width(0.5.dp).height(totalH)
                        .align(Alignment.CenterEnd)
                        .background(MaterialTheme.colorScheme.outlineVariant))
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        daySessions.forEach { p ->
                            val (lane, laneCount) = lanes[p.id] ?: (0 to 1)
                            val startMin = minuteOfDay(p.scheduledAt)
                            val yDp = (startMin / 60f) * WEEK_HOUR_DP
                            val remaining = (1440 - startMin).coerceAtLeast(0)
                            val hDp = (minOf(p.durationMinutes, remaining) / 60f * WEEK_HOUR_DP).coerceAtLeast(18f)
                            SessionBlock(p, titleOf(p), timeFmt,
                                modifier = Modifier.offset(x = maxWidth / 2 * lane / laneCount, y = yDp.dp)
                                    .width(maxWidth / 2 / laneCount - 2.dp).height(hDp.dp),
                                showTime = false) { onBlock(p.id) }
                        }
                        dayTasks.forEach { t ->
                            val at = t.scheduledAt ?: return@forEach
                            val startMin = minuteOfDay(at)
                            val yDp = (startMin / 60f) * WEEK_HOUR_DP
                            val remaining = (1440 - startMin).coerceAtLeast(0)
                            val hDp = (minOf(t.durationMinutes, remaining) / 60f * WEEK_HOUR_DP).coerceAtLeast(18f)
                            TaskBlock(t.title, at, t.durationMinutes, timeFmt,
                                modifier = Modifier.offset(x = maxWidth / 2, y = yDp.dp)
                                    .width(maxWidth / 2 - 2.dp).height(hDp.dp),
                                showTime = false, done = t.done, onClick = { })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTimeline(anchor: Long, daySessions: List<PlannedSessionEntity>, dayTasks: List<TodoItemEntity>, tick: Long,
                        titleOf: (PlannedSessionEntity) -> String, timeFmt: SimpleDateFormat,
                        onBlock: (PlannedSessionEntity) -> Unit, onSlot: (Long) -> Unit) {
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_DP.dp.roundToPx() }
    val nowMinute = minuteOfDay(tick)
    val initialPx = with(density) { ((nowMinute / 60 - 1).coerceAtLeast(0) * HOUR_DP).dp.roundToPx() }
    val scroll = remember(anchor) { ScrollState(initialPx) }
    val lanes = lanesFor(daySessions)
    val isToday = anchor == dayStartOf(System.currentTimeMillis())
    val totalH = (24 * HOUR_DP).dp

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Box(
            Modifier.fillMaxWidth().height(totalH)
                .pointerInput(anchor) {
                    detectTapGestures { offset ->
                        val minute = (offset.y / hourPx * 60).toInt().coerceIn(0, 1439)
                        val snapped = (minute / 15) * 15
                        onSlot(anchor + snapped * 60_000L)
                    }
                }
        ) {
            for (h in 0 until 24) {
                Box(Modifier.fillMaxWidth().height(HOUR_DP.dp).offset(y = (h * HOUR_DP).dp)) {
                    if (h % 3 == 0) {
                        Text(timeFmt.format(Date(anchor + h * 3_600_000L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).align(Alignment.BottomCenter)
                        .background(MaterialTheme.colorScheme.outlineVariant))
                }
            }
            if (isToday) {
                val yDp = (nowMinute / 60f) * HOUR_DP
                Box(Modifier.fillMaxWidth().height(2.dp).offset(y = yDp.dp)
                    .background(Color(0xFFC62828)))
                Box(Modifier.size(8.dp).offset(y = (yDp - 3f).dp)
                    .background(Color(0xFFC62828), CircleShape))
            }
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = 52.dp, end = 6.dp)) {
                daySessions.forEach { p ->
                    val (lane, laneCount) = lanes[p.id] ?: (0 to 1)
                    val startMin = minuteOfDay(p.scheduledAt)
                    val yDp = (startMin / 60f) * HOUR_DP
                    val remaining = (1440 - startMin).coerceAtLeast(0)
                    val hDp = (minOf(p.durationMinutes, remaining) / 60f * HOUR_DP).coerceAtLeast(30f)
                    SessionBlock(p, titleOf(p), timeFmt,
                        modifier = Modifier.offset(x = maxWidth / 2 * lane / laneCount, y = yDp.dp)
                            .width(maxWidth / 2 / laneCount - 3.dp).height(hDp.dp),
                        showTime = true) { onBlock(p) }
                }
                dayTasks.forEach { t ->
                    val at = t.scheduledAt ?: return@forEach
                    val startMin = minuteOfDay(at)
                    val yDp = (startMin / 60f) * HOUR_DP
                    val remaining = (1440 - startMin).coerceAtLeast(0)
                    val hDp = (minOf(t.durationMinutes, remaining) / 60f * HOUR_DP).coerceAtLeast(30f)
                    TaskBlock(t.title, at, t.durationMinutes, timeFmt,
                        modifier = Modifier.offset(x = maxWidth / 2, y = yDp.dp)
                            .width(maxWidth / 2 - 3.dp).height(hDp.dp),
                        showTime = true, done = t.done, onClick = { })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutinesDialog(routines: List<RoutineEntity>,
                           projects: List<com.privacyhub.app.data.db.ProjectEntity>,
                           nodes: List<com.privacyhub.app.data.db.NodeEntity>,
                           onDismiss: () -> Unit) {
    val repo = repository()
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var proj by remember { mutableStateOf(projects.firstOrNull()?.id) }
    var node by remember { mutableStateOf<Long?>(null) }
    var days by remember { mutableStateOf(setOf(0, 2, 4)) }
    var startHour by remember { mutableIntStateOf(9) }
    var startMin by remember { mutableIntStateOf(0) }
    var dur by remember { mutableStateOf("25") }
    var target by remember { mutableStateOf("3") }
    var reminder by remember { mutableStateOf("15") }
    var colorSel by remember { mutableIntStateOf(0) }
    val swatches = listOf(0, 0xFF1976D2.toInt(), 0xFF2E7D32.toInt(), 0xFFC62828.toInt(),
        0xFFEF6C00.toInt(), 0xFF6A1B9A.toInt(), 0xFF00838F.toInt())
    val dayNames = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Routines") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                routines.forEach { r ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val dotColor = if (r.colorArgb != 0) Color(r.colorArgb) else Color(0xFF1976D2)
                                Box(Modifier.size(12.dp).background(dotColor, CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text(r.title, style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f))
                                Switch(checked = r.active, onCheckedChange = { on ->
                                    scope.launch { repo.saveRoutine(r.copy(active = on)) }
                                })
                            }
                            val h = r.startMinute / 60; val m = r.startMinute % 60
                            Text("${projects.firstOrNull { it.id == r.projectId }?.title ?: "?"} - " +
                                "starts %02d:%02d - ${r.durationMinutes}m - target ${r.weeklyTarget}/wk".format(h, m),
                                style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { scope.launch { repo.generatePlanned(r, System.currentTimeMillis()) } }) { Text("Generate") }
                                TextButton(onClick = { scope.launch { repo.deleteRoutine(r.id) } }) {
                                    Text("Delete", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("New routine", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = title, onValueChange = { title = it },
                    label = { Text("Routine name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = dur, onValueChange = { dur = it },
                        label = { Text("Minutes") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = target, onValueChange = { target = it },
                        label = { Text("Target/wk") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = reminder, onValueChange = { reminder = it },
                        label = { Text("Remind min") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Text("Days", style = MaterialTheme.typography.labelMedium)
                // FlowRow, not Row: seven day chips overflow a phone width in
                // a plain Row, hiding Fr/Sa/Su off-screen (persona-walk find).
                FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayNames.forEachIndexed { idx, d ->
                        FilterChip(selected = idx in days,
                            onClick = { days = if (idx in days) days - idx else days + idx },
                            label = { Text(d) })
                    }
                }
                Text("Starts at", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(6, 7, 8, 9, 10, 16, 17, 18, 19, 20, 21).forEach { h ->
                        FilterChip(selected = startHour == h, onClick = { startHour = h },
                            label = { Text("$h") })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0, 15, 30, 45).forEach { m ->
                        FilterChip(selected = startMin == m, onClick = { startMin = m },
                            label = { Text("%02d".format(m)) })
                    }
                }
                Text("Project", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    projects.take(3).forEach { p ->
                        FilterChip(selected = proj == p.id, onClick = { proj = p.id; node = null },
                            label = { Text(p.title, maxLines = 1) })
                    }
                }
                Text("Node", style = MaterialTheme.typography.labelMedium)
                nodes.filter { proj == null || it.projectId == proj }.take(8).forEach { n ->
                    FilterChip(selected = node == n.id, onClick = { node = n.id },
                        label = { Text(n.title, maxLines = 1) })
                }
                Text("Colour", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach { argb ->
                        val c = if (argb == 0) MaterialTheme.colorScheme.outlineVariant else Color(argb)
                        Box(Modifier.size(28.dp)
                            .then(if (colorSel == argb) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                            .background(c, CircleShape)
                            .clickable { colorSel = argb })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(enabled = proj != null, onClick = {
                    val pid = proj ?: return@Button
                    scope.launch {
                        val id = repo.saveRoutine(RoutineEntity(
                            title = title.ifBlank { "Study" }, projectId = pid, nodeId = node,
                            weekdays = days.sorted().joinToString(","),
                            durationMinutes = dur.toIntOrNull() ?: 25,
                            weeklyTarget = target.toIntOrNull() ?: 3,
                            reminderMinutes = reminder.toIntOrNull() ?: 0,
                            startMinute = startHour * 60 + startMin,
                            colorArgb = colorSel))
                        repo.routines.get(id)?.let { repo.generatePlanned(it, System.currentTimeMillis()) }
                    }
                    title = ""
                }, modifier = Modifier.fillMaxWidth()) { Text("Create routine") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** To-do list: add / check off / delete (with undo) / clear completed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodoSection(repo: com.privacyhub.app.data.repo.FocusMapRepository,
                        scope: kotlinx.coroutines.CoroutineScope,
                        snackbar: SnackbarHostState,
                        pickedNode: NodeEntity?, onAddTask: () -> Unit,
                                                onConsumePickedNode: () -> Unit,
                                                intraEnabled: Boolean = true, interEnabled: Boolean = false,
                                                onCreateTask: (String, Long?) -> Unit = { _, _ -> }) {
    // Intra mode keeps tasks local to Planner; inter mode treats Add as the
    // hub action that links a Mind Map node. Inter wins when both are on.
    val todos by repo.todos.observeAll().collectAsStateWithLifecycle(emptyList())
    val allNodes by repo.nodes.observeAll().collectAsStateWithLifecycle(emptyList())
    val nodeTitles = remember(allNodes) { allNodes.associate { it.id to it.title } }
    // My Projects switcher
    val projects by repo.projects.observeAll().collectAsStateWithLifecycle(emptyList())
    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
    var newProjectTitle by remember { mutableStateOf("") }
    var showProjectDialog by remember { mutableStateOf(false) }
    var showCreateMenu by remember { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
        var selectedTodoId by remember { mutableStateOf<Long?>(null) }
        var editingTodo by remember { mutableStateOf<TodoItemEntity?>(null) }
    // Add always responds: with a title it stashes it and opens the zen
    // picker (insert completes on pick); with no title it opens the picker
    // first and remembers the node, so the next Add (with a title) inserts
    // directly. Cancelling the picker keeps draft + pending state.
    var pendingTitle by rememberSaveable { mutableStateOf("") }
    var pendingNodeId by rememberSaveable { mutableStateOf(0L) }
    val pendingNode = allNodes.firstOrNull { it.id == pendingNodeId }
    LaunchedEffect(pickedNode?.id) {
        pickedNode?.let { node ->
            val t = pendingTitle
            if (t.isNotBlank()) {
                scope.launch { repo.todos.insert(TodoItemEntity(title = t, nodeId = node.id, projectId = selectedProjectId)) }
                pendingTitle = ""
                draft = ""
                pendingNodeId = 0L
            } else {
                pendingNodeId = node.id
            }
            onConsumePickedNode()
        }
    }
    fun add() {
        val t = draft.trim()
        if (pendingNodeId != 0L && t.isNotEmpty()) {
            val linkId = pendingNodeId
            scope.launch { repo.todos.insert(TodoItemEntity(title = t, nodeId = linkId, projectId = selectedProjectId)) }
            draft = ""
            pendingNodeId = 0L
            return
        }
        if (interEnabled) {
            // Inter mode: stash title; the picked node completes the insert.
            if (t.isNotEmpty()) pendingTitle = t
            onAddTask()
            return
        }
        // Intra mode: open the creation sheet instead of a plain quick-add.
        onCreateTask(draft.trim(), selectedProjectId)
        draft = ""
    }
    // null = My Projects list view; non-null = that project's detail view.
        val viewProject = projects.firstOrNull { it.id == selectedProjectId }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
            // Header: "My Projects" list title, or back arrow + project title inside a project.
                    if (viewProject == null) {
                        Text("My Projects", style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            IconButton(onClick = { selectedProjectId = null }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back to My Projects")
                            }
                            Text(viewProject.title, style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        }
                    }
                    val pn = if (interEnabled) pendingNode else null
        if (pn != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Node: ${pn.title}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = { pendingNodeId = 0L }) { Text("×") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (viewProject == null) {
                            // MY PROJECTS list: each project is a row; tap opens its tab.
                            projects.forEach { p ->
                                Row(Modifier.fillMaxWidth().clickable { selectedProjectId = p.id }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.title, style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f))
                                    Text("›", style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            val unscoped = todos.filter { it.projectId == null }
                                .sortedWith(compareBy({ it.done }, { -it.createdAt }))
                            if (unscoped.isNotEmpty()) {
                                Text("Tasks", style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                unscoped.forEach { item ->
                                    TodoRow(item, nodeTitle = null,
                                        onToggle = {
                                            scope.launch {
                                                repo.todos.update(item.copy(
                                                    done = !item.done,
                                                    completedAt = if (!item.done) System.currentTimeMillis() else 0L))
                                            }
                                        },
                                        onDelete = {
                                                                                    scope.launch {
                                                                                        repo.todos.deleteById(item.id)
                                                                                        // Undo snackbars must auto-dismiss: Material3 defaults an
                                                                                        // action-labelled snackbar to Indefinite.
                                                                                        val res = snackbar.showSnackbar("Task deleted", actionLabel = "Undo",
                                                                                            duration = SnackbarDuration.Short)
                                                                                        if (res == SnackbarResult.ActionPerformed) repo.todos.insert(item)
                                                                                    }
                                                                                },
                                        onClick = { selectedTodoId = item.id })
                                }
                            }
                            if (projects.isEmpty() && unscoped.isEmpty()) {
                                Text("No projects yet. Tap + to create your first project.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp))
                            }
                        } else {
                            // Project tab: task cards with title, details, deadline, date and subtasks.
                            val projectTasks = todos.filter { it.projectId == viewProject.id }
                                .sortedWith(compareBy({ it.done }, { -it.createdAt }))
                            if (projectTasks.isEmpty()) {
                                Text("No tasks yet. Tap + to create a task.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp))
                            } else {
                                projectTasks.forEach { item ->
                                    ProjectTaskCard(item,
                                        onToggle = {
                                            scope.launch {
                                                repo.todos.update(item.copy(
                                                    done = !item.done,
                                                    completedAt = if (!item.done) System.currentTimeMillis() else 0L))
                                            }
                                        },
                                        onSubtaskToggle = { idx ->
                                            scope.launch {
                                                repo.todos.update(item.copy(subtasks = toggleSubtaskJson(item.subtasks, idx)))
                                            }
                                        },
                                        onClick = { selectedTodoId = item.id })
                                }
                            }
                        }
                                                                        }
                                                }
                                                                        // Plus symbol: bottom-right. Opens the Create Task / Create Project menu.
                                                                                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                                                                                    FloatingActionButton(onClick = { showCreateMenu = true }) {
                                                                                        Icon(Icons.Default.Add, contentDescription = "Create")
                                                                                    }
                                                                                    DropdownMenu(expanded = showCreateMenu, onDismissRequest = { showCreateMenu = false }) {
                                                                                                    if (viewProject == null) {
                                                                                                        DropdownMenuItem(text = { Text("Create Task") },
                                                                                                            onClick = { showCreateMenu = false; add() })
                                                                                                        DropdownMenuItem(text = { Text("Create Project") },
                                                                                                            onClick = { showCreateMenu = false; showProjectDialog = true })
                                                                                                    } else {
                                                                                                        DropdownMenuItem(text = { Text("Create Task") },
                                                                                                            onClick = { showCreateMenu = false; add() })
                                                                                                    }
                                                                                                }
                                                                                }
                                                                                // Create Project: name the project, then the window navigates into it.
                                                                                if (showProjectDialog) {
                                                                                    AlertDialog(
                                                                                        onDismissRequest = { showProjectDialog = false },
                                                                                        title = { Text("Create Project", fontWeight = FontWeight.Bold) },
                                                                                        text = {
                                                                                            OutlinedTextField(value = newProjectTitle, onValueChange = { newProjectTitle = it },
                                                                                                placeholder = { Text("Project name") }, singleLine = true,
                                                                                                modifier = Modifier.fillMaxWidth())
                                                                                        },
                                                                                        confirmButton = {
                                                                                            TextButton(onClick = {
                                                                                                if (newProjectTitle.isNotBlank()) {
                                                                                                    scope.launch {
                                                                                                        val pid = repo.createProject(newProjectTitle.trim())
                                                                                                        selectedProjectId = pid
                                                                                                        newProjectTitle = ""
                                                                                                    }
                                                                                                }
                                                                                                showProjectDialog = false
                                                                                            }) { Text("Create") }
                                                                                        },
                                                                                        dismissButton = { TextButton(onClick = { showProjectDialog = false }) { Text("Cancel") } }
                                                                                    )
                                                                                }
                                                                            }

    // Todo detail bottom sheet: shows all task data on tap.
    val todoDetail = selectedTodoId?.let { id -> todos.firstOrNull { it.id == id } }
    if (todoDetail != null) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(onDismissRequest = { selectedTodoId = null }, sheetState = sheetState) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())) {
                Text(todoDetail.title, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (todoDetail.done) androidx.compose.ui.text.style.TextDecoration.LineThrough
                    else androidx.compose.ui.text.style.TextDecoration.None)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = todoDetail.done, onCheckedChange = {
                        scope.launch {
                            repo.todos.update(todoDetail.copy(
                                done = !todoDetail.done,
                                completedAt = if (!todoDetail.done) System.currentTimeMillis() else 0L))
                            selectedTodoId = null
                        }
                    })
                    Text(if (todoDetail.done) "Completed" else "Pending",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (todoDetail.done) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("Task details", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                todoDetail.scheduledAt?.let { startMs ->
                    Text("Date: ${SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(startMs))}",
                        style = MaterialTheme.typography.bodyMedium)
                    Text("Time: ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(startMs))}",
                        style = MaterialTheme.typography.bodyMedium)
                    if (todoDetail.durationMinutes > 0) {
                        Text("Duration: ${todoDetail.durationMinutes} min",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (todoDetail.repeatRule.isNotBlank()) {
                    Text("Repeat: ${repeatLabel(todoDetail.repeatRule)}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                }
                todoDetail.deadlineAt?.let { deadlineMs ->
                    Text("Deadline: ${SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(deadlineMs))}",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                }
                if (todoDetail.details.isNotBlank()) {
                    Text("Notes: ${todoDetail.details}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                }
                Text("Created: ${SimpleDateFormat("d MMM yyyy · h:mm a", Locale.getDefault()).format(Date(todoDetail.createdAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        editingTodo = todoDetail
                                        selectedTodoId = null
                                    }, modifier = Modifier.weight(1f)) {
                                        Text("Edit")
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            repo.todos.deleteById(todoDetail.id)
                                            selectedTodoId = null
                                            snackbar.showSnackbar("Task deleted")
                                        }
                                    }, modifier = Modifier.weight(1f)) {
                                        Text("Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                    TextButton(onClick = { selectedTodoId = null }, modifier = Modifier.weight(1f)) {
                                        Text("Close")
                                    }
                                }
                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }

                    // Edit sheet: same TaskCreateSheet pre-filled, updates the stored row.
                    editingTodo?.let { editing ->
                        TaskCreateSheet(
                            day = editing.scheduledAt ?: dayStartOf(System.currentTimeMillis()),
                            withDate = true,
                            initialTitle = "",
                            existing = editing,
                                        onUpdate = { updated ->
                                            scope.launch {
                                                repo.todos.update(updated)
                                                snackbar.showSnackbar("Task updated")
                                            }
                                            editingTodo = null
                                        },
                                        onDismiss = { editingTodo = null },
                                        onSave = { _, _, _, _, _, _, _, _, _, _, _ -> })
                    }
                }

                @Composable
                private fun TodoRow(item: TodoItemEntity, nodeTitle: String? = null,
                                    onToggle: () -> Unit, onDelete: () -> Unit,
                                    onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)
        .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = item.done, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f)) {
            Text(item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = if (item.done) androidx.compose.ui.text.style.TextDecoration.LineThrough
                    else androidx.compose.ui.text.style.TextDecoration.None),
                color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface)
            val taskMeta = buildList {
                item.scheduledAt?.let {
                    add(SimpleDateFormat("d MMM · h:mm a", Locale.getDefault()).format(Date(it)) +
                        if (item.durationMinutes > 0) " · ${item.durationMinutes}m" else "")
                }
                nodeTitle?.let { add("Node: $it") }
                                if (item.repeatRule.isNotBlank()) add(repeatLabel(item.repeatRule))
                            }.joinToString(" · ")
            if (taskMeta.isNotBlank()) Text(taskMeta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete task")
                }
            }
        }

        /**
         * Task card for a project tab: checkbox + title card, with details, deadline,
         * scheduled date/time, and checkable subtasks underneath.
         */
        @Composable
        private fun ProjectTaskCard(item: TodoItemEntity, onToggle: () -> Unit,
                                    onSubtaskToggle: (Int) -> Unit, onClick: () -> Unit) {
            val subtasks = decodeSubtasks(item.subtasks)
            val strike = TextDecoration.LineThrough
            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Column(Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = item.done, onCheckedChange = { onToggle() })
                        Text(item.title, style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (item.done) strike else null,
                            modifier = Modifier.weight(1f))
                    }
                    if (item.details.isNotBlank()) {
                        Text(item.details, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.deadlineAt != null) {
                        Text("Deadline: " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(item.deadlineAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error)
                    }
                    if (item.scheduledAt != null) {
                        Text(SimpleDateFormat("EEE, d MMM · HH:mm", Locale.getDefault()).format(Date(item.scheduledAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    subtasks.forEachIndexed { i, sub ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, top = 1.dp)) {
                            Checkbox(checked = sub.second, onCheckedChange = { onSubtaskToggle(i) },
                                modifier = Modifier.size(18.dp))
                            Text("— " + sub.first, style = MaterialTheme.typography.bodySmall,
                                textDecoration = if (sub.second) strike else null)
                        }
                    }
                }
            }
        }

/**
 * Task-only creation sheet (Google Calendar Tasks style): X close + Save on
 * top, "Add title" placeholder, All-day toggle + editable inline calendar
 * (expands when toggled on, collapses after a date is picked), a repeat row
 * that opens a "Does not repeat" options window, then the descriptive rows.
 * `withDate=false` => Save stores the task without a schedule.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskCreateSheet(day: Long, withDate: Boolean, initialTitle: String,
                            onSave: (String, Long, Boolean, Int, Int, Long, Boolean, String, String, Long, String) -> Unit,
                            onDismiss: () -> Unit,
                            existing: TodoItemEntity? = null,
                            onUpdate: (TodoItemEntity) -> Unit = {}) {
    val isEditing = existing != null
    var title by remember { mutableStateOf(existing?.title ?: initialTitle) }
    val existingAllDay = existing?.scheduledAt?.let { it == dayStartOf(it) } ?: true
    var selectedDay by remember { mutableLongStateOf(existing?.scheduledAt?.let { dayStartOf(it) } ?: day) }
    var allDay by remember { mutableStateOf(existingAllDay) }
    var timeHour by remember { mutableIntStateOf(existing?.scheduledAt?.let { minuteOfDay(it) / 60 } ?: 9) }
    var timeMinute by remember { mutableIntStateOf(existing?.scheduledAt?.let { minuteOfDay(it) % 60 } ?: 0) }
    var showTimePicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val is24 = remember { android.text.format.DateFormat.is24HourFormat(context) }
    var showMiniCal by remember { mutableStateOf(false) }
    var showAllDayCalDialog by remember { mutableStateOf(false) }
    val decoded = remember(existing?.repeatRule) {
        decodeRepeatRule(existing?.repeatRule ?: "", existing?.deadlineAt ?: day)
    }
    var repeatChoice by remember { mutableStateOf(if (isEditing) decoded.choice else "Does not repeat") }
    var showRepeatPicker by remember { mutableStateOf(false) }
    var showCustomRecurrence by remember { mutableStateOf(false) }
    var repeatEvery by remember { mutableStateOf(decoded.every) }
    var repeatUnit by remember { mutableStateOf(decoded.unit) }
    var selectedWeekdays by remember { mutableStateOf(decoded.weekdays) }
    var repeatEndType by remember { mutableStateOf(if (isEditing) decoded.endType else "Never") }
    var repeatEndDate by remember { mutableLongStateOf(decoded.endDate) }
    var repeatOccurrences by remember { mutableStateOf(decoded.occurrences) }
    var hasDeadline by remember { mutableStateOf(existing?.deadlineAt != null) }
    var reminderMinutes by remember { mutableStateOf(existing?.reminderMinutes ?: 0) }
    var showReminderPicker by remember { mutableStateOf(false) }
    var showDeadlineDialog by remember { mutableStateOf(false) }
    var deadlineDay by remember { mutableLongStateOf(existing?.deadlineAt ?: day) }
    var deadlineLabel by remember { mutableStateOf(
        existing?.deadlineAt?.let { SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(it)) } ?: "") }
    var showDetailsDialog by remember { mutableStateOf(false) }
        var detailsText by remember { mutableStateOf(existing?.details ?: "") }
    // Subtasks editor (the task card's Subtasks / Subtitles section).
    var subtaskDraft by remember { mutableStateOf("") }
    val subtaskItems = remember { mutableStateListOf<Pair<String, Boolean>>()
        .apply { addAll(decodeSubtasks(existing?.subtasks ?: "")) } }
    var showSubtasksDialog by remember { mutableStateOf(false) }
        // Task list membership (Google Calendar's list picker).
        val repo = repository()
        val scope = rememberCoroutineScope()
        val taskLists by repo.taskLists.observeAll().collectAsStateWithLifecycle(emptyList())
        var selectedListId by remember { mutableLongStateOf(existing?.listId ?: 1L) }
        var showListPicker by remember { mutableStateOf(false) }
    val saveEnabled = title.isNotBlank()
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)
            .verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
                Button(
                                                    enabled = saveEnabled,
                                                    onClick = {
                                                        val rule = encodeRepeatRule(repeatChoice, repeatEvery, repeatUnit,
                                                            selectedWeekdays, repeatEndType, repeatEndDate, repeatOccurrences)
                                                        val deadline = if (hasDeadline) dayStartOf(deadlineDay) else null
                                                        val start = dayStartOf(selectedDay) +
                                                            if (allDay) 0L else timeHour * 3600000L + timeMinute * 60000L
                                                        if (isEditing) {
                                                                                                                    onUpdate(existing.copy(
                                                                                                                        title = title.trim(),
                                                                                                                        scheduledAt = start,
                                                                                                                        durationMinutes = if (allDay) 0 else 25,
                                                                                                                        deadlineAt = deadline,
                                                                                                                        details = detailsText,
                                                                                                                        repeatRule = rule,
                                                                                                                                                                                        listId = selectedListId,
                                                                                                                                                                                        subtasks = encodeSubtasks(subtaskItems.toList())))
                                                                                                                                                                                } else {
                                                                                                                                                                                    onSave(title.trim(), selectedDay, allDay, timeHour, timeMinute,
                                                                                                                                                                                        deadlineDay, hasDeadline, detailsText, rule, selectedListId,
                                                                                                                                                                                        encodeSubtasks(subtaskItems.toList()))
                                                                                                                                                                                }
                                                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (saveEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                        contentColor = if (saveEnabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                ) {
                                    Text(if (isEditing) "Update" else "Save")
                                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Add title", style = MaterialTheme.typography.headlineSmall) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth())
            // Task-only creation sheet: Event/Birthday chips removed.
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.AccessAlarm, contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("All-day", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(Date(selectedDay)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.clickable { showAllDayCalDialog = true })
                                    }
                                    Switch(
                                                                            checked = allDay,
                                                                            onCheckedChange = { allDay = it })
                                                                    }
                                                // Timed start (hidden for all-day tasks).
                                                if (!allDay) {
                                                    Spacer(Modifier.height(8.dp))
                                                    Row(verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.clickable { showTimePicker = true }) {
                                                        Icon(Icons.Outlined.Schedule, contentDescription = null,
                                                            modifier = Modifier.size(20.dp),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Spacer(Modifier.width(12.dp))
                                                        Text("Starts at", style = MaterialTheme.typography.bodyMedium,
                                                            modifier = Modifier.weight(1f))
                                                        val timeLabel = if (is24) "%02d:%02d".format(timeHour, timeMinute)
                                                            else remember(timeHour, timeMinute) {
                                                                val h12 = if (timeHour % 12 == 0) 12 else timeHour % 12
                                                                val ap = if (timeHour < 12) "AM" else "PM"
                                                                "$h12:%02d $ap".format(timeMinute)
                                                            }
                                                        Text(timeLabel, style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Bold)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("▾", style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
            // Calendar popup on date-text tap (independent of switch state).
            if (showAllDayCalDialog) {
                AlertDialog(
                    onDismissRequest = { showAllDayCalDialog = false },
                    title = { Text("Select date", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            InlineMonthCalendar(
                                selectedDay = selectedDay,
                                onSelect = { picked ->
                                    selectedDay = picked
                                    showAllDayCalDialog = false
                                })
                        }
                    },
                    confirmButton = {
                                            TextButton(onClick = { showAllDayCalDialog = false }) { Text("Close") }
                                        })
                                }
                                // Time picker (timed tasks only): hour + minute wheels, AM/PM in 12h mode.
                                if (showTimePicker) {
                                    var pHour by remember { mutableIntStateOf(if (is24) timeHour else (if (timeHour % 12 == 0) 12 else timeHour % 12)) }
                                    var pMinuteIndex by remember { mutableIntStateOf(timeMinute / 5) }
                                    var pAm by remember { mutableStateOf(timeHour < 12) }
                                    AlertDialog(
                                        onDismissRequest = { showTimePicker = false },
                                        title = { Text("Start time", fontWeight = FontWeight.Bold) },
                                        text = {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                val hours = if (is24) (0..23).map { it } else (1..12).map { it }
                                                LazyColumn(Modifier.weight(1f).height(132.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                                    items(hours.size) { i ->
                                                        val h = hours[i]
                                                        val sel = h == pHour
                                                        Box(Modifier.fillMaxWidth()
                                                            .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                                RoundedCornerShape(8.dp))
                                                            .clickable { pHour = h }
                                                            .padding(vertical = 5.dp),
                                                            contentAlignment = Alignment.Center) {
                                                            Text(if (is24) "%02d".format(h) else "$h",
                                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                                        }
                                                    }
                                                }
                                                val minutes = (0..11).map { it * 5 }
                                                LazyColumn(Modifier.weight(1f).height(132.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                                    items(minutes.size) { i ->
                                                        val m = minutes[i]
                                                        val sel = i == pMinuteIndex
                                                        Box(Modifier.fillMaxWidth()
                                                            .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                                RoundedCornerShape(8.dp))
                                                            .clickable { pMinuteIndex = i }
                                                            .padding(vertical = 5.dp),
                                                            contentAlignment = Alignment.Center) {
                                                            Text("%02d".format(m),
                                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                                        }
                                                    }
                                                }
                                                if (!is24) {
                                                    Column(Modifier.width(48.dp)) {
                                                        listOf("AM", "PM").forEach { label ->
                                                            val isAm = label == "AM"
                                                            val sel = pAm == isAm
                                                            Box(Modifier.fillMaxWidth()
                                                                .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                                    RoundedCornerShape(8.dp))
                                                                .clickable { pAm = isAm }
                                                                .padding(vertical = 5.dp),
                                                                contentAlignment = Alignment.Center) {
                                                                Text(label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                                                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = {
                                                timeHour = if (is24) pHour else { val h = pHour % 12; if (pAm) h else h + 12 }
                                                timeMinute = pMinuteIndex * 5
                                                showTimePicker = false
                                            }) { Text("Set") }
                                        },
                                        dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { showRepeatPicker = true }) {
                Icon(Icons.Outlined.Event, contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(if (isEditing && repeatChoice == "Custom" && existing.repeatRule.isNotBlank())
                                        repeatLabel(existing.repeatRule) else repeatChoice,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f))
                Text("▾", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { showDeadlineDialog = true }) {
                Icon(Icons.Outlined.Schedule, contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Add deadline", style = MaterialTheme.typography.bodyMedium)
                    Text(deadlineLabel.ifEmpty { SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(deadlineDay)) },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.Event, contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Deadline date picker popup window.
            if (showDeadlineDialog) {
                AlertDialog(
                    onDismissRequest = { showDeadlineDialog = false },
                    title = { Text("Select date", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            InlineMonthCalendar(
                                selectedDay = deadlineDay,
                                onSelect = { picked ->
                                    deadlineDay = picked
                                    deadlineLabel = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(picked))
                                    hasDeadline = true
                                    showDeadlineDialog = false
                                })
                        }
                    },
                    confirmButton = {
                                            TextButton(onClick = { showDeadlineDialog = false }) { Text("Close") }
                                        })
                                }
                                // Reminder offset (only meaningful with a deadline set).
                                if (hasDeadline) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { showReminderPicker = true }) {
                                        Icon(Icons.Outlined.AccessAlarm, contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(12.dp))
                                        Text("Reminder", style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f))
                                        Text(if (reminderMinutes > 0) reminderLabel(reminderMinutes) else "Off",
                                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.width(4.dp))
                                        Text("▾", style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { showDetailsDialog = true }) {
                Icon(Icons.Outlined.Details, contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Add details", style = MaterialTheme.typography.bodyMedium)
                    Text(if (detailsText.isNotBlank()) detailsText else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Outlined.Event, contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Details text input dialog.
            if (showDetailsDialog) {
                AlertDialog(
                    onDismissRequest = { showDetailsDialog = false },
                    title = { Text("Details", fontWeight = FontWeight.Bold) },
                    text = {
                        OutlinedTextField(
                            value = detailsText,
                            onValueChange = { detailsText = it },
                            singleLine = false,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth().height(120.dp))
                    },
                    confirmButton = {
                                            TextButton(onClick = { showDetailsDialog = false }) { Text("Save") }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showDetailsDialog = false }) { Text("Cancel") }
                                        })
                                }
                                // Subtasks / Subtitles: added lines show checkable on the task card.
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showSubtasksDialog = true }) {
                                    Icon(Icons.Outlined.ListAlt, contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Subtasks", style = MaterialTheme.typography.bodyMedium)
                                        Text(if (subtaskItems.isEmpty()) "None" else "${subtaskItems.size} added",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (showSubtasksDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showSubtasksDialog = false },
                                        title = { Text("Subtasks", fontWeight = FontWeight.Bold) },
                                        text = {
                                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                                subtaskItems.toList().forEachIndexed { i, sub ->
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text("— ${sub.first}", style = MaterialTheme.typography.bodyMedium,
                                                            modifier = Modifier.weight(1f))
                                                        IconButton(onClick = { subtaskItems.removeAt(i) }) {
                                                            Icon(Icons.Filled.Close, contentDescription = "Remove subtask",
                                                                modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.height(8.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    OutlinedTextField(value = subtaskDraft, onValueChange = { subtaskDraft = it },
                                                        placeholder = { Text("Add a subtask") }, singleLine = true,
                                                        modifier = Modifier.weight(1f))
                                                    Spacer(Modifier.width(8.dp))
                                                    TextButton(enabled = subtaskDraft.isNotBlank(), onClick = {
                                                        subtaskItems.add(subtaskDraft.trim() to false)
                                                        subtaskDraft = ""
                                                    }) { Text("Add") }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = { showSubtasksDialog = false }) { Text("Done") }
                                        })
                                }
            // Reminder offset picker: Off / 10m / 30m / 1h / 1d before the deadline.
                        if (showReminderPicker) {
                            val options = listOf(0 to "Off", 10 to "10 minutes before", 30 to "30 minutes before",
                                60 to "1 hour before", 1440 to "1 day before")
                            AlertDialog(
                                onDismissRequest = { showReminderPicker = false },
                                title = { Text("Reminder", fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        options.forEach { (minutes, label) ->
                                            Row(Modifier.fillMaxWidth()
                                                .clickable { reminderMinutes = minutes; showReminderPicker = false }
                                                .padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(selected = reminderMinutes == minutes, onClick = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showReminderPicker = false }) { Text("Close") }
                                })
                        }
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { showListPicker = true }) {
                            val currentListName = taskLists.firstOrNull { it.id == selectedListId }?.name ?: "My Tasks"
                            Icon(Icons.Outlined.ListAlt, contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("List", style = MaterialTheme.typography.bodyMedium)
                                Text(currentListName, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("▾", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // Task list picker: choose a list, or create a new one inline.
                        if (showListPicker) {
                            var newListName by remember { mutableStateOf("") }
                            AlertDialog(
                                onDismissRequest = { showListPicker = false },
                                title = { Text("Task list", fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(Modifier.verticalScroll(rememberScrollState())) {
                                        taskLists.forEach { list ->
                                            Row(Modifier.fillMaxWidth()
                                                .clickable { selectedListId = list.id; showListPicker = false }
                                                .padding(vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(selected = selectedListId == list.id, onClick = null)
                                                Spacer(Modifier.width(8.dp))
                                                Box(Modifier.size(10.dp).background(Color(list.colorArgb), CircleShape))
                                                Spacer(Modifier.width(8.dp))
                                                Text(list.name, style = MaterialTheme.typography.bodyLarge)
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        HorizontalDivider()
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(value = newListName, onValueChange = { newListName = it },
                                                placeholder = { Text("New list name") }, singleLine = true,
                                                modifier = Modifier.weight(1f))
                                            Spacer(Modifier.width(8.dp))
                                            TextButton(enabled = newListName.isNotBlank(), onClick = {
                                                scope.launch {
                                                    val id = repo.taskLists.insert(
                                                        TaskListEntity(name = newListName.trim()))
                                                    selectedListId = id
                                                    newListName = ""
                                                }
                                            }) { Text("Create") }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showListPicker = false }) { Text("Close") }
                                })
                        }
        }
    }

    if (showCustomRecurrence) {
        CustomRecurrencePicker(
            onDone = { every, unit, weekdays, endType, endDate, occurrences ->
                repeatEvery = every
                repeatUnit = unit
                selectedWeekdays = weekdays
                repeatEndType = endType
                repeatEndDate = endDate
                repeatOccurrences = occurrences
                repeatChoice = buildCustomLabel(every, unit, weekdays, endType, endDate, occurrences)
                showCustomRecurrence = false
            },
            onCancel = { showCustomRecurrence = false },
            initialEvery = repeatEvery,
            initialUnit = repeatUnit,
            initialWeekdays = selectedWeekdays,
            initialEndType = repeatEndType,
            initialEndDate = repeatEndDate,
            initialOccurrences = repeatOccurrences)
    } else if (showRepeatPicker) {
        val options = listOf("Does not repeat", "Every day", "Every week", "Every month", "Every year", "Custom")
        AlertDialog(
            onDismissRequest = { showRepeatPicker = false },
            title = { Text("Repeat", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    options.forEach { opt ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (opt == "Custom") {
                                showRepeatPicker = false
                                showCustomRecurrence = true
                            } else {
                                repeatChoice = opt
                                showRepeatPicker = false
                            }
                        }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = repeatChoice == opt, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(opt, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRepeatPicker = false }) { Text("Close") }
            })
    }
}

/**
 * Builds a human-readable label for a custom repeat rule.
 */
private fun buildCustomLabel(every: Int, unit: String, weekdays: BooleanArray,
                             endType: String, endDate: Long, occurrences: Int): String {
    val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val chosen = dayNames.indices.filter { weekdays[it] }.joinToString { dayNames[it] }
    val base = "Every $every $unit" + (if (chosen.isNotBlank()) " on $chosen" else "")
    val end = if (endType == "On") " until ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(endDate))}"
        else if (endType == "After") " ($occurrences occurrence${if (occurrences > 1) "s" else ""})"
        else ""
    return base + end
}

/**
 * Full-featured custom recurrence picker (Google Calendar style): repeats-every
 * number + unit, weekday selection, and end-condition (Never / On date / After N).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRecurrencePicker(initialEvery: Int, initialUnit: String, initialWeekdays: BooleanArray,
                                   initialEndType: String, initialEndDate: Long, initialOccurrences: Int,
                                   onDone: (Int, String, BooleanArray, String, Long, Int) -> Unit,
                                   onCancel: () -> Unit) {
    var every by remember { mutableStateOf(initialEvery) }
    var unit by remember { mutableStateOf(initialUnit) }
    var weekdays by remember { mutableStateOf(initialWeekdays.copyOf()) }
    var endType by remember { mutableStateOf(initialEndType) }
    var endDate by remember { mutableLongStateOf(initialEndDate) }
    var occurrences by remember { mutableStateOf(initialOccurrences) }
    var showEndCal by remember { mutableStateOf(false) }
    val unitOptions = listOf("Day", "Week", "Month", "Year")

    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("←", style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.clickable { onCancel() })
                Text("Custom recurrence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(16.dp))
                // Repeats every
                Text("Repeats every", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = every.toString(),
                        onValueChange = { it.toIntOrNull()?.let { every = it.coerceAtLeast(1) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                }
                // Inline unit selector (chips)
                Row(Modifier.fillMaxWidth()) {
                    unitOptions.forEach { u ->
                        val selected = unit == u
                        Box(Modifier.weight(1f)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(8.dp))
                            .clickable { unit = u },
                            contentAlignment = Alignment.Center) {
                            Text(u, style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center)
                        }
                        if (u != unitOptions.last()) Spacer(Modifier.width(4.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                // Repeats on
                Text("Repeats on", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    val dayLabels = listOf("S", "M", "T", "W", "T", "F", "S")
                    dayLabels.indices.forEach { i ->
                        val sel = weekdays[i]
                        Box(Modifier.weight(1f).size(36.dp)
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                CircleShape)
                            .clickable { weekdays[i] = !weekdays[i] },
                            contentAlignment = Alignment.Center) {
                            Text(dayLabels[i], style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center)
                        }
                        if (i < dayLabels.lastIndex) Spacer(Modifier.width(4.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                // Ends
                Text("Ends", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = endType == "Never", onClick = { endType = "Never" })
                    Spacer(Modifier.width(8.dp))
                    Text("Never", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { endType = "On" }) {
                    RadioButton(selected = endType == "On", onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("On", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    Text(SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(endDate)),
                        style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { showEndCal = true }) {
                        Icon(Icons.Outlined.Event, contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { endType = "After" }) {
                    RadioButton(selected = endType == "After", onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text("After", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = occurrences.toString(),
                        onValueChange = { it.toIntOrNull()?.let { occurrences = it.coerceAtLeast(1) } },
                        singleLine = true,
                        modifier = Modifier.width(60.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("occurrence${if (occurrences > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodyMedium)
                }
                // End date calendar
                if (endType == "On" && showEndCal) {
                    Spacer(Modifier.height(12.dp))
                    InlineMonthCalendar(selectedDay = endDate, onSelect = { picked ->
                        endDate = picked
                        showEndCal = false
                    })
                }
                Spacer(Modifier.height(16.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDone(every, unit, weekdays, endType, endDate, occurrences)
            }) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

/**
 * Compact month calendar used inside the task creation sheet: month/year
 * header with arrows, Mo..Su grid, selected day circled. Tapping a day
 * selects it and collapses back into the sheet row.
 */
@Composable
private fun InlineMonthCalendar(selectedDay: Long, onSelect: (Long) -> Unit) {
    var anchor by remember { mutableLongStateOf(selectedDay) }
    val cal = Calendar.getInstance()
    Column(Modifier.fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
        .padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                cal.timeInMillis = anchor
                cal.add(Calendar.MONTH, -1)
                anchor = dayStartOf(cal.timeInMillis)
            }) { Text("<", style = MaterialTheme.typography.titleLarge) }
            Text(SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(anchor)),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                cal.timeInMillis = anchor
                cal.add(Calendar.MONTH, 1)
                anchor = dayStartOf(cal.timeInMillis)
            }) { Text(">", style = MaterialTheme.typography.titleLarge) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { d ->
                Text(d, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        val monthStart = Calendar.getInstance().apply { timeInMillis = anchor }
        monthStart.set(Calendar.DAY_OF_MONTH, 1)
        val firstWeekdayMondayIndex = mondayIndex(monthStart.timeInMillis)
        val daysInMonth = monthStart.getActualMaximum(Calendar.DAY_OF_MONTH)
        val today = dayStartOf(System.currentTimeMillis())
        var dayNum = 1
        for (row in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    if (cellIndex >= firstWeekdayMondayIndex && dayNum <= daysInMonth) {
                        val dayTs = Calendar.getInstance().apply {
                            timeInMillis = monthStart.timeInMillis
                            set(Calendar.DAY_OF_MONTH, dayNum)
                        }.timeInMillis
                        val isSelected = dayStartOf(dayTs) == dayStartOf(selectedDay)
                        val isToday = dayStartOf(dayTs) == today
                        Box(Modifier.weight(1f).padding(2.dp)
                            .size(32.dp)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                else Color.Transparent,
                                CircleShape)
                            .clickable { onSelect(dayStartOf(dayTs)) },
                            contentAlignment = Alignment.Center) {
                            Text("$dayNum",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface)
                        }
                        dayNum++
                    } else {
                        Spacer(Modifier.weight(1f).size(32.dp))
                    }
                }
            }
        }
    }
}

/**
 * Shown when both Planner modes are off. Intra = self-contained planner,
 * Inter = linked hub; with neither on, Planner holds no usable role.
 */
@Composable
private fun PlannerBlockedPanel() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Planner is off",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Turn on Intra-operability or Inter-operability in Settings > Planner to use this section.",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
