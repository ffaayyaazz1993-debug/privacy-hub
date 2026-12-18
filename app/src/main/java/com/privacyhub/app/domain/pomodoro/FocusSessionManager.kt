package com.privacyhub.app.domain.pomodoro

import com.privacyhub.app.data.db.CustomTimerEntity
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.PomodoroMarkEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.detox.DetoxSource
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.google.gson.Gson

/** All timer state transitions. The active session lives in Room, not memory. */
class FocusSessionManager(private val repo: FocusMapRepository) {
    private val gson = Gson()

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
        if (type == SessionType.FOCUS) runCatching {
                    // Detox arms at start only when the user switched it on (profile
                    // toggle or the sheet shield choice). OFF means no block at all -
                    // never resolve a chain the user did not ask for.
                    val cfg = gson.fromJson(configJson, TimerConfig::class.java)
                    if (cfg?.detoxEnabled == true) {
                        val chosen = cfg.detoxProfileId?.takeIf { it != 0L }
                        repo.activateForPomodoro(id, projectId, nodeId, plannedSeconds * 1000L, chosen)
                    }
                }
        return id
    }

    /** Multi-timer start: independent instances, but one live timer per profile. */
    suspend fun startTimer(name: String, projectId: Long, nodeId: Long, type: SessionType,
                               plannedSeconds: Int, timerType: TimerType = TimerType.POMODORO,
                               configJson: String = "", profileId: Long = 0L,
                               todoId: Long? = null): Long {
        // Restarting the same profile must retire its previous timer(s) first,
        // otherwise each Start tap leaks another RUNNING row and the dashboard
        // keeps showing a stale PAUSED timer that never restarts.
        if (profileId != 0L) {
            repo.sessions.getActiveTimersForProfile(profileId).forEach { stop(it) }
        }
        // Mind-map starts carry no profile, so the retire above never ran and each
        // Start tap on the node sheet leaked another RUNNING row for the node.
        // Retire this node's previous UNLINKED timers only: a profile timer on the
        // same node is an independent clock and must never be stopped from here.
        if (profileId == 0L) {
            activeTimers().filter { it.nodeId == nodeId && it.profileId == 0L }.forEach { stop(it) }
        }
        val now = System.currentTimeMillis()
        val id = repo.sessions.insert(
            FocusSessionEntity(
                projectId = projectId, nodeId = nodeId, type = type,
                startTimestamp = now, plannedDurationSeconds = plannedSeconds,
                status = SessionStatus.RUNNING, accumulatedSeconds = 0, resumeTimestamp = now,
                timerType = timerType, configJson = configJson, activeSeconds = 0, pausedSeconds = 0,
                name = name.ifBlank { TimerMath.label(timerType) }, profileId = profileId,
                                todoId = todoId,
                                createdAt = now, updatedAt = now,
            )
        )
        if (type == SessionType.FOCUS) runCatching {
                    // Detox arms at start only when the user switched it on (profile
                    // toggle or the sheet shield choice). OFF means no block at all -
                    // never resolve a chain the user did not ask for.
                    val cfg = gson.fromJson(configJson, TimerConfig::class.java)
                    if (cfg?.detoxEnabled == true) {
                        val chosen = cfg.detoxProfileId?.takeIf { it != 0L }
                        repo.activateForPomodoro(id, projectId, nodeId, plannedSeconds * 1000L, chosen)
                    }
                }
        return id
    }

    /** End timestamp for a mid-session detox activation. The timer is the
         *  master clock: the block ends at (session effective start + profile
         *  duration), so switching detox on after 5 elapsed minutes of a
         *  25-minute profile blocks for 20 minutes, not 25. Elapsed is
         *  pause-aware. 0 = no resolvable profile / window already passed. */
        private suspend fun alignedDetoxEndsAt(s: FocusSessionEntity, explicitId: Long?, now: Long): Long {
            val minutes = repo.resolveDetoxProfile(s.projectId, s.nodeId, explicitId)?.durationMinutes ?: 0
            if (minutes <= 0) return 0L
            val elapsed = TimerMath.elapsedSeconds(s, now)
            return now - elapsed * 1000L + minutes * 60_000L
        }

        /** Live detox toggle for a running/paused session: enable, switch or disable
         *  the block without touching the timer's own Start/Pause/Resume state.
         *  The choice is written into the session config so it survives the
         *  process, and (de)activation is applied immediately. */
        suspend fun setSessionDetox(sessionId: Long, enabled: Boolean, profileId: Long?) {
            val s = repo.sessions.get(sessionId) ?: return
            val cfg = runCatching {
                            if (s.configJson.isBlank()) TimerConfig() else gson.fromJson(s.configJson, TimerConfig::class.java)
                        }.getOrDefault(TimerConfig())
                        // A null here must never silently rebind the session to whatever the
                        // resolution chain guesses (that unblocked the user's chosen apps):
                        // the session's own stored choice wins over a missing argument.
                        val effectiveProfileId = profileId ?: cfg.detoxProfileId?.takeIf { it != 0L }
                        repo.sessions.update(s.copy(
                            configJson = gson.toJson(cfg.copy(detoxEnabled = enabled, detoxProfileId = effectiveProfileId)),
                            updatedAt = System.currentTimeMillis()))
                        if (!enabled) {
                            repo.deactivateSessionDetox(sessionId)
                            return
                        }
                        val now = System.currentTimeMillis()
                        val endsAt = alignedDetoxEndsAt(s, effectiveProfileId, now)
            // Window already passed (elapsed beyond the profile length): the
            // toggle is recorded but no block arms - nothing to block for.
            if (endsAt <= now) return
            runCatching {
                repo.activateSessionDetox(sessionId, s.projectId, s.nodeId, endsAt, effectiveProfileId)
                // Toggled on while paused: the block starts suspended and is
                // restored by Resume through the normal pause behaviour.
                if (s.status == SessionStatus.PAUSED) repo.setPauseBehaviour(sessionId, true)
            }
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
        // Auto-record pause event for Pomodoro analytics (FOCUS type with profile)
        if (s.type == SessionType.FOCUS && s.profileId != 0L) {
            recordPauseEvent(s, banked, now)
        }
        if (s.type == SessionType.FOCUS) runCatching {
            // Pause suspends a POMODORO-sourced activation — that is detox
            // linked to THIS timer, so it must live and die with it. The
            // profile's own pauseBehaviour only governs non-timer links.
            val p = repo.resolveDetoxProfile(s.projectId, s.nodeId)
            val pausable = p?.pauseBehaviour == "SUSPEND" ||
                repo.activationForFocus(s.id)?.sourceType == DetoxSource.POMODORO.key
            if (pausable) repo.setPauseBehaviour(s.id, suspend = true)
        }
    }

    suspend fun resume(s: FocusSessionEntity) {
        if (s.status != SessionStatus.PAUSED) return
        val now = System.currentTimeMillis()
        val paused = s.pauseTimestamp?.let { (now - it).coerceAtLeast(0) } ?: 0L
        repo.sessions.update(s.copy(status = SessionStatus.RUNNING, resumeTimestamp = now,
            pauseTimestamp = null, pausedSeconds = s.pausedSeconds + paused / 1000))
        // Auto-record resume event with gap calculation
        if (s.type == SessionType.FOCUS && s.profileId != 0L) {
            recordResumeEvent(s, paused / 1000, now)
        }
        if (s.type == SessionType.FOCUS) runCatching {
            // Pause suspended this timer's own detox, so resume restores it.
            // A profile with pauseBehaviour KEEP was never suspended.
            val p = repo.resolveDetoxProfile(s.projectId, s.nodeId)
            val pausable = p?.pauseBehaviour == "SUSPEND" ||
                repo.activationForFocus(s.id)?.sourceType == DetoxSource.POMODORO.key
            if (pausable) repo.setPauseBehaviour(s.id, suspend = false)
        }
    }

    suspend fun restart(s: FocusSessionEntity) {
        val now = System.currentTimeMillis()
        repo.sessions.update(s.copy(status = SessionStatus.RUNNING, accumulatedSeconds = 0, resumeTimestamp = now,
            startTimestamp = now, endTimestamp = null, pauseTimestamp = null, pausedSeconds = 0, activeSeconds = 0))
        // Restart is a fresh run of the same session, and the detox that guarded
        // it was released or paused when the previous run ended. Re-arm it for the
        // same planned length and the same explicit profile the session was
        // started with, so a restarted timer still blocks the right apps.
        if (s.type == SessionType.FOCUS) runCatching {
                    val cfg = gson.fromJson(s.configJson, TimerConfig::class.java)
                    if (cfg?.detoxEnabled == true) {
                        val chosen = cfg.detoxProfileId?.takeIf { it != 0L }
                        // Restart zeroes the clock above, so the aligned end is a
                        // full profile length from now for the restarted run.
                        val fresh = s.copy(startTimestamp = now, accumulatedSeconds = 0, resumeTimestamp = now)
                        val endsAt = alignedDetoxEndsAt(fresh, chosen, now)
                        if (endsAt > now) repo.activateSessionDetox(s.id, s.projectId, s.nodeId, endsAt, chosen)
                    }
                }
    }

    /** Abandon: record partial time invested, but do not count a completed session. */
    suspend fun stop(s: FocusSessionEntity) {
        if (s.status == SessionStatus.COMPLETED || s.status == SessionStatus.STOPPED) return
        val now = System.currentTimeMillis()
        val actual = Pomodoro.elapsedSeconds(s, now).toInt()
        repo.sessions.update(s.copy(status = SessionStatus.STOPPED, endTimestamp = now, actualDurationSeconds = actual,
            resumeTimestamp = null, pauseTimestamp = null, activeSeconds = actual.toLong()))
        // Auto-record stop event (user deliberately stopped the timer)
        if (s.type == SessionType.FOCUS && s.profileId != 0L) {
            recordStopEvent(s, actual.toLong(), now)
        }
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
        // Pomodoro counter: a session ending exactly on a block boundary can
        // complete between two monitor ticks, so the final blocks are written
        // here as well. INSERT OR IGNORE keeps this idempotent with live ticks.
        if (s.timerType != TimerType.POMODORO && s.timerType != TimerType.INTERVAL) {
            val cfg = runCatching {
                if (s.configJson.isBlank()) TimerConfig() else gson.fromJson(s.configJson, TimerConfig::class.java)
            }.getOrDefault(TimerConfig())
            val block = PomodoroCounter.resolveBlockSeconds(cfg.workSeconds, s.plannedDurationSeconds)
            if (block > 0) {
                val done = PomodoroCounter.completedBlocks(actual.toLong(), block)
                if (done > 0) {
                    val marks = (1..done).map { i ->
                        PomodoroMarkEntity(
                            sessionId = s.id, blockIndex = i,
                            completedAt = now - (actual - i * block) * 1000L,
                            blockSeconds = block,
                        )
                    }
                    runCatching { repo.pomodoroMarks.insertAll(marks) }
                }
            }
        }
        // Auto-record completion event (only when timer ran to end naturally)
        if (s.type == SessionType.FOCUS && s.profileId != 0L && ranToEnd) {
            recordCompletionEvent(s, actual.toLong(), now)
        }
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

    /** Auto-record a pause event into the profile's config AND create a FAB dialog entry. */
    private suspend fun recordPauseEvent(s: FocusSessionEntity, elapsedSeconds: Long, pauseTimestamp: Long) {
        val profile = repo.customTimer(s.profileId) ?: return
        val cfg = runCatching { gson.fromJson(profile.configJson, TimerConfig::class.java) }.getOrDefault(TimerConfig())
        val newPauseCount = cfg.pauseCount + 1
        // Update profile aggregate stats
        val updatedProfile = cfg.copy(
            pauseCount = newPauseCount,
            lastPauseTimestamp = pauseTimestamp
        )
        repo.saveCustomTimer(profile.copy(configJson = gson.toJson(updatedProfile)))
        // Create separate FAB dialog entry for this pause event
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        val pauseLabel = "Paused at ${mins}m ${secs}s"
        val pauseConfig = TimerConfig(
            workSeconds = elapsedSeconds.toInt(),
            restSeconds = 0,
            rounds = 1,
            label = pauseLabel,
            profileId = s.profileId,
            elapsedRecord = true,
            shortBreak = false,
            autoRecordedEvent = "PAUSE",
            nodeId = cfg.nodeId
        )
        repo.saveCustomTimer(CustomTimerEntity(
            id = 0, name = pauseLabel, timerType = TimerType.CUSTOM,
            configJson = gson.toJson(pauseConfig)
        ))
    }

    /** Auto-record a resume event; adds the gap (pause duration) to total paused time. */
    private suspend fun recordResumeEvent(s: FocusSessionEntity, gapSeconds: Long, resumeTimestamp: Long) {
        val profile = repo.customTimer(s.profileId) ?: return
        val cfg = runCatching { gson.fromJson(profile.configJson, TimerConfig::class.java) }.getOrDefault(TimerConfig())
        // Update profile aggregate stats
        val updatedProfile = cfg.copy(
            totalPausedSeconds = cfg.totalPausedSeconds + gapSeconds,
            lastResumeTimestamp = resumeTimestamp
        )
        repo.saveCustomTimer(profile.copy(configJson = gson.toJson(updatedProfile)))
        // Create separate FAB dialog entry for this resume event
        val gapMins = gapSeconds / 60
        val gapSecs = gapSeconds % 60
        val resumeLabel = if (gapSeconds > 60) "Resumed after ${gapMins}m ${gapSecs}s" else "Resumed after ${gapSeconds}s"
        val resumeConfig = TimerConfig(
            workSeconds = 0,
            restSeconds = gapSeconds.toInt(),
            rounds = 1,
            label = resumeLabel,
            profileId = s.profileId,
            elapsedRecord = true,
            shortBreak = false,
            autoRecordedEvent = "RESUME",
            nodeId = cfg.nodeId
        )
        repo.saveCustomTimer(CustomTimerEntity(
            id = 0, name = resumeLabel, timerType = TimerType.CUSTOM,
            configJson = gson.toJson(resumeConfig)
        ))
    }

    /** Auto-record a successful completion (ran to end). */
    private suspend fun recordCompletionEvent(s: FocusSessionEntity, actualSeconds: Long, completedAt: Long) {
        val profile = repo.customTimer(s.profileId) ?: return
        val cfg = runCatching { gson.fromJson(profile.configJson, TimerConfig::class.java) }.getOrDefault(TimerConfig())
        // Build a summary label for the user notification
        val pauseMinutes = cfg.totalPausedSeconds / 60
        val pauseHours = pauseMinutes / 60
        val summary = if (pauseHours > 0)
            "You completed this Pomodoro in 25 minutes but paused it for ${pauseHours}h ${pauseMinutes % 60}m"
        else if (pauseMinutes > 0)
            "You completed this Pomodoro in 25 minutes but paused it for ${pauseMinutes}m"
        else
            "Pomodoro completed successfully"
        // Update profile aggregate stats
        val updatedProfile = cfg.copy(
            isCompleted = true,
            completedAt = completedAt,
            label = if (cfg.label.isNotBlank()) cfg.label else summary
        )
        repo.saveCustomTimer(profile.copy(configJson = gson.toJson(updatedProfile)))
        // Create separate FAB dialog entry for this completion event
        val completeConfig = TimerConfig(
            workSeconds = actualSeconds.toInt(),
            restSeconds = 0,
            rounds = 1,
            label = summary,
            profileId = s.profileId,
            elapsedRecord = true,
            shortBreak = false,
            autoRecordedEvent = "COMPLETE",
            nodeId = cfg.nodeId
        )
        repo.saveCustomTimer(CustomTimerEntity(
            id = 0, name = summary, timerType = TimerType.CUSTOM,
            configJson = gson.toJson(completeConfig)
        ))
    }

    /** Auto-record a stop/abandon event (user deliberately stopped before completion). */
    private suspend fun recordStopEvent(s: FocusSessionEntity, actualSeconds: Long, stoppedAt: Long) {
        val profile = repo.customTimer(s.profileId) ?: return
        val cfg = runCatching { gson.fromJson(profile.configJson, TimerConfig::class.java) }.getOrDefault(TimerConfig())
        val pauseMinutes = cfg.totalPausedSeconds / 60
        val pauseHours = pauseMinutes / 60
        val summary = if (pauseHours > 0)
            "Pomodoro stopped at ${actualSeconds / 60}m ${actualSeconds % 60}s; paused for ${pauseHours}h ${pauseMinutes % 60}m"
        else if (pauseMinutes > 0)
            "Pomodoro stopped at ${actualSeconds / 60}m ${actualSeconds % 60}s; paused for ${pauseMinutes}m"
        else
            "Pomodoro stopped at ${actualSeconds / 60}m ${actualSeconds % 60}s"
        // Update profile aggregate stats
        val updatedProfile = cfg.copy(
            isCompleted = false,
            completedAt = stoppedAt,
            label = if (cfg.label.isNotBlank()) cfg.label else summary
        )
        repo.saveCustomTimer(profile.copy(configJson = gson.toJson(updatedProfile)))
        // Create separate FAB dialog entry for this stop event
        val stopConfig = TimerConfig(
            workSeconds = actualSeconds.toInt(),
            restSeconds = 0,
            rounds = 1,
            label = summary,
            profileId = s.profileId,
            elapsedRecord = true,
            shortBreak = false,
            autoRecordedEvent = "STOP",
            nodeId = cfg.nodeId
        )
        repo.saveCustomTimer(CustomTimerEntity(
            id = 0, name = summary, timerType = TimerType.CUSTOM,
            configJson = gson.toJson(stopConfig)
        ))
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
