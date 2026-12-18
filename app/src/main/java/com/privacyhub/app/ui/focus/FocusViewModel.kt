package com.privacyhub.app.ui.focus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.privacyhub.app.FocusMapApplication
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.domain.model.NodePriority
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.pomodoro.FocusSessionManager
import com.privacyhub.app.domain.pomodoro.Pomodoro
import com.privacyhub.app.domain.pomodoro.TimerMath
import com.google.gson.Gson
import com.privacyhub.app.service.FocusSessionService
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusViewModel(private val repo: FocusMapRepository) : ViewModel() {
    // The profile the profile screen is currently editing: the Select Task /
    // Clear journey attaches a Planner task to this profile's own row.
    val attachedProfileId = MutableStateFlow<Long?>(null)

    /** Called by the profile screen so link/clear act on the right profile. */
    fun attachProfile(profileId: Long) { attachedProfileId.value = profileId }
    private val app get() = FocusMapApplication.instance
    private val manager = FocusSessionManager(repo)

    /** Live detox toggle for the running session (profile screen row). */
    fun setSessionDetox(sessionId: Long, enabled: Boolean, profileId: Long?) {
        viewModelScope.launch { runCatching { manager.setSessionDetox(sessionId, enabled, profileId) } }
    }
    private val gson = Gson()
    // Legacy/odd config rows must never crash the journey: gson type mismatches
    // (an old boolean where a long is expected) parse to null instead.
    private fun parseConfig(json: String): TimerConfig? = try {
        gson.fromJson(json, TimerConfig::class.java)
    } catch (e: Exception) { null }
    private fun writeConfig(cfg: TimerConfig): String = runCatching {
        gson.toJson(cfg)
    }.getOrDefault("{}")

    // Repo-level warm cache: survives this VM's death (tab switches) and replays
    // the last value instantly on re-entry — same speed treatment as Planner.
    val settings: StateFlow<UserSettingsEntity> = repo.observeSettingsWarm
    val suggestedNode: StateFlow<NodeEntity?> = repo.nodes.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val active: StateFlow<FocusSessionEntity?> = repo.observeActiveSession

    /** Every live (RUNNING/PAUSED) session, profile-linked or node-started. */
    val activeTimers: StateFlow<List<FocusSessionEntity>> = repo.observeActiveTimers

    // Which session the dial clock follows. 0 = newest active (the legacy
    // single-timer assumption). The profile screen binds this to its own linked
    // session so two independent timers (node + profile) never drive one dial.
    private val clockSessionId = MutableStateFlow(0L)
    fun bindClock(sessionId: Long) { clockSessionId.value = sessionId }

    data class TimerUiState(val remainingSeconds: Long = 0L, val progress: Float = 0f,
                            // Seconds since the session started, for every mode: the
                            // profile clock drives both its arrows off this so they
                            // both read 00:00 the instant Start is tapped.
                            val elapsedSeconds: Long = 0L)

    /**
     * A dashboard profile together with the mind-map node it is linked to.
     * The link is resolved from the profile's most recent session row, so an
     * edited profile never silently points at some unrelated recently-used node.
     */
    data class ProfileEntry(val timer: com.privacyhub.app.data.db.CustomTimerEntity,
                            val node: NodeEntity?, val projectTitle: String?)

    /** True for an elapsed-time snapshot row saved from a profile's paused row. */
    private fun isElapsedRecord(t: com.privacyhub.app.data.db.CustomTimerEntity): Boolean {
        if (t.configJson.isBlank()) return false
        val cfg = runCatching {
            gson.fromJson(t.configJson, TimerConfig::class.java)
        }.getOrNull() ?: return false
        if (cfg.elapsedRecord) return true
        // Rows saved before the marker existed: a snapshot always carries its
        // OWNER profile's id — never its own row id and never 0. A profile row
        // is either its own profile (profileId == id) or unlinked (0), and
        // copies reset profileId to 0, so only records fall through here.
        return cfg.profileId != 0L && cfg.profileId != t.id
    }

    /** Profiles with their resolved node, live from the warm repo caches.
         *  The dashboard re-entry used to pay four cold SELECTs (this VM dies on
         *  tab switch); the warm StateFlows replay the last value instantly. */
        val profiles: StateFlow<List<ProfileEntry>> =
            combine(repo.observeCustomTimersWarm, repo.observeLatestSessionPerProfileWarm,
                    repo.observeNodes, repo.observeProjects) { timers, latest, nodes, projects ->
            val nodesById = nodes.associateBy { it.id }
            val projectsById = projects.associateBy { it.id }
            val latestByProfile = latest.associateBy { it.profileId }
            // Elapsed-time snapshots are activity records, not profiles: they
            // live inside their profile's Saved Pomodoro Activities dialog, so
            // they must never surface as dashboard profile cards.
            timers.filterNot { isElapsedRecord(it) }.map { t ->
                val session = latestByProfile[t.id]
                // Node resolution: the profile's own latest session wins; otherwise
                // the node the user pinned on the profile itself (persisted in its
                // config as nodeId). Never another profile's node.
                val storedNodeId = runCatching {
                    gson.fromJson(t.configJson, TimerConfig::class.java)?.nodeId
                }.getOrNull()
                val node = session?.let { nodesById[it.nodeId] } ?: storedNodeId?.let { nodesById[it] }
                ProfileEntry(timer = t, node = node,
                    projectTitle = node?.let { projectsById[it.projectId]?.title })
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // One ticker, one StateFlow, one recomposition per second — previously two
    // 500 ms flows recomposed the entire Focus screen twice a second.
    private val ticker: Flow<Long> = flow {
        while (currentCoroutineContext().isActive) { emit(System.currentTimeMillis()); delay(1000) }
    }
    val timer: StateFlow<TimerUiState> = combine(activeTimers, ticker, clockSessionId) { list, now, sid ->
        val s = if (sid != 0L) list.firstOrNull { it.id == sid } else list.lastOrNull()
        if (s == null) TimerUiState()
        else when (s.timerType) {
            TimerType.STOPWATCH -> TimerUiState(TimerMath.elapsedSeconds(s, now), 0f,
                TimerMath.elapsedSeconds(s, now))
            TimerType.INTERVAL -> {
                val cfg = runCatching {
                    if (s.configJson.isBlank()) TimerConfig()
                    else gson.fromJson(s.configJson, TimerConfig::class.java) ?: TimerConfig()
                }.getOrDefault(TimerConfig())
                val st = TimerMath.intervalState(s, now, cfg)
                val total = cfg.preparationSeconds + cfg.workSeconds * cfg.rounds + cfg.restSeconds * (cfg.rounds - 1)
                TimerUiState(st.remaining, if (total > 0) st.totalElapsed.toFloat() / total else 0f,
                    st.totalElapsed.toLong())
            }
            else -> TimerUiState(Pomodoro.remainingSeconds(s, now), Pomodoro.progress(s, now),
                Pomodoro.elapsedSeconds(s, now))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimerUiState())

    /** Detox profiles the Focus profile screen offers in its link row. */
        val detoxProfiles: StateFlow<List<com.privacyhub.app.data.db.DetoxProfileEntity>> =
            repo.observeDetoxProfiles

        /** Detox status is derived in the ViewModel, not collected by the screen. */
        val detoxSummary: StateFlow<String> = combine(
            repo.observeActivationsWarm, repo.observeDetoxProfiles) { acts, profiles ->
        val now = System.currentTimeMillis()
        val live = DetoxCoordinator.liveSources(acts, now)
        if (live.isEmpty()) "" else live.joinToString(" · ") { a ->
            profiles.firstOrNull { it.id == a.profileId }?.name ?: "Detox"
        } + " · ${live.size} source(s)"
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activePomodoros: StateFlow<Int> = active.flatMapLatest { s ->
        if (s != null) repo.pomodoroMarks.observeCountForSession(s.id) else flowOf(0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pomodoroSummary: StateFlow<String> = activePomodoros.map { n ->
        when {
            n <= 0 -> ""
            n == 1 -> "1 Pomodoro finished"
            else -> "$n Pomodoros finished"
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeProject: StateFlow<ProjectEntity?> = active.flatMapLatest { s ->
        if (s != null) repo.projects.observe(s.projectId) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeNode: StateFlow<NodeEntity?> = active.flatMapLatest { s ->
        if (s != null) repo.nodes.observe(s.nodeId) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Single Timer mode (single ON, multi OFF): at most one timer may be active
     * at any moment — focus or break. Returns true (and tells the user why) when
     * a new start must be blocked. Both switches OFF keeps the default multi
     * behaviour, so existing installs never change.
     */
    /** Id of the first real profile (non-activity-record), or 0 when none exists. */
    suspend fun firstProfileId(): Long {
        val rows = repo.observeCustomTimers().first()
        return rows.firstOrNull { t ->
            runCatching {
                gson.fromJson(t.configJson, TimerConfig::class.java)
                    ?.let { !it.elapsedRecord && (it.profileId == 0L || it.profileId == t.id) }
                    ?: true
            }.getOrDefault(true)
        }?.id ?: 0L
    }

    private suspend fun blockIfSingleTimerBusy(): Boolean {
        val s = repo.settings.get() ?: UserSettingsEntity()
        if (!s.focusSingleTimerEnabled || s.focusMultiTimerEnabled) return false
        if (activeTimers.value.isEmpty()) return false
        android.widget.Toast.makeText(app,
            "Single Timer is ON — stop the running timer first.",
            android.widget.Toast.LENGTH_SHORT).show()
        return true
    }

    fun startFocus(projectId: Long, nodeId: Long) {
        viewModelScope.launch {
            val settings = repo.settings.get() ?: com.privacyhub.app.data.db.UserSettingsEntity()
            if (blockIfSingleTimerBusy()) return@launch
            manager.startTimer("Pomodoro", projectId, nodeId, SessionType.FOCUS, settings.focusDurationSeconds)
            FocusSessionService.start(app)
        }
    }
    val laps: StateFlow<List<Long>> = active.map { s ->
        if (s == null || s.lapsJson.isBlank()) emptyList()
        else runCatching { gson.fromJson(s.lapsJson, Array<Long>::class.java)?.toList() ?: emptyList() }.getOrDefault(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
         * Start a Focus single-timer session from a Planner task (interop).
         * One stopwatch with the task (and its project if it has one) as the
         * session name; the single-timer lock in startTimerInternal blocks
         * anything else that tries to start while it runs.
         */
        fun startTaskFocus(todoId: Long, taskTitle: String, projectTitle: String?) {
                        val name = if (projectTitle.isNullOrBlank()) taskTitle else "$taskTitle · $projectTitle"
                        startTimer(TimerType.STOPWATCH, projectId = 0L, nodeId = 0L, plannedSeconds = 0,
                            sessionName = name, todoId = todoId)
                    }

                /**
                 * Link a Planner task to this profile (picked via the profile screen's
                 * Select Task row). Focus mode on the task mirrors it back.
                 */
                fun linkPlannerTask(todoId: Long) {
                                            viewModelScope.launch {
                                                repo.setTaskFocusMode(todoId, true)
                                                // Mirror the link in the profile's own config: the screen's
                                                // journey row and Clear both resolve through this id, so the
                                                // profile knows exactly which task is attached to it.
                                                val pid = attachedProfileId.value ?: return@launch
                                                val t = repo.customTimer(pid) ?: return@launch
                                                val cfg = parseConfig(t.configJson) ?: TimerConfig()
                                                repo.saveCustomTimer(t.copy(configJson = writeConfig(cfg.copy(plannerTaskId = todoId))))
                                            }
                                        }

                        /**
                         * Clear button: drop this profile's attached Planner task - the task
                         * loses its Focus mode and any running session it started ends. The
                         * row falls back to the task picker so a new one can be chosen.
                         */
                        fun clearPlannerTask() {
                            viewModelScope.launch {
                                val taskId = attachedPlannerTaskId() ?: return@launch
                                val active = repo.observeActiveSession.value
                                if (active != null && active.todoId == taskId) stop()
                                repo.setTaskFocusMode(taskId, false)
                                // Drop the profile-side link too, or the row still resolves it.
                                attachedProfileId.value?.let { pid ->
                                    val t = repo.customTimer(pid) ?: return@let
                                    val cfg = parseConfig(t.configJson) ?: TimerConfig()
                                    repo.saveCustomTimer(t.copy(configJson = writeConfig(cfg.copy(plannerTaskId = null))))
                                }
                            }
                        }

                        /** The task attached to the profile currently on screen, if any. */
                        private suspend fun attachedPlannerTaskId(): Long? {
                            val pid = attachedProfileId.value ?: return null
                                        val t = repo.customTimer(pid) ?: return null
                                        val cfg = parseConfig(t.configJson)
                                        return cfg?.plannerTaskId
                        }

        fun startTimer(type: TimerType, projectId: Long, nodeId: Long, plannedSeconds: Int,
                               config: TimerConfig = TimerConfig(), sessionName: String = type.name,
                               profileId: Long = 0L, todoId: Long? = null) {
                viewModelScope.launch {
                    startTimerInternal(type, projectId, nodeId, plannedSeconds, config, sessionName,
                        profileId, SessionType.FOCUS, todoId = todoId)
                }
            }

    /**
     * Pomodoro-style short break for one profile. Counts DOWN from the user's
     * chosen short-break length (5:00 by default, adjustable on the dial) on
     * the profile's own node and keeps the profileId, so the profile screen and
     * its dashboard row still resolve this session.
     */
    fun startBreak(projectId: Long, nodeId: Long, profileId: Long,
                   long: Boolean = false, overrideSeconds: Int = 300) {
        viewModelScope.launch {
            val type = if (long) SessionType.LONG_BREAK else SessionType.SHORT_BREAK
            // A break counts DOWN from its planned length: the hands sweep from
            // the setpoint to 00 and the notification shows the time left. Stop
            // still ends it early and records however long the user stayed.
            val planned = if (overrideSeconds > 0) overrideSeconds else 300
            startTimerInternal(TimerType.COUNTDOWN, projectId, nodeId, planned,
                config = TimerConfig(), sessionName = "Break", profileId = profileId,
                sessionType = type)
        }
    }

    /**
     * End the running break early and resume the profile's focus work in one
     * tap: the break is recorded as skipped (not a completed rest), then a fresh
     * focus timer starts on the same node with the profile's own mode and
     * duration. Both writes run in one coroutine so the skip always lands first.
     */
    fun skipBreakAndResume(projectId: Long, nodeId: Long, profileId: Long,
                           resumeType: TimerType, plannedSeconds: Int,
                           config: TimerConfig = TimerConfig(), sessionName: String = "") {
        viewModelScope.launch {
            val running = active.value
            if (running != null && running.type != SessionType.FOCUS) manager.skip(running)
            startTimerInternal(resumeType, projectId, nodeId, plannedSeconds, config,
                sessionName, profileId, SessionType.FOCUS)
        }
    }

    private suspend fun startTimerInternal(type: TimerType, projectId: Long, nodeId: Long,
                                               plannedSeconds: Int, config: TimerConfig,
                                               sessionName: String, profileId: Long,
                                               sessionType: SessionType,
                                               todoId: Long? = null) {
        if (blockIfSingleTimerBusy()) return
        // Every mode writes its config, not just INTERVAL/CUSTOM.
        // is the only place FocusSessionManager can read the detox link back from,
        // so a countdown or stopwatch session that dropped it would fall back to
        // auto-resolution and block the wrong profile's apps.
        //
        // A focus profile started with a detox link inherits that profile's
        // timer: the block was chosen on the profile screen with the on/off
        // toggle, and the two clocks must agree instead of racing (a 25-minute
        // session under a 5-minute profile left the block's meaning unclear).
        // The node sheet is the mirror image - its timer is the authority and
        // the detox mimics it - and it never comes through here.
        val linkedMinutes = if (config.detoxEnabled && (config.detoxProfileId ?: 0L) != 0L)
            repo.profileById(config.detoxProfileId!!)?.durationMinutes else null
        val effectivePlanned = linkedMinutes?.takeIf { it > 0 }?.times(60) ?: plannedSeconds
        manager.startTimer(sessionName.ifBlank { type.name }, projectId, nodeId, sessionType,
                    effectivePlanned, type, gson.toJson(config), profileId = profileId,
                    todoId = todoId)
        FocusSessionService.start(app)
    }

    // Warm repo cache (same table as the dashboard combine above).
        val customTimers = repo.observeCustomTimersWarm

    val intervalInfo: StateFlow<String> = combine(active, ticker) { s, _ ->
        if (s == null || s.timerType != TimerType.INTERVAL || s.configJson.isBlank()) ""
        else runCatching {
            val cfg = gson.fromJson(s.configJson, TimerConfig::class.java) ?: TimerConfig()
            val st = TimerMath.intervalState(s, System.currentTimeMillis(), cfg)
            if (st.phase == "DONE") "Intervals complete · ${st.round} rounds"
            else "Round ${st.round}/${cfg.rounds} · ${st.phase} · ${TimerMath.displayHms(st.remaining)} left · ${TimerMath.displayHms(st.totalElapsed)} total"
        }.getOrDefault("")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun duplicateCustomTimer(id: Long) { viewModelScope.launch { repo.duplicateCustomTimer(id) } }
    fun deleteCustomTimer(id: Long) { viewModelScope.launch { repo.deleteCustomTimer(id) } }

    fun saveCustomTimer(name: String, type: TimerType, config: TimerConfig, id: Long = 0L) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.saveCustomTimer(com.privacyhub.app.data.db.CustomTimerEntity(
                id = id, name = name.trim(), timerType = type, configJson = gson.toJson(config)))
        }
    }

    /**
     * Profile save path — distinct from saveCustomTimer so the row can be stamped
     * with its own id. A brand-new profile is inserted with id 0 and the DB assigns
     * the id afterwards, so the stored config would otherwise keep profileId = 0
     * forever: the dialog filter (profileId == screen profileId) would then match
     * 0 == 0 on every unsaved screen and leak this profile (and every elapsed
     * record created on it) into other profiles. So: insert, re-stamp the row
     * with the assigned id, and adopt every still-unclaimed elapsed record
     * (profileId == 0, created on this screen before the first Save) into this
     * profile. Saving an existing profile just re-stamps its own id.
     */
    fun saveProfile(name: String, type: TimerType, config: TimerConfig, id: Long,
                    onSaved: (Long) -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch {
            if (id != 0L) {
                repo.saveCustomTimer(com.privacyhub.app.data.db.CustomTimerEntity(
                    id = id, name = name.trim(), timerType = type,
                    configJson = gson.toJson(config.copy(profileId = id))))
                onSaved(id)
                return@launch
            }
            val newId = repo.saveCustomTimer(com.privacyhub.app.data.db.CustomTimerEntity(
                id = 0, name = name.trim(), timerType = type, configJson = gson.toJson(config)))
            if (newId > 0) {
                // Stamp the row with its own id (the insert above could not know it).
                repo.saveCustomTimer(com.privacyhub.app.data.db.CustomTimerEntity(
                    id = newId, name = name.trim(), timerType = type,
                    configJson = gson.toJson(config.copy(profileId = newId))))
                // Adopt unclaimed elapsed records so they follow the profile instead
                // of leaking into every other profile's dialog. Only flagged records
                // are claimed — untagged template rows from the timer picker stay put.
                repo.allCustomTimers().forEach { t ->
                    val cfg = runCatching {
                        gson.fromJson(t.configJson, TimerConfig::class.java)
                    }.getOrNull() ?: return@forEach
                    if (cfg.elapsedRecord && cfg.profileId == 0L) {
                        repo.saveCustomTimer(t.copy(
                            configJson = gson.toJson(cfg.copy(profileId = newId))))
                    }
                }
            }
            onSaved(newId)
        }
    }

    suspend fun loadCustomTimer(id: Long): Pair<com.privacyhub.app.data.db.CustomTimerEntity, TimerConfig>? {
        val t = repo.customTimer(id) ?: return null
        val cfg = runCatching { gson.fromJson(t.configJson, TimerConfig::class.java) }.getOrDefault(TimerConfig())
        return t to cfg
    }

    fun addLap() {
        viewModelScope.launch {
            val s = active.value ?: return@launch
            val list = laps.value.toMutableList()
            list += TimerMath.elapsedSeconds(s, System.currentTimeMillis())
            repo.sessions.update(s.copy(lapsJson = gson.toJson(list)))
        }
    }

    /**
 * Profile id the running session's detox is actually using, or null when none
 * is linked. Suspend because it is a DAO read; the Focus profile screen calls
 * it from an effect, never from composition.
 */
    suspend fun liveDetoxProfileId(focusSessionId: Long): Long? {
        val a = repo.activationForFocus(focusSessionId) ?: return null
        // Only a live activation names a profile: a released or paused row is
        // history, and showing it would claim protection that has already ended.
        if (!DetoxCoordinator.isSourceLive(a, System.currentTimeMillis())) return null
        return a.profileId
    }

    /**
     * The linked detox profile behind [profileId], or null when the id is
     * unknown. Pure list lookup over the already-collected StateFlow, so the
     * profile screen can read a detox profile's duration synchronously.
     */
    fun detoxProfile(profileId: Long?): com.privacyhub.app.data.db.DetoxProfileEntity? =
        detoxProfiles.value.firstOrNull { it.id == profileId }

    fun pause() { FocusSessionService.send(app, FocusSessionService.ACTION_PAUSE) }
    fun resume() { FocusSessionService.send(app, FocusSessionService.ACTION_RESUME) }
    fun restart() { FocusSessionService.send(app, FocusSessionService.ACTION_RESTART) }
    fun skip() { FocusSessionService.send(app, FocusSessionService.ACTION_SKIP) }
    fun complete() { FocusSessionService.send(app, FocusSessionService.ACTION_COMPLETE) }
    fun stop() { FocusSessionService.send(app, FocusSessionService.ACTION_STOP) }

    // The learning-review card was removed from the dashboard, so its flow and
    // plumbing (latestCompletedFocus / dismissReview / saveReview) are gone too.

    fun startSuggested() {
        val n = suggestedNode.value ?: return
        startFocus(n.projectId, n.id)
    }
    fun toggleNodeDone(node: NodeEntity) {
        viewModelScope.launch {
            val next = if (node.status == NodeStatus.COMPLETED) NodeStatus.IN_PROGRESS else NodeStatus.COMPLETED
            repo.nodes.update(node.copy(status = next, updatedAt = System.currentTimeMillis()))
        }
    }
    /** Priority is node data, so it persists on tap and needs no profile Save. */
    fun setNodePriority(node: NodeEntity, priority: NodePriority) {
        viewModelScope.launch {
            repo.nodes.update(node.copy(priority = priority.value, updatedAt = System.currentTimeMillis()))
        }
    }
    fun hasActiveSession(): Boolean = active.value?.status.let { it == SessionStatus.RUNNING || it == SessionStatus.PAUSED }

    fun updateNotes(text: String) {
        val s = active.value ?: return
        viewModelScope.launch { repo.sessions.update(s.copy(notes = text)) }
    }
}
