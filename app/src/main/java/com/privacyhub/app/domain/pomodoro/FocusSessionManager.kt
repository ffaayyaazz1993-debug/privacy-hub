package com.privacyhub.app.domain.pomodoro

import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType

/** All timer state transitions. The active session lives in Room, not memory. */
class FocusSessionManager(private val repo: FocusMapRepository) {

    suspend fun active(): FocusSessionEntity? = repo.sessions.getActive()

    suspend fun start(projectId: Long, nodeId: Long, type: SessionType, plannedSeconds: Int,
                      timerType: TimerType = TimerType.POMODORO, configJson: String = ""): Long {
        active()?.let { stop(it) }
        val now = System.currentTimeMillis()
        val id = repo.sessions.insert(
            FocusSessionEntity(
                projectId = projectId, nodeId = nodeId, type = type,
                startTimestamp = now, plannedDurationSeconds = plannedSeconds,
                status = SessionStatus.RUNNING, accumulatedSeconds = 0, resumeTimestamp = now,
                timerType = timerType, configJson = configJson, activeSeconds = 0, pausedSeconds = 0,
            )
        )
        // Existing timer owns timing; Detox is a best-effort side effect and can
        // never break the Pomodoro session if the Detox tables are unavailable.
        if (type == SessionType.FOCUS && timerType != TimerType.STOPWATCH) runCatching {
            repo.activateForPomodoro(id, projectId, nodeId, plannedSeconds * 1000L)
        }
        return id
    }

    suspend fun pause(s: FocusSessionEntity) {
        if (s.status != SessionStatus.RUNNING) return
        val now = System.currentTimeMillis()
        val banked = Pomodoro.elapsedSeconds(s, now)
        repo.sessions.update(s.copy(status = SessionStatus.PAUSED, accumulatedSeconds = banked,
            resumeTimestamp = null, pauseTimestamp = now, activeSeconds = banked))
        if (s.type == SessionType.FOCUS) runCatching {
            val p = repo.resolveDetoxProfile(s.projectId, s.nodeId)
            if (p?.pauseBehaviour == "SUSPEND") repo.setPauseBehaviour(s.id, suspend = true)
        }
    }

    suspend fun resume(s: FocusSessionEntity) {
        if (s.status != SessionStatus.PAUSED) return
        val now = System.currentTimeMillis()
        val paused = s.pauseTimestamp?.let { (now - it).coerceAtLeast(0) } ?: 0L
        repo.sessions.update(s.copy(status = SessionStatus.RUNNING, resumeTimestamp = now,
            pauseTimestamp = null, pausedSeconds = s.pausedSeconds + paused / 1000))
        if (s.type == SessionType.FOCUS) runCatching {
            val p = repo.resolveDetoxProfile(s.projectId, s.nodeId)
            if (p?.pauseBehaviour == "SUSPEND") repo.setPauseBehaviour(s.id, suspend = false)
        }
    }

    suspend fun restart(s: FocusSessionEntity) {
        val now = System.currentTimeMillis()
        repo.sessions.update(s.copy(status = SessionStatus.RUNNING, accumulatedSeconds = 0, resumeTimestamp = now,
            startTimestamp = now, endTimestamp = null, pauseTimestamp = null, pausedSeconds = 0, activeSeconds = 0))
    }

    /** Abandon: record partial time invested, but do not count a completed session. */
    suspend fun stop(s: FocusSessionEntity) {
        if (s.status == SessionStatus.COMPLETED || s.status == SessionStatus.STOPPED) return
        val now = System.currentTimeMillis()
        val actual = Pomodoro.elapsedSeconds(s, now).toInt()
        repo.sessions.update(s.copy(status = SessionStatus.STOPPED, endTimestamp = now, actualDurationSeconds = actual,
            resumeTimestamp = null, pauseTimestamp = null, activeSeconds = actual.toLong()))
        if (s.type == SessionType.FOCUS) runCatching { repo.releaseForPomodoro(s.id) }
        if (s.type == SessionType.FOCUS && actual > 0) recordPartialFocus(s.nodeId, actual.toLong())
    }

    suspend fun skip(s: FocusSessionEntity) {
        val now = System.currentTimeMillis()
        val actual = Pomodoro.elapsedSeconds(s, now).toInt()
        repo.sessions.update(s.copy(status = SessionStatus.SKIPPED, endTimestamp = now, actualDurationSeconds = actual,
            resumeTimestamp = null, pauseTimestamp = null, activeSeconds = actual.toLong()))
        if (s.type == SessionType.FOCUS) runCatching { repo.releaseForPomodoro(s.id) }
    }

    /** Finish: ranToEnd=true means the countdown reached zero (actual = planned). */
    suspend fun complete(s: FocusSessionEntity, ranToEnd: Boolean) {
        if (s.status == SessionStatus.COMPLETED) return
        val now = System.currentTimeMillis()
        val actual = if (ranToEnd) s.plannedDurationSeconds else Pomodoro.elapsedSeconds(s, now).toInt()
        val finished = s.copy(status = SessionStatus.COMPLETED, endTimestamp = now, actualDurationSeconds = actual,
            accumulatedSeconds = actual.toLong(), resumeTimestamp = null, pauseTimestamp = null, activeSeconds = actual.toLong())
        if (s.type == SessionType.FOCUS) {
            runCatching { repo.releaseForPomodoro(s.id) }
            repo.completeFocusSession(finished)
        } else repo.sessions.update(finished)
    }

    private suspend fun recordPartialFocus(nodeId: Long, seconds: Long) {
        val node = repo.nodes.get(nodeId) ?: return
        val status = if (node.status == NodeStatus.NOT_STARTED) NodeStatus.IN_PROGRESS else node.status
        repo.nodes.updateStats(node.id, node.completedSessions, node.totalFocusSeconds + seconds, status.name, System.currentTimeMillis())
    }

    /** Decide and start the break that follows a completed focus session. */
    suspend fun startFollowingBreak(focus: FocusSessionEntity) {
        val settings = repo.settings.get() ?: com.privacyhub.app.data.db.UserSettingsEntity()
        val count = repo.sessions.completedFocusCount()
        val long = settings.longBreakInterval > 0 && count % settings.longBreakInterval == 0
        val type = if (long) SessionType.LONG_BREAK else SessionType.SHORT_BREAK
        val dur = if (long) settings.longBreakSeconds else settings.shortBreakSeconds
        start(focus.projectId, focus.nodeId, type, dur)
    }
}
