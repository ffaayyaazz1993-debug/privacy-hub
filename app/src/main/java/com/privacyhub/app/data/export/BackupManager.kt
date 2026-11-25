package com.privacyhub.app.data.export

import com.google.gson.Gson
import com.privacyhub.app.data.db.FlashcardEntity
import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.db.ReviewLogEntity
import com.privacyhub.app.data.db.SchedulerSettingsEntity
import com.privacyhub.app.data.db.NodeEntity
import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.data.db.DetoxAppEntity
import com.privacyhub.app.data.db.DetoxProfileEntity
import com.privacyhub.app.data.db.DetoxScheduleEntity
import com.privacyhub.app.data.db.NodeDetoxEntity
import com.privacyhub.app.data.db.PlannedSessionEntity
import com.privacyhub.app.data.db.ProjectTemplateEntity
import com.privacyhub.app.data.db.ProjectEntity
import com.privacyhub.app.data.db.CustomTimerEntity
import com.privacyhub.app.data.db.ReferenceEntity
import com.privacyhub.app.data.db.RelationshipConnector
import com.privacyhub.app.data.db.MindMapSummary
import com.privacyhub.app.data.db.RoutineEntity
import com.privacyhub.app.data.db.WeeklyReflectionEntity
import com.privacyhub.app.data.db.UserSettingsEntity
import com.privacyhub.app.data.repo.FocusMapRepository
import kotlinx.coroutines.flow.first

/** Open-JSON export/import so users are never locked in. Import merges (remaps ids). */
class BackupManager(private val repo: FocusMapRepository) {
    data class Backup(
        val version: Int = 10,
        val exportedAt: Long = System.currentTimeMillis(),
        val projects: List<ProjectEntity> = emptyList(),
        val nodes: List<NodeEntity> = emptyList(),
        val sessions: List<FocusSessionEntity> = emptyList(),
        val settings: UserSettingsEntity? = null,
        val flashcards: List<FlashcardEntity> = emptyList(),
        val reviewLogs: List<ReviewLogEntity> = emptyList(),
        val schedulerSettings: SchedulerSettingsEntity? = null,
        val references: List<ReferenceEntity> = emptyList(),
        val routines: List<RoutineEntity> = emptyList(),
        val plannedSessions: List<PlannedSessionEntity> = emptyList(),
        val weeklyReflections: List<WeeklyReflectionEntity> = emptyList(),
        val detoxProfiles: List<DetoxProfileEntity> = emptyList(),
        val detoxApps: List<DetoxAppEntity> = emptyList(),
        val detoxSchedules: List<DetoxScheduleEntity> = emptyList(),
        val detoxActivations: List<DetoxActivationEntity> = emptyList(),
        val nodeDetox: List<NodeDetoxEntity> = emptyList(),
        val projectTemplates: List<ProjectTemplateEntity> = emptyList(),
        val customTimers: List<CustomTimerEntity> = emptyList(),
        val connectors: List<RelationshipConnector> = emptyList(),
        val summaries: List<MindMapSummary> = emptyList(),
    )

    companion object {
        private val gson = Gson()
        fun serialize(backup: Backup): String = gson.toJson(backup)
        fun deserialize(json: String): Backup? = try { gson.fromJson(json, Backup::class.java) } catch (_: Exception) { null }

        /** Recovery copy of the legacy hierarchy data (node id -> parent id). */
        fun legacyHierarchySnapshot(nodes: List<NodeEntity>): String = gson.toJson(
            nodes.map { mapOf("id" to it.id, "projectId" to it.projectId,
                "parentId" to it.parentId, "title" to it.title) }
        )

        /** Remap node ids into a fresh project. Returns (rebuilt node, originalId) in insert-safe parent order. */
        fun remapNodes(nodes: List<NodeEntity>, newProjectId: Long): List<Pair<NodeEntity, Long>> {
            val result = mutableListOf<Pair<NodeEntity, Long>>()
            val idMap = HashMap<Long, Long>()
            var nextId = 1L
            val remaining = nodes.toMutableList()
            while (remaining.isNotEmpty()) {
                val ready = remaining.filter { it.parentId == null || idMap.containsKey(it.parentId) }
                if (ready.isEmpty()) break
                for (n in ready) {
                    val newId = nextId++
                    result += (n.copy(id = newId, projectId = newProjectId, parentId = n.parentId?.let { idMap[it] }) to n.id)
                    idMap[n.id] = newId
                }
                remaining.removeAll(ready.toSet())
            }
            return result
        }
    }

    suspend fun exportJson(): String = serialize(Backup(
        projects = repo.projects.observeAll().first(),
        nodes = repo.nodes.observeAll().first(),
        sessions = repo.sessions.observeAll().first(),
        settings = repo.settings.get(),
        flashcards = repo.cards.observeAll().first(),
        reviewLogs = repo.reviewLogs.observeAll().first(),
        schedulerSettings = repo.schedulerSettings.get(),
        references = repo.references.observeAll().first(),
        routines = repo.routines.observeAll().first(),
        plannedSessions = repo.planned.observeAll().first(),
        weeklyReflections = repo.reflections.observeAll().first(),
        detoxProfiles = repo.detox.observeProfiles().first(),
        detoxApps = repo.detox.observeAllApps(),
        detoxSchedules = repo.detox.observeSchedules().first(),
        detoxActivations = repo.detox.observeHistory().first(),
        nodeDetox = repo.detox.observeNodeConfigs(),
        projectTemplates = repo.projectTemplates.getAll(),
        customTimers = repo.allCustomTimers(),
    ))

    /** Returns the number of projects imported. Existing data is preserved. */
    suspend fun importJson(json: String): Int {
        val backup = deserialize(json) ?: throw IllegalArgumentException("Invalid or unsupported FocusMap backup file")
        if (backup.version > 10) throw IllegalArgumentException("Backup version ${backup.version} is newer than supported (10)")
        val projectsIn = backup.projects.orEmpty()
        val nodesIn = backup.nodes.orEmpty()
        val sessionsIn = backup.sessions.orEmpty()
        val cardsIn = backup.flashcards.orEmpty()
        val logsIn = backup.reviewLogs.orEmpty()
        val refsIn = backup.references.orEmpty()
        val routinesIn = backup.routines.orEmpty()
        val plannedIn = backup.plannedSessions.orEmpty()
        val dProfilesIn = backup.detoxProfiles.orEmpty()
        val dAppsIn = backup.detoxApps.orEmpty()
        val dSchedulesIn = backup.detoxSchedules.orEmpty()
        val dActivationsIn = backup.detoxActivations.orEmpty()
        val nodeDetoxIn = backup.nodeDetox.orEmpty()
        val templatesIn = backup.projectTemplates.orEmpty()
        val customTimersIn = backup.customTimers.orEmpty()
        var count = 0
        for (p in projectsIn) {
            val now = System.currentTimeMillis()
            val newPid = repo.projects.insert(p.copy(id = 0, createdAt = now, updatedAt = now))
            val idMap = HashMap<Long, Long>()
            val remaining = nodesIn.filter { it.projectId == p.id }.toMutableList()
            while (remaining.isNotEmpty()) {
                val ready = remaining.filter { it.parentId == null || idMap.containsKey(it.parentId) }
                if (ready.isEmpty()) break
                for (n in ready) {
                    val newId = repo.nodes.insert(n.copy(id = 0, projectId = newPid,
                        parentId = n.parentId?.let { idMap[it] }, createdAt = now, updatedAt = now))
                    idMap[n.id] = newId
                }
                remaining.removeAll(ready.toSet())
            }
            val existing = repo.connectors.observeByProject(newPid).first()
            for (conn in backup.connectors.orEmpty().filter { it.projectId == p.id }) {
                val src = idMap[conn.sourceNodeId] ?: continue
                val dst = idMap[conn.targetNodeId] ?: continue
                if (src == dst) continue
                val duplicate = existing.any { it.sourceNodeId == src && it.targetNodeId == dst && it.label == conn.label }
                if (!duplicate) repo.connectors.insert(conn.copy(id = 0, projectId = newPid,
                    sourceNodeId = src, targetNodeId = dst, createdAt = now, updatedAt = now))
            }
            for (sum in backup.summaries.orEmpty().filter { it.projectId == p.id }) {
                val parent = idMap[sum.parentNodeId] ?: continue
                val topic = idMap[sum.topicNodeId] ?: continue
                val refs = sum.members.mapNotNull { idMap[it] }
                if (refs.isEmpty()) continue
                repo.summaries.insert(sum.copy(id = 0, projectId = newPid, parentNodeId = parent,
                    topicNodeId = topic, memberIds = refs.joinToString(","),
                    createdAt = now, updatedAt = now))
            }
            for (sess in sessionsIn.filter { it.projectId == p.id }) {
                val newNode = idMap[sess.nodeId] ?: continue
                repo.sessions.insert(sess.copy(id = 0, projectId = newPid, nodeId = newNode))
            }
            val cardMap = HashMap<Long, Long>()
            for (c in cardsIn.filter { it.projectId == p.id }) {
                val newNode = idMap[c.nodeId] ?: continue
                val newId = repo.cards.insert(c.copy(id = 0, projectId = newPid, nodeId = newNode))
                cardMap[c.id] = newId
            }
            for (log in logsIn.filter { cardMap.containsKey(it.flashcardId) }) {
                repo.reviewLogs.insert(log.copy(id = 0, flashcardId = cardMap[log.flashcardId]!!))
            }
            for (ref in refsIn.filter { it.projectId == p.id }) {
                val nid = idMap[ref.nodeId] ?: continue
                repo.references.insert(ref.copy(id = 0, projectId = newPid, nodeId = nid))
            }
            val routineMap = HashMap<Long, Long>()
            for (r in routinesIn.filter { it.projectId == p.id }) {
                val nid = r.nodeId?.let { idMap[it] }
                val rid = repo.routines.insert(r.copy(id = 0, projectId = newPid, nodeId = nid))
                routineMap[r.id] = rid
            }
            for (ps in plannedIn.filter { routineMap.containsKey(it.routineId) }) {
                val nid = idMap[ps.nodeId] ?: continue
                repo.planned.insert(ps.copy(id = 0, routineId = routineMap[ps.routineId]!!,
                    projectId = newPid, nodeId = nid))
            }
            val profileMap = HashMap<Long, Long>()
            for (dp in dProfilesIn.filter { it.projectId == null || it.projectId == p.id }) {
                val newProfileId = repo.detox.insertProfile(dp.copy(id = 0, projectId = if (dp.projectId == p.id) newPid else dp.projectId))
                profileMap[dp.id] = newProfileId
            }
            for (da in dAppsIn.filter { profileMap.containsKey(it.profileId) }) {
                repo.detox.insertApp(da.copy(id = 0, profileId = profileMap[da.profileId]!!))
            }
            for (ds in dSchedulesIn.filter { profileMap.containsKey(it.profileId) }) {
                repo.detox.insertSchedule(ds.copy(id = 0, profileId = profileMap[ds.profileId]!!))
            }
            for (nd in nodeDetoxIn.filter { idMap.containsKey(it.nodeId) }) {
                repo.detox.upsertNode(nd.copy(nodeId = idMap[nd.nodeId]!!, profileId = nd.profileId?.let { profileMap[it] }))
            }
            for (act in dActivationsIn.filter { profileMap.containsKey(it.profileId) }) {
                repo.detox.insertActivation(act.copy(id = 0, profileId = profileMap[act.profileId]!!))
            }
            templatesIn.firstOrNull { it.projectId == p.id }?.let {
                repo.projectTemplates.upsert(it.copy(projectId = newPid))
            }
            count++
        }
        backup.schedulerSettings?.let { repo.schedulerSettings.upsert(it.copy(id = 1)) }
        backup.weeklyReflections.orEmpty().forEach { repo.reflections.upsert(it) }
        customTimersIn.forEach { repo.customTimers.insert(it.copy(id = 0)) }
        return count
    }
}
