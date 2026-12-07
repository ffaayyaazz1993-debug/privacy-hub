package com.privacyhub.app.domain.pomodoro

import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.data.db.CustomTimerEntity
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.PomodoroMarkEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * One shared clock for every timer card. No per-timer coroutine or polling loop:
 * Room emits on state changes and this ticker supplies the current timestamp.
 */
object MultiTimerMonitor {
    data class TimerRow(
        val id: Long,
        val name: String,
        val projectId: Long,
        val nodeId: Long,
        val nodeTitle: String,
        val projectName: String,
        val mode: TimerType,
        val sessionType: SessionType,
        val status: String,
        val display: String,
        val progress: Float,
        val laps: List<Long>,
        val profileId: Long = 0L,
        val profileName: String? = null,
        // Raw seconds since the session started, so a card dial can draw
        // its two hands exactly like the profile screen's dial does.
        val elapsedSeconds: Long = 0L,
        // Seconds left on the countdown (planned - elapsed), 0 for open-ended
        // stopwatches. A card dial draws countdown timers (Descent focus,
        // short break) off this, so the card mirrors the profile dial.
        val remainingSeconds: Long = 0L,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repo: FocusMapRepository get() = FocusMapApplication.instance.repository
    val manager: FocusSessionManager by lazy { FocusSessionManager(repo) }
    private val gson = Gson()

    private val tick = MutableStateFlow(System.currentTimeMillis())

    // Sessions the marks writer evaluates each tick. Kept warm from the same
    // observeActiveTimers flow the rows use, so the writer never polls Room.
    @Volatile private var activeForMarks: List<FocusSessionEntity> = emptyList()
    // Last block index already handed to the DAO per session. A hint only -
    // the unique index in the table is what actually prevents duplicates
    // after a process restart mid-session.
    private val marksRecorded = mutableMapOf<Long, Int>()

    init {
        scope.launch {
            repo.sessions.observeActiveTimers().collect { activeForMarks = it }
        }
        scope.launch {
            while (isActive) {
                delay(1000)
                val now = System.currentTimeMillis()
                tick.value = now
                recordPomodoroMarks(now)
            }
        }
    }

    /**
     * The live counter: every time a running Ascent/Descent session crosses
     * another full focus block, that block is recorded as a finished
     * Pomodoro (1 finished at 25 min, 2 at 50, ...). POMODORO chains and
     * INTERVAL sessions cycle on their own phases and are skipped - their
     * rounds already are the counter.
     */
    private suspend fun recordPomodoroMarks(now: Long) {
        for (s in activeForMarks) {
            if (s.timerType == TimerType.POMODORO || s.timerType == TimerType.INTERVAL) continue
            val cfg = runCatching {
                if (s.configJson.isBlank()) TimerConfig() else gson.fromJson(s.configJson, TimerConfig::class.java)
            }.getOrNull() ?: TimerConfig()
            val block = PomodoroCounter.resolveBlockSeconds(cfg.workSeconds, s.plannedDurationSeconds)
            if (block <= 0) continue
            val elapsed = TimerMath.elapsedSeconds(s, now)
            val done = PomodoroCounter.completedBlocks(elapsed, block)
            val known = marksRecorded[s.id] ?: 0
            if (done <= known) continue
            val effectiveStart = now - elapsed * 1000L
            val fresh = (known + 1..done).map { i ->
                PomodoroMarkEntity(
                    sessionId = s.id,
                    blockIndex = i,
                    completedAt = effectiveStart + i.toLong() * block * 1000L,
                    blockSeconds = block,
                )
            }
            runCatching { repo.pomodoroMarks.insertAll(fresh) }
            marksRecorded[s.id] = done
        }
    }

    val rows: StateFlow<List<TimerRow>> =
        combine(repo.sessions.observeActiveTimers(), repo.observeCustomTimers(), tick) { list, profiles, now ->
            val profilesById = profiles.associateBy { it.id }
            list.map { rowFor(it, now, profilesById) }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private suspend fun rowFor(s: FocusSessionEntity, now: Long,
                               profilesById: Map<Long, CustomTimerEntity>): TimerRow {
        val node = runCatching { repo.nodes.get(s.nodeId) }.getOrNull()
        val project = runCatching { repo.projects.get(s.projectId) }.getOrNull()
        val profile = if (s.profileId != 0L) profilesById[s.profileId] else null
        val cfg = runCatching {
            if (s.configJson.isBlank()) TimerConfig() else gson.fromJson(s.configJson, TimerConfig::class.java)
        }.getOrNull() ?: TimerConfig()
        val openEnded = s.timerType == TimerType.STOPWATCH || s.plannedDurationSeconds <= 0
        val elapsed = TimerMath.elapsedSeconds(s, now)
        // A countdown session's card dial must read the REMAINING seconds, the
        // same value the profile screen's dial sweeps down from; stopwatch
        // sessions stay on elapsed.
        val remaining = if (openEnded) elapsed else Pomodoro.remainingSeconds(s, now)
        val (display, progress) = when (s.timerType) {
            TimerType.STOPWATCH -> TimerMath.displayHms(elapsed) to 0f
            TimerType.INTERVAL -> {
                val st = TimerMath.intervalState(s, now, cfg)
                val total = cfg.preparationSeconds + cfg.workSeconds * cfg.rounds +
                    cfg.restSeconds * (cfg.rounds - 1)
                TimerMath.displayHms(st.remaining) to
                    (if (total > 0) st.totalElapsed.toFloat() / total else 0f)
            }
            else -> {
                val rem = Pomodoro.remainingSeconds(s, now)
                TimerMath.displayHms(if (openEnded) elapsed else rem) to Pomodoro.progress(s, now)
            }
        }
        val laps = runCatching {
            if (s.lapsJson.isBlank()) emptyList()
            else gson.fromJson(s.lapsJson, Array<Long>::class.java)?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
        return TimerRow(
            id = s.id,
            name = s.name.ifBlank { profile?.name ?: TimerMath.label(s.timerType) },
            projectId = s.projectId, nodeId = s.nodeId,
            nodeTitle = node?.title ?: "Node ${s.nodeId}",
            projectName = project?.title ?: "Project ${s.projectId}",
            mode = s.timerType, sessionType = s.type, status = s.status.name,
            display = display, progress = progress.coerceIn(0f, 1f), laps = laps,
            profileId = s.profileId,
            profileName = profile?.name,
            elapsedSeconds = elapsed,
            remainingSeconds = remaining,
        )
    }
}
