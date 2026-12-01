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

    /** Multi-timer start: independent instances, but one live timer per profile. */
    suspend fun startTimer(name: String, projectId: Long, nodeId: Long, type: SessionType,
                           plannedSeconds: Int, timerType: TimerType = TimerType.POMODORO,
                           configJson: String = "", profileId: Long = 0L): Long {
        // Restarting the same profile must retire its previous timer(s) first,
        // otherwise each Start tap leaks another RUNNING row and the dashboard
        // keeps showing a stale PAUSED timer that never restarts.
        if (profileId != 0L) {
            repo.sessions.getActiveTimersForProfile(profileId).forEach { stop(it) }
        }
        val now = System.currentTimeMillis()
        val id = repo.sessions.insert(
            FocusSessionEntity(
                projectId = projectId, nodeId = nodeId, type = type,
                startTimestamp = now, plannedDurationSeconds = plannedSeconds,
                status = SessionStatus.RUNNING, accumulatedSeconds = 0, resumeTimestamp = now,
                timerType = timerType, configJson = configJson, activeSeconds = 0, pausedSeconds = 0,
                name = name.ifBlank { TimerMath.label(timerType) }, profileId = profileId,
                createdAt = now, updatedAt = now,
            )
        )
        if (type == SessionType.FOCUS && timerType != TimerType.STOPWATCH) runCatching {
            repo.activateForPomodoro(id, projectId, nodeId, plannedSeconds * 1000L)
        }
        return id
    }

    /** Link or unlink a timer instance with a saved focus profile. */
    suspend fun linkProfile(sessionId: Long, profile: com.privacyhub.app.data.db.CustomTimerEntity?) {
        val s = timer(sessionId) ?: return
        repo.sessions.update(s.copy(
            profileId = profile?.id ?: 0L,
            name = profile?.name ?: TimerMath.label(s.timerType),
            updatedAt = System.currentTimeMillis(),
        ))
    }

    suspend fun activeTimers(): List<FocusSessionEntity> = repo.sessions.getActiveTimers()
    fun observeActiveTimers() = repo.sessions.observeActiveTimers()

    private suspend fun timer(id: Long): FocusSessionEntity? = repo.sessions.get(id)

    suspend fun pauseTimer(id: Long) { timer(id)?.let { pause(it); runCatching { repo.setPauseBehaviour(id, true) } } }
    suspend fun resumeTimer(id: Long) { timer(id)?.let { resume(it); runCatching { repo.setPauseBehaviour(id, false) } } }

    suspend fun stopTimer(id: Long) {
        val s = timer(id) ?: return
        stop(s)
        runCatching { repo.releaseForPomodoro(id) }
        timer(id)?.let { repo.sessions.update(it.copy(updatedAt = System.currentTimeMillis())) }
    }

    /** Reset keeps the same timer ID and row; elapsed history stays in analytics. */
    suspend fun resetTimer(id: Long) {
        val s = timer(id) ?: return
        if (s.status != SessionStatus.RUNNING && s.status != SessionStatus.PAUSED) return
        val now = System.currentTimeMillis()
        repo.sessions.update(s.copy(status = SessionStatus.PAUSED, accumulatedSeconds = 0,
            resumeTimestamp = null, pauseTimestamp = null, startTimestamp = now,
            activeSeconds = 0, pausedSeconds = 0, lapsJson = "", updatedAt = now))
    }

    suspend fun completeTimer(id: Long, ranToEnd: Boolean = true) {
        val s = timer(id) ?: return
        complete(s, ranToEnd)
        runCatching { repo.releaseForPomodoro(id) }
    }

    suspend fun deleteTimer(id: Long) {
        runCatching { repo.releaseForPomodoro(id) }
        repo.sessions.deleteById(id)
    }

    suspend fun lapTimer(id: Long) {
        val s = timer(id) ?: return
        if (s.status != SessionStatus.RUNNING) return
        val list = ArrayList<Long>()
        if (s.lapsJson.isNotBlank()) runCatching {
            list.addAll(com.google.gson.Gson().fromJson(s.lapsJson, Array<Long>::class.java)?.toList() ?: emptyList())
        }
        list.add(Pomodoro.elapsedSeconds(s, System.currentTimeMillis()))
        repo.sessions.update(s.copy(lapsJson = com.google.gson.Gson().toJson(list),
            updatedAt = System.currentTimeMillis()))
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
