package com.privacyhub.app.data.repo

import androidx.room.Transaction
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.data.db.DumbPhoneSlotEntity
import com.privacyhub.app.data.db.DetoxAppEntity
import com.privacyhub.app.data.db.DetoxGlobalAppEntity
import com.privacyhub.app.data.db.DetoxLockRunEntity
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.data.db.DetoxScheduleEntity
import com.privacyhub.app.data.db.DetoxWebRuleEntity
import com.privacyhub.app.data.db.FocusMapDatabase
import com.privacyhub.app.data.db.NodeDetoxEntity
import com.privacyhub.app.data.db.ProjectTemplateEntity
import com.privacyhub.app.data.db.TaskListEntity
import com.privacyhub.app.data.db.TollEventEntity
import com.privacyhub.app.data.db.TollPassEntity
import com.privacyhub.app.domain.detox.DetoxCoordinator
import com.privacyhub.app.domain.detox.DetoxSource
import com.privacyhub.app.domain.export.ExportProject
import com.privacyhub.app.domain.export.OutlineNode
import com.privacyhub.app.data.db.PlannedSessionEntity
import com.privacyhub.app.data.db.ReferenceEntity
import com.privacyhub.app.data.db.RoutineEntity
import com.privacyhub.app.data.db.WeeklyReflectionEntity
import com.privacyhub.app.data.db.FlashcardEntity
import com.privacyhub.app.data.db.ReviewLogEntity
import com.privacyhub.app.data.db.SchedulerSettingsEntity
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.spaced.CardSchedule
import com.privacyhub.app.domain.spaced.LearnState
import com.privacyhub.app.domain.spaced.RecallRating
import com.privacyhub.app.domain.spaced.ReviewScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.Calendar
import kotlinx.coroutines.flow.map

/** Single facade over the DAOs; ViewModels depend only on this. */
class FocusMapRepository(private val db: FocusMapDatabase) {
    val projects = db.projectDao()
    val connectors = db.connectorDao()
    val summaries = db.summaryDao()
    val nodes = db.nodeDao()
    val sessions = db.sessionDao()
    val settings = db.settingsDao()
    val cards = db.flashcardDao()
    val reviewLogs = db.reviewLogDao()
    val schedulerSettings = db.schedulerSettingsDao()
    val references = db.referenceDao()
    val routines = db.routineDao()
    val planned = db.plannedSessionDao()
    val todos = db.todoItemDao()
    val taskLists = db.taskListDao()

    // Warm cache for the planner's hot tables. Without this, every tab entry
    // re-subscribes a cold Room Flow: the first frame waits on a fresh SELECT
    // before it can draw (measured: a 200-350ms stutter per Planner entry on the
    // Nokia C12 Pro). A process-level StateFlow keeps the last list in memory and
    // replays it instantly on re-entry; Room refresh lands in the background.
    // Same pattern as MultiTimerMonitor (WhileSubscribed with a short timeout).
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val observeProjects: StateFlow<List<com.privacyhub.app.data.db.ProjectEntity>> =
            projects.observeAll()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        // Mind Map section only: planner-only groupings excluded.
        val observeMindMaps: StateFlow<List<com.privacyhub.app.data.db.ProjectEntity>> =
            projects.observeMindMaps()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observeNodes: StateFlow<List<com.privacyhub.app.data.db.NodeEntity>> =
        nodes.observeAll()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observeRoutines: StateFlow<List<com.privacyhub.app.data.db.RoutineEntity>> =
        routines.observeAll()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observePlanned: StateFlow<List<com.privacyhub.app.data.db.PlannedSessionEntity>> =
        planned.observeAll()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observeScheduledTasks: StateFlow<List<com.privacyhub.app.data.db.TodoItemEntity>> =
            todos.observeScheduled()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        // Focus-mode tasks shown in the Focus section's single timer list.
        val observeFocusTasks: StateFlow<List<com.privacyhub.app.data.db.TodoItemEntity>> =
            todos.observeFocusMode()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observeActiveSession: StateFlow<FocusSessionEntity?> =
        sessions.observeActive()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), null)
    val observeActiveTimers: StateFlow<List<FocusSessionEntity>> =
        sessions.observeActiveTimers()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val observeSettingsWarm: StateFlow<UserSettingsEntity> =
        observeSettings()
            .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), UserSettingsEntity())

    /** Fresh installs create an empty task_lists table; seed the default list. */
    suspend fun ensureDefaultTaskList() {
        if (taskLists.count() == 0) {
            taskLists.insert(TaskListEntity(id = 1, name = "My Tasks", colorArgb = 0xFF1976D2.toInt()))
        }
    }
    val reflections = db.weeklyReflectionDao()
    val detox = db.detoxDao()

    val observeDetoxProfiles: StateFlow<List<com.privacyhub.app.data.db.DetoxProfileEntity>> =
                detox.observeProfiles()
                    .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val tollDao = db.tollDao()
        val projectTemplates = db.projectTemplateDao()
        val customTimers = db.customTimerDao()
        val pomodoroMarks = db.pomodoroMarkDao()

        // Warm caches for the remaining hot tables: the Focus dashboard combines
        // timers + latest session per profile, and the detox views read profiles
        // and activations. Without a process-level cache each tab re-entry (or
        // ViewModel death) paid a fresh Room SELECT on the 768 MHz device.
        // Declared after the DAO vals (Kotlin init order).
        val observeCustomTimersWarm: StateFlow<List<com.privacyhub.app.data.db.CustomTimerEntity>> =
            customTimers.observeAll()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val observeLatestSessionPerProfileWarm: StateFlow<List<com.privacyhub.app.data.db.FocusSessionEntity>> =
            sessions.observeLatestPerProfile()
                .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        val observeActivationsWarm: StateFlow<List<DetoxActivationEntity>> =
                detox.observeActivations()
                    .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())

            // Dumb Phone slots (three rows max): warm cache so the interface opens
            // with the saved apps instantly, no query on entry.
            val dumbPhone = db.dumbPhoneDao()
            val observeDumbSlots: StateFlow<List<DumbPhoneSlotEntity>> =
                dumbPhone.observeAll()
                    .stateIn(cacheScope, SharingStarted.WhileSubscribed(5_000), emptyList())

            suspend fun setDumbSlot(slotIndex: Int, packageName: String, label: String) =
                dumbPhone.upsert(DumbPhoneSlotEntity(slotIndex = slotIndex, packageName = packageName, label = label))

            suspend fun clearDumbSlot(slotIndex: Int) = dumbPhone.clear(slotIndex)

    fun observeSchedulerSettings(): Flow<SchedulerSettingsEntity> =
        schedulerSettings.observe().map { it ?: SchedulerSettingsEntity() }

    suspend fun ensureSchedulerSettings() {
        if (schedulerSettings.get() == null) schedulerSettings.upsert(SchedulerSettingsEntity())
    }

    suspend fun createCard(projectId: Long, nodeId: Long, question: String, answer: String,
                           hint: String = "", explanation: String = ""): Long {
        val now = System.currentTimeMillis()
        return cards.insert(FlashcardEntity(projectId = projectId, nodeId = nodeId,
            question = question, answer = answer, hint = hint, explanation = explanation,
            createdAt = now, updatedAt = now))
    }

    suspend fun duplicateCard(id: Long): Long? {
        val c = cards.get(id) ?: return null
        val now = System.currentTimeMillis()
        return cards.insert(c.copy(id = 0, question = c.question + " (copy)", createdAt = now,
            updatedAt = now, dueTimestamp = now, lastReviewTimestamp = 0L, stability = 0.0,
            difficulty = 0.0, repetitions = 0, lapses = 0, learningState = "NEW",
            learningStep = 0, intervalDays = 0, schedulerVersion = 0, reviewStatus = "NEW"))
    }

    /** Atomic: reschedule + log + card update. A rating is recorded at most once. */
    suspend fun submitReview(card: FlashcardEntity, rating: RecallRating, now: Long,
                             durationSeconds: Int): CardSchedule = db.withTransaction {
        val cfg = schedulerSettings.get() ?: SchedulerSettingsEntity()
        val elapsedDays = if (card.lastReviewTimestamp <= 0L) 0.0 else
            (now - card.lastReviewTimestamp).toDouble() / ReviewScheduler.DAY_MS
        val result = ReviewScheduler.schedule(
            now = now, lastReviewAt = card.lastReviewTimestamp,
            stateName = card.learningState, step = card.learningStep,
            stability = card.stability, difficulty = card.difficulty,
            repetitions = card.repetitions, lapses = card.lapses, rating = rating,
            desiredRetention = cfg.desiredRetention, maximumInterval = cfg.maximumInterval,
        )
        reviewLogs.insert(ReviewLogEntity(
            flashcardId = card.id, reviewedAt = now, rating = rating.name,
            previousDueTimestamp = card.dueTimestamp, nextDueTimestamp = result.dueAt,
            elapsedDays = elapsedDays, previousStability = card.stability,
            newStability = result.stability, previousDifficulty = card.difficulty,
            newDifficulty = result.difficulty, elapsedDurationSeconds = durationSeconds,
            schedulerVersion = ReviewScheduler.VERSION,
        ))
        cards.update(card.copy(
            dueTimestamp = result.dueAt, lastReviewTimestamp = now,
            stability = result.stability, difficulty = result.difficulty,
            repetitions = result.repetitions, lapses = result.lapses,
            learningState = result.state.name, learningStep = result.step,
            intervalDays = result.intervalDays, schedulerVersion = ReviewScheduler.VERSION,
            reviewStatus = result.state.name, updatedAt = now,
        ))
        result
    }

    fun observeSettings(): Flow<UserSettingsEntity> =
        settings.observe().map { it ?: UserSettingsEntity() }

    suspend fun ensureSettings() {
        if (settings.get() == null) settings.upsert(UserSettingsEntity())
    }

    /** Flip a task's Focus-mode flag (the Focus section single timer list). */
    suspend fun setTaskFocusMode(todoId: Long, enabled: Boolean) {
        val t = todos.get(todoId) ?: return
        todos.update(t.copy(focusMode = enabled))
    }

    /** Create a project with a root node of the same title; returns the project id. */
    suspend fun createProject(title: String, description: String = "", category: String = "", plannerOnly: Boolean = false): Long {
        val now = System.currentTimeMillis()
        val pid = projects.insert(ProjectEntity(title = title, description = description, category = category, createdAt = now, updatedAt = now, plannerOnly = plannerOnly))
        nodes.insert(NodeEntity(projectId = pid, parentId = null, title = title, positionX = 0f, positionY = 0f, createdAt = now, updatedAt = now))
        return pid
    }

    /** Duplicate a project and its full node tree (fresh ids, remapped parents). */
    suspend fun duplicateProject(id: Long): Long? {
        val p = projects.get(id) ?: return null
        val now = System.currentTimeMillis()
        val newPid = projects.insert(p.copy(id = 0, title = p.title + " (copy)", createdAt = now, updatedAt = now))
        val tree = nodes.getByProject(id)
        val idMap = HashMap<Long, Long>()
        val remaining = tree.toMutableList()
        while (remaining.isNotEmpty()) {
            val ready = remaining.filter { it.parentId == null || idMap.containsKey(it.parentId) }
            if (ready.isEmpty()) break
            for (n in ready) {
                val newId = nodes.insert(n.copy(id = 0, projectId = newPid, parentId = n.parentId?.let { idMap[it] }))
                idMap[n.id] = newId
            }
            remaining.removeAll(ready.toSet())
        }
        return newPid
    }

    /** Delete one node; children are moved to its parent and their history is preserved. */
    @Transaction
    suspend fun deleteNodeKeepChildren(nodeId: Long) {
        val node = nodes.get(nodeId) ?: return
        nodes.reparentChildren(nodeId, node.parentId)
        connectors.deleteByNode(nodeId)
        cleanupSummaryMembers(nodeId, node.projectId)
        if (node.parentId != null) {
            sessions.reassignSessions(nodeId, node.parentId!!)
            cards.reassignCards(nodeId, node.parentId!!)
        } else {
            sessions.deleteByNode(nodeId)
            cards.deleteByNodeIds(listOf(nodeId))
        }
        nodes.deleteById(nodeId)
    }

    /** Delete a node and its whole subtree, plus their sessions. */
    @Transaction
    suspend fun deleteNodeSubtree(nodeId: Long) {
        val node = nodes.get(nodeId) ?: return
        val all = nodes.getByProject(node.projectId)
        val byParent = all.groupBy { it.parentId }
        val doomed = ArrayDeque<Long>(); doomed.add(nodeId)
        val ids = mutableSetOf<Long>()
        while (doomed.isNotEmpty()) {
            val id = doomed.removeFirst()
            if (!ids.add(id)) continue
            byParent[id]?.forEach { doomed.add(it.id) }
        }
        connectors.deleteByNodes(ids.toList())
        ids.forEach { cleanupSummaryMembers(it, node.projectId) }
        ids.forEach { sessions.deleteByNode(it); nodes.deleteById(it) }
        cards.deleteByNodeIds(ids.toList())
    }

    /** Record a finished focus session and roll its time into the node. */
    suspend fun completeFocusSession(session: FocusSessionEntity) {
        val now = System.currentTimeMillis()
        sessions.update(session.copy(status = com.privacyhub.app.domain.model.SessionStatus.COMPLETED, endTimestamp = now))
        // The planned row this session was started from (if any) is done too.
        planned.completeByFocusSession(session.id)
        val node = nodes.get(session.nodeId) ?: return
        val completed = node.completedSessions + 1
        val seconds = node.totalFocusSeconds + session.actualDurationSeconds
        // Focus completion is NOT learning completion: only move NOT_STARTED -> IN_PROGRESS.
        val status = if (node.status == NodeStatus.NOT_STARTED) NodeStatus.IN_PROGRESS else node.status
        nodes.updateStats(node.id, completed, seconds, status.name, now)
        projects.get(session.projectId)?.let { projects.update(it.copy(updatedAt = now)) }
    }


    suspend fun createReference(projectId: Long, nodeId: Long, title: String, content: String,
                                url: String, mimeType: String, uriString: String): Long =
        references.insert(ReferenceEntity(projectId = projectId, nodeId = nodeId,
            title = title.ifBlank { url.ifBlank { "Captured note" } }, content = content,
            url = url, mimeType = mimeType, uriString = uriString))

    suspend fun saveRoutine(r: RoutineEntity): Long = if (r.id == 0L) routines.insert(r) else { routines.update(r); r.id }

    suspend fun deleteRoutine(id: Long) {
        routines.get(id)?.let { r ->
            planned.deleteByRoutine(r.id)
            routines.delete(r)
        }
    }

    /** Monday-first weekday index for a epoch-millis timestamp. */
    fun weekdayIndex(at: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    fun weekStart(at: Long): Long {
        val c = Calendar.getInstance().apply {
            timeInMillis = at
            set(Calendar.HOUR_OF_DAY, 0); clear(Calendar.MINUTE); clear(Calendar.SECOND); clear(Calendar.MILLISECOND)
        }
        val idx = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
        c.add(Calendar.DAY_OF_YEAR, -idx)
        return c.timeInMillis
    }

    /** Generates future activities; existing (routine, slot) pairs are never duplicated. */
    suspend fun generatePlanned(routine: RoutineEntity, now: Long, weeks: Int = 2): Int {
        if (!routine.active || routine.nodeId == null) return 0
        val days = routine.weekdays.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..6 }.toSet()
        if (days.isEmpty()) return 0
        var added = 0
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, routine.startMinute / 60)
            set(Calendar.MINUTE, routine.startMinute % 60)
            clear(Calendar.SECOND); clear(Calendar.MILLISECOND)
        }
        for (offset in 0 until weeks * 7) {
            val at = (cal.timeInMillis) + offset * 86_400_000L
            if (weekdayIndex(at) !in days || at <= now) continue
            if (planned.find(routine.id, at) != null) continue
            planned.insert(PlannedSessionEntity(routineId = routine.id, projectId = routine.projectId,
                nodeId = routine.nodeId, scheduledAt = at, durationMinutes = routine.durationMinutes))
            added++
        }
        return added
    }

    suspend fun markMissed(now: Long) = planned.markMissed(now)

    suspend fun reschedulePlanned(id: Long, newAt: Long) {
        val p = planned.get(id) ?: return
        if (p.status != "COMPLETED") planned.update(p.copy(scheduledAt = newAt, status = "RESCHEDULED"))
    }

    /** OPML import creates a real project tree; only titles/descriptions survive the format. */
    suspend fun importOpmlProject(source: ExportProject): Long {
        val pid = createProject(source.title, source.description)
        val root = nodes.getByProject(pid).firstOrNull() ?: return pid
        suspend fun add(parentId: Long, children: List<OutlineNode>) {
            children.forEach { c ->
                val now = System.currentTimeMillis()
                val id = nodes.insert(com.privacyhub.app.data.db.NodeEntity(
                    projectId = pid, parentId = parentId, title = c.title,
                    description = c.description, createdAt = now, updatedAt = now))
                add(id, c.children)
            }
        }
        add(root.id, source.nodes)
        return pid
    }

    // ---- Workspace templates ----
    suspend fun saveProjectTemplate(t: ProjectTemplateEntity) = projectTemplates.upsert(t)
    suspend fun projectTemplate(projectId: Long): ProjectTemplateEntity? = projectTemplates.get(projectId)
    fun observeProjectTemplate(projectId: Long) = projectTemplates.observe(projectId)

    fun observeCustomTimers() = customTimers.observeAll()
    /** Latest session per profile, used to resolve which node a profile belongs to. */
    fun observeLatestSessionPerProfile() = sessions.observeLatestPerProfile()
    suspend fun customTimer(id: Long) = customTimers.get(id)
    suspend fun saveCustomTimer(t: com.privacyhub.app.data.db.CustomTimerEntity): Long =
        if (t.id == 0L) customTimers.insert(t.copy(updatedAt = System.currentTimeMillis()))
        else { customTimers.update(t.copy(updatedAt = System.currentTimeMillis())); t.id }
    suspend fun duplicateCustomTimer(id: Long): Long? {
        val t = customTimers.get(id) ?: return null
        return customTimers.insert(t.copy(id = 0, name = t.name + " (copy)", createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
    }
    suspend fun deleteCustomTimer(id: Long) = customTimers.delete(id)
    suspend fun allCustomTimers() = customTimers.getAll()

    // ---- Digital Detox ----
    fun observeProfiles() = detox.observeProfiles()
    fun observeDetoxApps(pid: Long) = detox.observeApps(pid)
    suspend fun profileByName(name: String) = detox.profileByName(name)
    suspend fun profilesByName(name: String) = detox.profilesByName(name)
    suspend fun clearProfileApps(pid: Long) = detox.clearApps(pid)
    suspend fun allDetoxApps() = detox.observeAllApps()

    // Settings → Detox settings: global apps and web rules.
    fun observeGlobalApps() = detox.observeGlobalApps()
    suspend fun addGlobalApp(pkg: String, label: String) =
        detox.insertGlobalApp(DetoxGlobalAppEntity(pkg, label))
    suspend fun removeGlobalApp(pkg: String) = detox.removeGlobalApp(pkg)
    fun observeWebRules() = detox.observeWebRules()
    suspend fun addWebRule(host: String, label: String) =
        detox.insertWebRule(DetoxWebRuleEntity(host = host, label = label))
    suspend fun setWebRuleEnabled(id: Long, enabled: Boolean) = detox.setWebRuleEnabled(id, enabled)
    suspend fun deleteWebRule(id: Long) = detox.deleteWebRule(id)
    fun observeSchedules() = detox.observeSchedules()
    fun observeActivations() = detox.observeActivations()
    fun observeDetoxHistory() = detox.observeHistory()

    // ---- Detox Lock runs (standalone block; not the detox guard, not the
    // focus timer — its own table, its own lifecycle) ----
    fun observeLockRuns(pid: Long) = detox.observeLockRuns(pid)

    suspend fun startLockRun(profileId: Long, minutes: Int, random: Boolean): Long =
        detox.insertLockRun(DetoxLockRunEntity(
            profileId = profileId, startedAt = System.currentTimeMillis(),
            plannedMinutes = minutes, random = random))

    suspend fun finishLockRun(id: Long, status: String) {
        val r = detox.lockRun(id) ?: return
        if (r.status == "RUNNING") {
            detox.updateLockRun(r.copy(status = status, endedAt = System.currentTimeMillis()))
        }
    }

    suspend fun saveProfile(p: DetoxProfileEntity): Long {
        if (p.isDefault) detox.clearDefaults()
        return if (p.id == 0L) detox.insertProfile(p) else { detox.updateProfile(p); p.id }
    }

    /**
     * Delete a detox profile and everything that points at it. detox_apps and
     * detox_schedules cascade through their FK; detox_activations and
     * node_detox have no FK, so they are cleared explicitly — otherwise
     * orphan rows would keep blocking apps after the profile is gone.
     */
    suspend fun deleteProfile(id: Long) = db.withTransaction {
        detox.deleteActivationsByProfile(id)
        detox.deleteNodeConfigsByProfile(id)
        detox.deleteProfile(id)
    }

    suspend fun addBlockedApp(profileId: Long, packageName: String, label: String) =
        detox.insertApp(DetoxAppEntity(profileId = profileId, packageName = packageName, label = label))

    suspend fun removeBlockedApp(profileId: Long, packageName: String) = detox.removeApp(profileId, packageName)

    suspend fun duplicateProfile(id: Long): Long? {
        val src = detox.profile(id) ?: return null
        val apps = detox.observeApps(id)
        val newId = detox.insertProfile(src.copy(id = 0, name = src.name + " (copy)", isDefault = false))
        // copy selected apps deterministically
        apps.first().forEach { a -> detox.insertApp(a.copy(id = 0, profileId = newId)) }
        return newId
    }

    suspend fun setNodeDetox(nodeId: Long, profileId: Long?, autoActivate: Boolean = true) =
        detox.upsertNode(NodeDetoxEntity(nodeId, profileId, autoActivate))

    suspend fun nodeDetox(nodeId: Long): NodeDetoxEntity? = detox.nodeConfig(nodeId)

    /** Get or create the default profile for Schedule Lock tabs. */
    suspend fun getProfileForScheduleLock(tabIndex: Int): DetoxProfileEntity {
        val name = if (tabIndex == 0) "Phone Lock" else "App Lock"
        val profiles = detox.observeProfiles().first()
        val existing = profiles.firstOrNull { it.name == name }
        if (existing != null) return existing
        // Create if missing
        val id = detox.insertProfile(DetoxProfileEntity(name = name, isDefault = false))
        return detox.profile(id)!!
    }

    suspend fun saveSchedule(s: DetoxScheduleEntity): Long =
        if (s.id == 0L) detox.insertSchedule(s) else { detox.updateSchedule(s); s.id }

    suspend fun deleteSchedule(id: Long) = detox.deleteSchedule(id)
    suspend fun schedule(id: Long): DetoxScheduleEntity? = detox.schedule(id)

    /** Profile resolution for a Pomodoro session, matching the documented priority. */
    suspend fun resolveDetoxProfile(projectId: Long, nodeId: Long, explicitId: Long? = null): DetoxProfileEntity? {
        val profiles = detox.observeProfiles().first()
        val nodeCfg = detox.nodeConfig(nodeId)
        return DetoxCoordinator.resolveProfile(explicitId, nodeId, projectId, profiles,
            mapOf(nodeId to nodeCfg?.profileId))
    }

    suspend fun activateForPomodoro(focusSessionId: Long, projectId: Long, nodeId: Long,
                                    plannedMillis: Long, explicitProfileId: Long? = null): DetoxActivationEntity? {
        val profile = resolveDetoxProfile(projectId, nodeId, explicitProfileId) ?: return null
        if (!profile.autoActivate) return null
        val now = System.currentTimeMillis()
        val existing = detox.activationForFocusAny(focusSessionId)
        if (existing != null && existing.status != "RELEASED") {
                        // A paused row is this timer's own detox waiting to be restored: the
                        // user pressed Pause, so Restart must revive it, not leave it hidden.
                        if (existing.status == "PAUSED") {
                            detox.updateActivation(existing.copy(status = "ACTIVE"))
                            publishLiveBlocked()
                        }
                        return existing
                    }
        // One profile, one live source, one clock. A standalone run started from
        // the detox section has no owner: nothing pauses or releases it when this
        // timer pauses, so Pause would leave the apps blocked anyway. Retire any
        // other live source of this profile so the timer becomes the sole owner.
        detox.currentActivations()
            .filter { it.profileId == profile.id && DetoxCoordinator.isSourceLive(it, now) }
            .filterNot { it.sourceType == DetoxSource.POMODORO.key && it.sourceId == focusSessionId.toString() }
            .forEach { detox.updateActivation(it.copy(status = "RELEASED", endsAt = now)) }
                    publishLiveBlocked()
                    // Ascent has no planned end (plannedMillis = 0), and "now + 0" would
        // read as already expired. 0L is the entity's own "no end time"
        // sentinel, so an open-ended timer stays live until it is stopped.
        val endsAt = if (plannedMillis <= 0L) 0L else now + plannedMillis
        val id = detox.insertActivation(DetoxActivationEntity(
                    sourceType = DetoxSource.POMODORO.key, sourceId = focusSessionId.toString(),
                    profileId = profile.id, startedAt = now, endsAt = endsAt,
                    status = "ACTIVE", focusSessionId = focusSessionId))
                publishLiveBlocked()
                return detox.activationFor("POMODORO", focusSessionId.toString())
    }

    /** The detox activation linked to a focus session, if any. */
    suspend fun activationForFocus(focusSessionId: Long): DetoxActivationEntity? =
        detox.activationForFocus(focusSessionId)

    suspend fun releaseForPomodoro(focusSessionId: Long) {
            val a = detox.activationForFocusAny(focusSessionId) ?: return
            if (a.status == "ACTIVE" || a.status == "PAUSED") {
                detox.updateActivation(a.copy(status = "RELEASED", endsAt = System.currentTimeMillis()))
                publishLiveBlocked()
            }
        }

    /**
     * Live (re)activation for a running/paused session whose detox link was
     * just toggled on or switched. Unlike activateForPomodoro this never
     * returns a stale RELEASED row: the session's single activation row is
     * revived in place with the new profile/clock, or created fresh.
     */
    suspend fun activateSessionDetox(focusSessionId: Long, projectId: Long, nodeId: Long,
                                     endsAt: Long, explicitProfileId: Long? = null): DetoxActivationEntity? {
        val profile = resolveDetoxProfile(projectId, nodeId, explicitProfileId) ?: return null
        if (!profile.autoActivate) return null
        val now = System.currentTimeMillis()
        // One profile, one live source: retire other live sources of it.
        detox.currentActivations()
            .filter { it.profileId == profile.id && DetoxCoordinator.isSourceLive(it, now) }
            .forEach { detox.updateActivation(it.copy(status = "RELEASED", endsAt = now)) }
        val effectiveEndsAt = if (endsAt <= 0L) 0L else endsAt
        val existing = detox.activationForFocusAny(focusSessionId)
        return if (existing != null) {
                    val revived = existing.copy(profileId = profile.id, startedAt = now, endsAt = effectiveEndsAt, status = "ACTIVE")
                    detox.updateActivation(revived)
                    publishLiveBlocked()
                    revived
                } else {
                    detox.insertActivation(DetoxActivationEntity(
                        sourceType = DetoxSource.POMODORO.key, sourceId = focusSessionId.toString(),
                        profileId = profile.id, startedAt = now, endsAt = effectiveEndsAt,
                        status = "ACTIVE", focusSessionId = focusSessionId))
                    publishLiveBlocked()
                    detox.activationFor("POMODORO", focusSessionId.toString())
                }
            }

    /** Live deactivation: releases the session's block even from PAUSED. */
    suspend fun deactivateSessionDetox(focusSessionId: Long) {
        val a = detox.activationForFocusAny(focusSessionId) ?: return
        if (a.status == "ACTIVE" || a.status == "PAUSED") {
                    detox.updateActivation(a.copy(status = "RELEASED", endsAt = System.currentTimeMillis()))
                    publishLiveBlocked()
                }
            }

            suspend fun setPauseBehaviour(focusSessionId: Long, suspend: Boolean) {
        val a = detox.activationForFocusAny(focusSessionId) ?: return
        val target = if (suspend) "PAUSED" else "ACTIVE"
        if (a.status == target) return
        if (target == "PAUSED" && a.status != "ACTIVE") return
                if (target == "ACTIVE" && a.status != "PAUSED") return
                detox.updateActivation(a.copy(status = target))
                publishLiveBlocked()
            }

    /**
     * Synchronous mirror of the union of blocked packages across live
     * activations. The accessibility guard judges a window event against this
     * copy, so the FIRST app opened right after Start is gated immediately -
     * reading only the Room flow left a window where the emission had not landed
     * yet, the guard saw "no live activation" and the app stayed usable until
     * the next window change. Every activation write republishes this, and the
     * enforcement tickers republish every second so expiry reconciles it back
     * to the database truth.
     */
    @Volatile var liveBlockedPackages: Set<String> = emptySet()
            private set

    suspend fun publishLiveBlocked() {
        val now = System.currentTimeMillis()
        val live = detox.currentActivations().filter { DetoxCoordinator.isSourceLive(it, now) }
        liveBlockedPackages = if (live.isEmpty()) emptySet()
            else detox.packagesFor(live.map { it.profileId }).toSet()
    }

    suspend fun startManualDetox(profileId: Long, durationMinutes: Int): DetoxActivationEntity {
            val now = System.currentTimeMillis()
            val id = detox.insertActivation(DetoxActivationEntity(sourceType = DetoxSource.MANUAL.key,
                sourceId = "manual-$now", profileId = profileId, startedAt = now,
                endsAt = if (durationMinutes <= 0) 0L else now + durationMinutes * 60_000L))
            publishLiveBlocked()
            return detox.activationFor("MANUAL", "manual-$now")!!
        }

    /**
     * Lock Now is a single selector with Phone Lock and App Lock modes.
     * Starting one mode replaces any older Lock Now manual activation so a
     * stale Phone Lock (which targets every launchable app) cannot broaden a
     * later App Lock selection. Pomodoro, scheduled, and other profile
     * activations are deliberately left untouched.
     */
    suspend fun startLockNowDetox(profileId: Long, durationMinutes: Int): DetoxActivationEntity {
        val lockNowProfileIds = (
            profilesByName("Phone Lock") + profilesByName("App Lock")
        ).map { it.id }.toSet() + profileId

        currentActivations()
            .filter { it.sourceType == DetoxSource.MANUAL.key && it.profileId in lockNowProfileIds }
            .forEach { activation -> endManualDetox(activation.id) }

        return startManualDetox(profileId, durationMinutes)
    }

    suspend fun endManualDetox(activationId: Long) {
            val a = detox.currentActivations().firstOrNull { it.id == activationId } ?: return
            detox.updateActivation(a.copy(status = "ENDED", endsAt = System.currentTimeMillis()))
            publishLiveBlocked()
        }

    suspend fun startScheduledDetox(scheduleId: Long, profileId: Long, endsAt: Long): DetoxActivationEntity? {
        val src = "schedule-$scheduleId"
        val existing = detox.activationFor("SCHEDULED", src)
        if (existing != null && DetoxCoordinator.isSourceLive(existing, System.currentTimeMillis())) return existing
        val id = detox.insertActivation(DetoxActivationEntity(sourceType = DetoxSource.SCHEDULED.key,
                    sourceId = src, profileId = profileId, startedAt = System.currentTimeMillis(), endsAt = endsAt))
                publishLiveBlocked()
                return detox.activationFor("SCHEDULED", src)
            }

    suspend fun emergencyOverride(activationId: Long, minutes: Int) {
        val a = detox.currentActivations().firstOrNull { it.id == activationId } ?: return
                detox.updateActivation(a.copy(overrideUntil = System.currentTimeMillis() + minutes * 60_000L))
                publishLiveBlocked()
            }

    suspend fun currentActivations(): List<DetoxActivationEntity> = detox.currentActivations()
    suspend fun activeSchedules(): List<DetoxScheduleEntity> = detox.activeSchedules()
    suspend fun profileById(id: Long): DetoxProfileEntity? = detox.profile(id)
    /**
     * Every package a live detox session blocks: the union of the active
     * profiles' restricted apps and the global list from
     * Settings → Detox settings → Apps.
     */
    suspend fun blockedPackages(profileIds: List<Long>): List<String> =
        (detox.packagesFor(profileIds) + detox.globalPackages()).distinct()

    suspend fun saveReflection(r: WeeklyReflectionEntity) = reflections.upsert(r.copy(updatedAt = System.currentTimeMillis()))

    /** Remove a deleted node from summary membership; drop summaries left with no members. */
    suspend fun cleanupSummaryMembers(nodeId: Long, projectId: Long) {
        summaries.deleteByNode(nodeId)
        val affected = summaries.observeByProject(projectId).first()
        affected.forEach { s ->
            val remaining = s.members.filter { it != nodeId }
            if (remaining.isEmpty()) summaries.deleteById(s.id)
            else if (remaining.size != s.members.size)
                summaries.update(s.copy(memberIds = remaining.joinToString(","),
                    updatedAt = System.currentTimeMillis()))
        }
    }

    // ---- Toll Gate ----
    suspend fun getTollPass(pkg: String) = tollDao.getPass(pkg)
    fun observeLiveTollPasses(now: Long) = tollDao.observeLivePasses(now)
    suspend fun grantTollPass(pkg: String, minutes: Int, tollType: String) =
        tollDao.upsertPass(TollPassEntity(pkg, System.currentTimeMillis() + minutes * 60_000L, tollType))
    suspend fun revokeTollPass(pkg: String) = tollDao.removePass(pkg)
    suspend fun clearExpiredTollPasses() = tollDao.clearExpiredPasses(System.currentTimeMillis())

    suspend fun logTollEvent(pkg: String, profileId: Long, tollType: String, minutes: Int) =
        tollDao.logTollEvent(TollEventEntity(
            packageName = pkg, profileId = profileId, tollType = tollType, durationMinutes = minutes
        ))
    suspend fun recentTollEvents(pkg: String) = tollDao.recentEvents(pkg)
    suspend fun tollEventsForProfile(pid: Long) = tollDao.eventsForProfile(pid)
    suspend fun tollCountSince(pid: Long, since: Long) = tollDao.tollCountSince(pid, since)

    /** Check if a package currently has an active toll pass. */
    suspend fun hasActiveTollPass(pkg: String): Boolean {
        val pass = tollDao.getPass(pkg)
        return pass != null && pass.until > System.currentTimeMillis()
    }

    /** Expiry timestamp of the live toll pass for a package, or null if none. */
    suspend fun tollPassUntil(pkg: String): Long? {
        val pass = tollDao.getPass(pkg) ?: return null
        val now = System.currentTimeMillis()
        return if (pass.until > now) pass.until else null
    }
}
