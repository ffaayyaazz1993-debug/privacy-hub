package com.privacyhub.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.privacyhub.app.domain.model.NodeStatus
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.SessionType
import com.privacyhub.app.domain.model.TimerType

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val category: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    // True for projects created from the Planner's To-do list: they are a
    // planner-only grouping and must not surface in the Mind Map section.
    @ColumnInfo(defaultValue = "0") val plannerOnly: Boolean = false,
)

@Entity(
    tableName = "nodes",
    foreignKeys = [ForeignKey(
        entity = ProjectEntity::class,
        parentColumns = ["id"], childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("projectId"), Index("parentId")],
)
data class NodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val parentId: Long? = null,
    val title: String,
    val description: String = "",
    val notes: String = "",
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val estimatedSessions: Int = 0,
    val completedSessions: Int = 0,
    val totalFocusSeconds: Long = 0,
    val status: NodeStatus = NodeStatus.NOT_STARTED,
    val priority: Int = 0,
    val colorArgb: Int = 0,
    val icon: String = "",
    val startDate: Long = 0L,
    val dueDate: Long = 0L,
    val taskStatus: String = "",
    val dependencies: String = "",
    val collapsed: Boolean = false,
    val isSummaryTopic: Boolean = false,
    val boundaryNote: String = "",
    @ColumnInfo(defaultValue = "1.5") val boundaryThickness: Float = 1.5f,
    @ColumnInfo(defaultValue = "14") val boundaryPadding: Float = 14f,
    @ColumnInfo(defaultValue = "0") val boundaryColor: Int = 0,
    @ColumnInfo(defaultValue = "11") val boundaryTextSize: Float = 11f,
    @ColumnInfo(defaultValue = "") val attachments: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sessions",
    indices = [Index("projectId"), Index("nodeId"), Index("startTimestamp"), Index("status")],
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val nodeId: Long,
    val type: SessionType = SessionType.FOCUS,
    val startTimestamp: Long,
    val endTimestamp: Long? = null,
    val plannedDurationSeconds: Int,
    val actualDurationSeconds: Int = 0,
    val status: SessionStatus = SessionStatus.RUNNING,
    val notes: String = "",
    val review: String? = null,
    val understood: Boolean? = null,
    // Pause/resume accuracy: banked focused seconds + start of the current running segment.
    val accumulatedSeconds: Long = 0,
    val resumeTimestamp: Long? = null,
    val timerType: TimerType = TimerType.POMODORO,
    val configJson: String = "",
    val pausedSeconds: Long = 0,
    val activeSeconds: Long = 0,
    val lapsJson: String = "",
    val pauseTimestamp: Long? = null,
    // Multi-timer identity: a session row is one independent timer instance.
    val name: String = "",
    @ColumnInfo(defaultValue = "0") val profileId: Long = 0L,
        // Planner task this timer was started from (interop), null = other source.
        val todoId: Long? = null,
        val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Entity(tableName = "custom_timers", indices = [Index("name")])
data class CustomTimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val timerType: TimerType = TimerType.CUSTOM,
    val configJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "pomodoro_marks",
    indices = [Index(value = ["sessionId", "blockIndex"], unique = true)],
    foreignKeys = [ForeignKey(
        entity = FocusSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class PomodoroMarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    /** 1-based: the first completed focus block of the session. */
    val blockIndex: Int,
    /** Wall clock when this block completed. */
    val completedAt: Long,
    /** The block length this tick completed, in seconds. */
    val blockSeconds: Int,
)

@Entity(tableName = "user_settings")
data class UserSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val focusDurationSeconds: Int = 25 * 60,
    val shortBreakSeconds: Int = 5 * 60,
    val longBreakSeconds: Int = 15 * 60,
    val longBreakInterval: Int = 4,
    val soundEnabled: Boolean = true,
    val notificationEnabled: Boolean = true,
    val focusWindowEnabled: Boolean = false,
    val blackoutTransparency: Float = 0.92f,
    val theme: String = "system",
    val plannerIntraEnabled: Boolean = true,
    val plannerInterEnabled: Boolean = false,
    val mindMapIntraEnabled: Boolean = true,
    val mindMapInterEnabled: Boolean = false,
    val focusIntraEnabled: Boolean = true,
    val focusInterEnabled: Boolean = false,
    val detoxIntraEnabled: Boolean = true,
    val detoxInterEnabled: Boolean = false,
    val focusSingleTimerEnabled: Boolean = false,
    val focusMultiTimerEnabled: Boolean = true,
)

/** A recall question attached to one mind-map node. Extensible content type for future media. */
@Entity(
    tableName = "flashcards",
    foreignKeys = [
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["nodeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("nodeId"), Index("projectId"), Index("dueTimestamp"), Index("archived")],
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val nodeId: Long,
    val question: String,
    val answer: String,
    val hint: String = "",
    val explanation: String = "",
    val contentType: String = "TEXT",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val dueTimestamp: Long = System.currentTimeMillis(),
    val lastReviewTimestamp: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val learningState: String = "NEW",
    val learningStep: Int = 0,
    val intervalDays: Int = 0,
    val schedulerVersion: Int = 0,
    val reviewStatus: String = "NEW",
    val archived: Boolean = false,
)

/** One immutable review record. Never updated, so history cannot be rewritten. */
@Entity(
    tableName = "review_logs",
    foreignKeys = [ForeignKey(
        entity = FlashcardEntity::class, parentColumns = ["id"], childColumns = ["flashcardId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("flashcardId"), Index("reviewedAt"), Index("rating")],
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val flashcardId: Long,
    val reviewedAt: Long,
    val rating: String,
    val previousDueTimestamp: Long,
    val nextDueTimestamp: Long,
    val elapsedDays: Double = 0.0,
    val previousStability: Double = 0.0,
    val newStability: Double = 0.0,
    val previousDifficulty: Double = 0.0,
    val newDifficulty: Double = 0.0,
    val elapsedDurationSeconds: Int = 0,
    val schedulerVersion: Int = 0,
)

@Entity(tableName = "scheduler_settings")
data class SchedulerSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val desiredRetention: Double = 0.9,
    val maximumInterval: Int = 36500,
    val newCardsPerDay: Int = 20,
    val reviewLimitPerDay: Int = 100,
    val reminderEnabled: Boolean = false,
    val preferredReviewHour: Int = 9,
)

/** External material captured through the share target and attached to a node. */
@Entity(
    tableName = "references",
    foreignKeys = [
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["nodeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("nodeId"), Index("projectId"), Index("title")],
)
data class ReferenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val nodeId: Long,
    val title: String,
    val content: String = "",
    val url: String = "",
    val mimeType: String = "text/plain",
    val uriString: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Recurring study block; weekdays are Monday-first indexes 0..6, comma separated. */
@Entity(
    tableName = "routines",
    foreignKeys = [
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("projectId"), Index("active")],
)
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val projectId: Long,
    val nodeId: Long? = null,
    val weekdays: String = "0,1,2,3,4",
    val durationMinutes: Int = 25,
    val weeklyTarget: Int = 1,
    val reminderMinutes: Int = 0,
    val active: Boolean = true,
    // Time of day (minutes since midnight) generated sessions land at. Was a
    // hard-coded 09:00 in generatePlanned, which made every calendar block sit
    // at the same hour; 540*60 keeps legacy rows at exactly that time.
    val startMinute: Int = 9 * 60,
    // Routine accent colour as ARGB (0 = auto). Roles as the calendar's colour.
    val colorArgb: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

/** One concrete planned activity generated by a routine. Never auto-completed. */
@Entity(
    tableName = "planned_sessions",
    foreignKeys = [
        ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["nodeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId"), Index("scheduledAt"), Index("status")],
)
data class PlannedSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // Nullable since v24: a one-off session created from an empty calendar
    // slot has no routine behind it. Routine-generated rows keep their id.
    val routineId: Long?,
    val projectId: Long,
    val nodeId: Long,
    val scheduledAt: Long,
    val durationMinutes: Int = 25,
    val status: String = "PLANNED",
    val focusSessionId: Long? = null,
    // Display title for one-off sessions; routine rows leave it blank and the
    // calendar shows the node's title instead.
    val title: String = "",
)

@Entity(tableName = "weekly_reflections")
data class WeeklyReflectionEntity(
    @PrimaryKey val weekStart: Long,
    val accomplished: String = "",
    val incomplete: String = "",
    val concepts: String = "",
    val priority: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

/** A reusable attention-protection profile. */
@Entity(
    tableName = "detox_profiles",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE)],
    indices = [Index("isDefault"), Index("projectId")],
)
data class DetoxProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val isDefault: Boolean = false,
    val dndEnabled: Boolean = false,
    val pauseBehaviour: String = "KEEP", // KEEP | SUSPEND
    val emergencyEnabled: Boolean = true,
    val autoActivate: Boolean = true,
    val projectId: Long? = null,
    // Minutes every run of this profile defends for. The detox profile screen's
    // timer chip used to hold this as local state, so it reset on every visit
    // and the Focus profile screen could not read it. Now it lives here, where
    // the focus link can see it. Legacy rows get 5 (the old default chip).
    val durationMinutes: Int = 5,
        // How a run of this profile ends: COUNTDOWN runs durationMinutes then
        // releases itself; INFINITE runs until the user ends it (activation
        // endsAt = 0, the coordinator's "no end time" sentinel).
        val timerType: String = TIMER_TYPE_COUNTDOWN,
        val createdAt: Long = System.currentTimeMillis(),
    ) {
        /** True while this profile runs on the "Zero to Infinity" clock. */
        val isInfinite: Boolean get() = timerType == TIMER_TYPE_INFINITE

        companion object {
            const val TIMER_TYPE_INFINITE = "INFINITE"
            const val TIMER_TYPE_COUNTDOWN = "COUNTDOWN"
        }
    }

/**
 * One run of the standalone "Detox Lock" block on a profile screen. Deliberately
 * self-contained: its own table, its own lifecycle, and nothing else in the app
 * reads these rows — no focus timers, no detox guard, no schedules. A run that
 * reaches its planned end is COMPLETED; ending early is ABANDONED.
 */
@Entity(
    tableName = "detox_lock_runs",
    foreignKeys = [ForeignKey(entity = DetoxProfileEntity::class, parentColumns = ["id"],
        childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")],
)
data class DetoxLockRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val startedAt: Long,
    val endedAt: Long = 0L, // 0 while the lock is running
    val plannedMinutes: Int,
    val random: Boolean = false, // duration came from the "random time" button
    val status: String = "RUNNING", // RUNNING | COMPLETED | ABANDONED
)

/** One restricted package inside a profile. */
@Entity(
    tableName = "detox_apps",
    foreignKeys = [ForeignKey(entity = DetoxProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"],
        onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("packageName")],
)
data class DetoxAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val packageName: String,
    val label: String = "",
)

/** Optional per-node override of the project profile. */
@Entity(tableName = "node_detox", indices = [Index(value = ["nodeId", "profileId"])])
data class NodeDetoxEntity(
    @PrimaryKey val nodeId: Long,
    val profileId: Long? = null,
    val autoActivate: Boolean = true,
)

/** Recurring independent Detox schedule (minutes since midnight). */
@Entity(
    tableName = "detox_schedules",
    foreignKeys = [ForeignKey(entity = DetoxProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"],
        onDelete = ForeignKey.CASCADE)],
    indices = [Index("enabled")],
)
data class DetoxScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val profileId: Long,
    val weekdays: String = "0,1,2,3,4,5,6",
    val startMinute: Int = 18 * 60,
    val endMinute: Int = 19 * 60,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * An app restricted globally, independent of any detox profile. Managed by
 * Settings → Detox settings → Apps tab. No profile FK, so these rows survive
 * deleting a profile and apply whenever a detox session is live.
 */
// packageName is the primary key, so it is already uniquely indexed; adding an
// explicit Index here made Room's migration validation expect a named index the
// migration did not create (it crashed on open). Keep the entity index-free.
@Entity(tableName = "detox_global_apps")
data class DetoxGlobalAppEntity(
    @PrimaryKey val packageName: String,
    val label: String = "",
)

/**
 * A website rule managed by Settings → Detox settings → Web tab. Stored on
 * the device; the guard's URL pass consumes the enabled rows.
 */
@Entity(tableName = "detox_web_rules")
data class DetoxWebRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val host: String,
    val label: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * One activation source. Never collapse Detox to a single boolean:
 * POMODORO / SCHEDULED / MANUAL rows stay independently addressable.
 */
@Entity(
    tableName = "detox_activations",
    indices = [Index("sourceType"), Index("sourceId"), Index("status")],
)
data class DetoxActivationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceType: String,
    val sourceId: String,
    val profileId: Long,
    val startedAt: Long = System.currentTimeMillis(),
    val endsAt: Long = 0L,
    val overrideUntil: Long = 0L,
    val status: String = "ACTIVE",
    val focusSessionId: Long? = null,
)

/** Active toll pass for a package while a detox session is live. */
@Entity(tableName = "toll_passes",
    indices = [Index("packageName"), Index("until")]
)
data class TollPassEntity(
    @PrimaryKey val packageName: String,
    val until: Long,
    val tollType: String, // BREATH | RECALL | MAP
    val createdAt: Long = System.currentTimeMillis(),
)

/** Log of every toll interaction (for depth metric and review). */
@Entity(
    tableName = "toll_events",
    indices = [Index("packageName"), Index("timestamp"), Index("profileId")]
)
data class TollEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val profileId: Long,
    val tollType: String, // BREATH | RECALL | MAP | OVERRIDE | DECLINE
    val timestamp: Long = System.currentTimeMillis(),
    val durationMinutes: Int, // pass duration granted
)

/** Template provenance and suggested settings; never overwrites the project itself. */
@Entity(
    tableName = "project_templates",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"],
        onDelete = ForeignKey.CASCADE)],
)
data class ProjectTemplateEntity(
    @PrimaryKey val projectId: Long,
    val templateId: String,
    val templateVersion: Int,
    val pomodoroPresets: String = "",
    val detoxSuggestion: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Independent XMind-style link between two topics. Never changes [NodeEntity.parentId].
 * Anchors are normalized (0..1) along the node boundary; control offset is world-space.
 */
@Entity(
    tableName = "relationship_connectors",
    foreignKeys = [
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["sourceNodeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["targetNodeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("projectId"), Index("sourceNodeId"), Index("targetNodeId")],
)
data class RelationshipConnector(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val sourceNodeId: Long,
    val targetNodeId: Long,
    val label: String = "",
    val lineShape: String = "curved",      // curved | straight | angled
    val lineColor: Int = 0,                // 0 = theme colour
    val lineWidth: Float = 2.5f,
    val linePattern: String = "solid",     // solid | dashed | dotted
    val startArrow: String = "none",       // none | arrow
    val endArrow: String = "none",
    val sourceAnchor: Float = 0.5f,
    val targetAnchor: Float = 0.5f,
    val controlDx: Float = 0f,
    val controlDy: Float = 0f,
    val labelPosition: Float = 0.5f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** XMind-style summary: groups sibling topics with a bracket and an editable summary topic node. */
@Entity(
    tableName = "mindmap_summaries",
    foreignKeys = [
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["parentNodeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = NodeEntity::class, parentColumns = ["id"], childColumns = ["topicNodeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("projectId"), Index("parentNodeId"), Index("topicNodeId")],
)
data class MindMapSummary(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val parentNodeId: Long,       // branch parent shared by all members
    val topicNodeId: Long,        // summary topic node (supports ordinary child subtopics)
    val memberIds: String = "",   // comma-separated, ordered topic ids
    val bracketShape: String = "curved",
    val bracketColor: Int = 0,    // 0 = theme
    val bracketWidth: Float = 2.5f,
    @ColumnInfo(defaultValue = "14") val bracketGap: Float = 14f,
    val topicFill: Int = 0,
    val topicBorder: Int = 0,
    val topicBorderWidth: Float = 2f,
    val textSize: Float = 13f,
    val textColor: Int = 0,
    val bold: Boolean = false,
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val members: List<Long> get() = memberIds.split(',').filter { it.isNotBlank() }.mapNotNull { it.toLongOrNull() }
}

@Entity(tableName = "todo_items")
data class TodoItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    val nodeId: Long? = null,
    val scheduledAt: Long? = null,
    val durationMinutes: Int = 25,
    val deadlineAt: Long? = null,
    val details: String = "",
    // Recurrence, encoded as "TYPE:...|END:..." (e.g. "N_WEEKLY:2:1,3|AFTER:5").
    // Blank = does not repeat. Expanded in memory for calendar display.
    val repeatRule: String = "",
    // Task list membership; 1 = default "My Tasks" list.
    val listId: Long = 1L,
    // Minutes before deadlineAt the reminder fires; 0 = no reminder.
    val reminderMinutes: Int = 0,
    // Owning project (null = not in a project). My Projects list + project detail view.
    val projectId: Long? = null,
    // Subtasks as JSON [{"t":"text","d":done}, ...]; blank = none.
        val subtasks: String = "",
        // Linked Mind Map profile (the project's mind map picked from the profile
                // list, not a single node). Null = none.
                val mindMapId: Long? = null,
                // Focus mode on: the task shows up in the Focus section's single timer
                // list when interoperability is active there. Off by default.
                @ColumnInfo(defaultValue = "0") val focusMode: Boolean = false,
            )

/** User-created task list (Google Calendar's "My Tasks" list). */
@Entity(tableName = "task_lists")
data class TaskListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Int = 0xFF1976D2.toInt(),
    val createdAt: Long = System.currentTimeMillis(),
)
