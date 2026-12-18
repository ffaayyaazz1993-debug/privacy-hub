package com.privacyhub.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.TypeConverters

val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS `flashcards` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `projectId` INTEGER NOT NULL,
                `nodeId` INTEGER NOT NULL,
                `question` TEXT NOT NULL,
                `answer` TEXT NOT NULL,
                `hint` TEXT NOT NULL,
                `explanation` TEXT NOT NULL,
                `contentType` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `dueTimestamp` INTEGER NOT NULL,
                `lastReviewTimestamp` INTEGER NOT NULL,
                `stability` REAL NOT NULL,
                `difficulty` REAL NOT NULL,
                `repetitions` INTEGER NOT NULL,
                `lapses` INTEGER NOT NULL,
                `learningState` TEXT NOT NULL,
                `learningStep` INTEGER NOT NULL,
                `intervalDays` INTEGER NOT NULL,
                `schedulerVersion` INTEGER NOT NULL,
                `reviewStatus` TEXT NOT NULL,
                `archived` INTEGER NOT NULL,
                FOREIGN KEY(`nodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE,
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON DELETE CASCADE
            )""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_nodeId` ON `flashcards` (`nodeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_projectId` ON `flashcards` (`projectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_dueTimestamp` ON `flashcards` (`dueTimestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_archived` ON `flashcards` (`archived`)")
            db.execSQL("""CREATE TABLE IF NOT EXISTS `review_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `flashcardId` INTEGER NOT NULL,
                `reviewedAt` INTEGER NOT NULL,
                `rating` TEXT NOT NULL,
                `previousDueTimestamp` INTEGER NOT NULL,
                `nextDueTimestamp` INTEGER NOT NULL,
                `elapsedDays` REAL NOT NULL,
                `previousStability` REAL NOT NULL,
                `newStability` REAL NOT NULL,
                `previousDifficulty` REAL NOT NULL,
                `newDifficulty` REAL NOT NULL,
                `elapsedDurationSeconds` INTEGER NOT NULL,
                `schedulerVersion` INTEGER NOT NULL,
                FOREIGN KEY(`flashcardId`) REFERENCES `flashcards`(`id`) ON DELETE CASCADE
            )""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_logs_flashcardId` ON `review_logs` (`flashcardId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_logs_reviewedAt` ON `review_logs` (`reviewedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_review_logs_rating` ON `review_logs` (`rating`)")
            db.execSQL("""CREATE TABLE IF NOT EXISTS `scheduler_settings` (
                `id` INTEGER PRIMARY KEY NOT NULL,
                `desiredRetention` REAL NOT NULL,
                `maximumInterval` INTEGER NOT NULL,
                `newCardsPerDay` INTEGER NOT NULL,
                `reviewLimitPerDay` INTEGER NOT NULL,
                `reminderEnabled` INTEGER NOT NULL,
                `preferredReviewHour` INTEGER NOT NULL
            )""")
        }
    }

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `references` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `projectId` INTEGER NOT NULL,
            `nodeId` INTEGER NOT NULL,
            `title` TEXT NOT NULL,
            `content` TEXT NOT NULL,
            `url` TEXT NOT NULL,
            `mimeType` TEXT NOT NULL,
            `uriString` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL,
            FOREIGN KEY(`nodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_references_nodeId` ON `references` (`nodeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_references_projectId` ON `references` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_references_title` ON `references` (`title`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `routines` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `projectId` INTEGER NOT NULL,
            `nodeId` INTEGER,
            `weekdays` TEXT NOT NULL,
            `durationMinutes` INTEGER NOT NULL,
            `weeklyTarget` INTEGER NOT NULL,
            `reminderMinutes` INTEGER NOT NULL,
            `active` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routines_projectId` ON `routines` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routines_active` ON `routines` (`active`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `planned_sessions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routineId` INTEGER NOT NULL,
            `projectId` INTEGER NOT NULL,
            `nodeId` INTEGER NOT NULL,
            `scheduledAt` INTEGER NOT NULL,
            `durationMinutes` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `focusSessionId` INTEGER,
            FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`nodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_routineId` ON `planned_sessions` (`routineId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_scheduledAt` ON `planned_sessions` (`scheduledAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_status` ON `planned_sessions` (`status`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `weekly_reflections` (
            `weekStart` INTEGER PRIMARY KEY NOT NULL,
            `accomplished` TEXT NOT NULL,
            `incomplete` TEXT NOT NULL,
            `concepts` TEXT NOT NULL,
            `priority` TEXT NOT NULL,
            `updatedAt` INTEGER NOT NULL
        )""")
    }
}


val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `relationship_connectors` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `projectId` INTEGER NOT NULL,
            `sourceNodeId` INTEGER NOT NULL,
            `targetNodeId` INTEGER NOT NULL,
            `label` TEXT NOT NULL,
            `lineShape` TEXT NOT NULL,
            `lineColor` INTEGER NOT NULL,
            `lineWidth` REAL NOT NULL,
            `linePattern` TEXT NOT NULL,
            `startArrow` TEXT NOT NULL,
            `endArrow` TEXT NOT NULL,
            `sourceAnchor` REAL NOT NULL,
            `targetAnchor` REAL NOT NULL,
            `controlDx` REAL NOT NULL,
            `controlDy` REAL NOT NULL,
            `labelPosition` REAL NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`sourceNodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`targetNodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_relationship_connectors_projectId` ON `relationship_connectors` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_relationship_connectors_sourceNodeId` ON `relationship_connectors` (`sourceNodeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_relationship_connectors_targetNodeId` ON `relationship_connectors` (`targetNodeId`)")
    }
}


val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `mindmap_summaries` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `projectId` INTEGER NOT NULL,
            `parentNodeId` INTEGER NOT NULL,
            `topicNodeId` INTEGER NOT NULL,
            `memberIds` TEXT NOT NULL,
            `bracketShape` TEXT NOT NULL,
            `bracketColor` INTEGER NOT NULL,
            `bracketWidth` REAL NOT NULL,
            `topicFill` INTEGER NOT NULL,
            `topicBorder` INTEGER NOT NULL,
            `topicBorderWidth` REAL NOT NULL,
            `textSize` REAL NOT NULL,
            `textColor` INTEGER NOT NULL,
            `bold` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `updatedAt` INTEGER NOT NULL,
            FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`parentNodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`topicNodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mindmap_summaries_projectId` ON `mindmap_summaries` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mindmap_summaries_parentNodeId` ON `mindmap_summaries` (`parentNodeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_mindmap_summaries_topicNodeId` ON `mindmap_summaries` (`topicNodeId`)")
    }
}


val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `isSummaryTopic` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `mindmap_summaries` ADD COLUMN `text` TEXT NOT NULL DEFAULT ''")
        // Preserve user text, then detach old ordinary summary-topic nodes from the hierarchy.
        db.execSQL("UPDATE `mindmap_summaries` SET `text` = COALESCE((SELECT `title` FROM `nodes` " +
            "WHERE `nodes`.`id` = `mindmap_summaries`.`topicNodeId`), '')")
        db.execSQL("UPDATE `nodes` SET `parentId` = NULL, `isSummaryTopic` = 1 " +
            "WHERE `id` IN (SELECT `topicNodeId` FROM `mindmap_summaries`)")
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `boundaryThickness` REAL NOT NULL DEFAULT 1.5")
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `boundaryPadding` REAL NOT NULL DEFAULT 14")
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `boundaryColor` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `mindmap_summaries` ADD COLUMN `bracketGap` REAL NOT NULL DEFAULT 14")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `boundaryTextSize` REAL NOT NULL DEFAULT 11")
    }
}

val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `attachments` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sessions` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // One-time cleanup of orphan timers. The profile screen used to be able to
        // "start" a timer on a profile that did not exist yet (profileId = 0), leaking
        // FOCUS/STOPWATCH rows that no screen can attach to and that posted
        // notifications forever. Mark them STOPPED (history kept, stats untouched).
        // Legitimate profile-less sessions (Home quick start, timer hub) are
        // POMODORO/COUNTDOWN/INTERVAL, never STOPWATCH+FOCUS, so they are preserved.
        db.execSQL("""UPDATE `sessions` SET `status` = 'STOPPED',
                     `endTimestamp` = strftime('%s','now') * 1000,
                     `resumeTimestamp` = NULL, `pauseTimestamp` = NULL,
                     `updatedAt` = strftime('%s','now') * 1000
                     WHERE `profileId` = 0 AND `type` = 'FOCUS' AND `timerType` = 'STOPWATCH'
                       AND `status` IN ('RUNNING', 'PAUSED')""")
    }
}

/**
 * v26 → v27: to-do items can link to a mind-map node (picked through the
 * canvas zen picker in the Todo add flow). Nullable; rows stay unlinked.
 */
val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `nodeId` INTEGER")
    }
}

/**
 * v27 → v28: Todo items gain an optional calendar schedule. Intra-Planner
 * tasks use it without requiring a project or Mind Map node.
 */
val MIGRATION_27_28 = object : Migration(27, 28) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `scheduledAt` INTEGER")
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `durationMinutes` INTEGER NOT NULL DEFAULT 25")
    }
}

/**
 * v28 → v29: Planner inter/intra operability switches in settings.
 * Intra defaults ON (self-contained planner), Inter defaults OFF (linked hub).
 */
val MIGRATION_28_29 = object : Migration(28, 29) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `plannerIntraEnabled` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `plannerInterEnabled` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v29 → v30: Todo items gain optional deadline date and free-text details.
 */
val MIGRATION_29_30 = object : Migration(29, 30) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `deadlineAt` INTEGER")
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `details` TEXT NOT NULL DEFAULT ''")
    }
}

/**
 * v30 → v31: full task features. Todo items gain a recurrence rule, task-list
 * membership, and a reminder offset; new task_lists table holds the lists
 * (seeded with the default "My Tasks").
 */
val MIGRATION_30_31 = object : Migration(30, 31) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `repeatRule` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `listId` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `reminderMinutes` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `task_lists` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `colorArgb` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL
        )""")
        val myTasksColor = 0xFF1976D2.toInt()
        db.execSQL("INSERT INTO `task_lists` (`id`, `name`, `colorArgb`, `createdAt`) " +
            "VALUES (1, 'My Tasks', $myTasksColor, ${System.currentTimeMillis()})")
    }
}

/** v31 → v32: todo_items.projectId for My Projects switcher. */
val MIGRATION_31_32 = object : Migration(31, 32) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `projectId` INTEGER")
    }
}

/** v32 → v33: todo_items.subtasks (JSON list) for the task card's Subtasks section. */
val MIGRATION_32_33 = object : Migration(32, 33) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `subtasks` TEXT NOT NULL DEFAULT ''")
    }
}

/** v33 -> v34: Mind Map intra/inter-operability switches (mirror of the Planner pair). */
val MIGRATION_33_34 = object : Migration(33, 34) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `mindMapIntraEnabled` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `mindMapInterEnabled` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v34 -> v35: Focus and Detox intra/inter-operability switches (mirror of Mind Map). */
val MIGRATION_34_35 = object : Migration(34, 35) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `focusIntraEnabled` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `focusInterEnabled` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `detoxIntraEnabled` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `detoxInterEnabled` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v35 -> v36: Focus single/multi-timer mode switches. Single defaults OFF, Multi ON. */
val MIGRATION_35_36 = object : Migration(35, 36) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `focusSingleTimerEnabled` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `user_settings` ADD COLUMN `focusMultiTimerEnabled` INTEGER NOT NULL DEFAULT 1")
    }
}

/** v36 → v37: Dumb Phone quick-launch slots (Detox → INTRA → + → Dumb Phone). Additive only. */
val MIGRATION_36_37 = object : Migration(36, 37) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `dumb_phone_slots` (
            `slotIndex` INTEGER NOT NULL,
            `packageName` TEXT NOT NULL,
            `label` TEXT NOT NULL,
            PRIMARY KEY(`slotIndex`)
        )""")
    }
}

/** v37 → v38: detox profile timer mode (COUNTDOWN | INFINITE). Additive, default COUNTDOWN. */
val MIGRATION_37_38 = object : Migration(37, 38) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `detox_profiles` ADD COLUMN `timerType` TEXT NOT NULL DEFAULT 'COUNTDOWN'")
    }
}

/** v38 → v39: todo_items.mindMapId - link a task to a whole Mind Map profile. Nullable; null = none. */
val MIGRATION_38_39 = object : Migration(38, 39) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `mindMapId` INTEGER")
    }
}

/**
 * v41 → v42: focus_sessions gain todoId so a timer started from a Planner
 * task can be traced back to that task (its card shows the running timer).
 * Nullable, default null - other timers are unaffected.
 */
val MIGRATION_41_42 = object : Migration(41, 42) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `sessions` ADD COLUMN `todoId` INTEGER DEFAULT NULL")
    }
}

/**
 * v40 → v41: todo_items gain focusMode so a Planner task can surface in the
 * Focus section's single timer list when interoperability is active. Additive,
 * default off, so existing tasks are untouched.
 */
val MIGRATION_40_41 = object : Migration(40, 41) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `todo_items` ADD COLUMN `focusMode` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v39 → v40: projects gain a plannerOnly flag so the Planner's To-do
 * groupings stay out of the Mind Map section. Projects that already own
 * todo items were created from the Planner, so they are marked here.
 */
val MIGRATION_39_40 = object : Migration(39, 40) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `plannerOnly` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `projects` SET `plannerOnly` = 1 WHERE `id` IN " +
            "(SELECT DISTINCT `projectId` FROM `todo_items` WHERE `projectId` IS NOT NULL)")
    }
}

/**
 * v25 → v26: to-do items for the Planner's Todo view. Additive table.
 */
val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `todo_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `done` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL,
            `completedAt` INTEGER NOT NULL
        )""")
    }
}

val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `toll_passes` (
            `packageName` TEXT PRIMARY KEY NOT NULL,
            `until` INTEGER NOT NULL,
            `tollType` TEXT NOT NULL,
            `createdAt` INTEGER NOT NULL
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_passes_packageName` ON `toll_passes` (`packageName`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_passes_until` ON `toll_passes` (`until`)")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `toll_events` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `packageName` TEXT NOT NULL,
            `profileId` INTEGER NOT NULL,
            `tollType` TEXT NOT NULL,
            `timestamp` INTEGER NOT NULL,
            `durationMinutes` INTEGER NOT NULL
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_events_packageName` ON `toll_events` (`packageName`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_events_timestamp` ON `toll_events` (`timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_toll_events_profileId` ON `toll_events` (`profileId`)")
    }
}

/**
 * v21 → v22: detox profiles remember their own duration. The Focus ↔ Detox link
 * reads it, so it has to outlive the detox profile screen. Additive; existing
 * rows take 5, the chip value that was hard-coded before.
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `detox_profiles` ADD COLUMN `durationMinutes` INTEGER NOT NULL DEFAULT 5")
    }
}

/**
 * v22 → v23: the standalone Detox Lock block gets its own run log. Additive;
 * nothing existing is read or changed.
 */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS `detox_lock_runs` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `profileId` INTEGER NOT NULL,
            `startedAt` INTEGER NOT NULL,
            `endedAt` INTEGER NOT NULL,
            `plannedMinutes` INTEGER NOT NULL,
            `random` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            FOREIGN KEY(`profileId`) REFERENCES `detox_profiles`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_detox_lock_runs_profileId` ON `detox_lock_runs` (`profileId`)")
    }
}

/**
 * v23 → v24: calendar rebuild. Routines gain a start time of day and an accent
 * colour; planned_sessions is rebuilt so one-off sessions can exist without a
 * routine (routineId nullable) and carry their own title. Data is copied over.
 */
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `pomodoro_marks` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `sessionId` INTEGER NOT NULL,
                `blockIndex` INTEGER NOT NULL,
                `completedAt` INTEGER NOT NULL,
                `blockSeconds` INTEGER NOT NULL,
                FOREIGN KEY(`sessionId`) REFERENCES `sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )"""
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pomodoro_marks_sessionId_blockIndex` " +
                "ON `pomodoro_marks` (`sessionId`, `blockIndex`)"
        )
    }
}

val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE routines ADD COLUMN startMinute INTEGER NOT NULL DEFAULT 540")
        db.execSQL("ALTER TABLE routines ADD COLUMN colorArgb INTEGER NOT NULL DEFAULT 0")
        db.execSQL("""CREATE TABLE IF NOT EXISTS `planned_sessions_new` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `routineId` INTEGER,
            `projectId` INTEGER NOT NULL,
            `nodeId` INTEGER NOT NULL,
            `scheduledAt` INTEGER NOT NULL,
            `durationMinutes` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `focusSessionId` INTEGER,
            `title` TEXT NOT NULL,
            FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) ON DELETE CASCADE,
            FOREIGN KEY(`nodeId`) REFERENCES `nodes`(`id`) ON DELETE CASCADE
        )""")
        db.execSQL("""INSERT INTO `planned_sessions_new`
            (`id`, `routineId`, `projectId`, `nodeId`, `scheduledAt`, `durationMinutes`, `status`, `focusSessionId`, `title`)
            SELECT `id`, `routineId`, `projectId`, `nodeId`, `scheduledAt`, `durationMinutes`, `status`, `focusSessionId`, ''
            FROM `planned_sessions`""")
        db.execSQL("DROP TABLE `planned_sessions`")
        db.execSQL("ALTER TABLE `planned_sessions_new` RENAME TO `planned_sessions`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_routineId` ON `planned_sessions` (`routineId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_scheduledAt` ON `planned_sessions` (`scheduledAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_planned_sessions_status` ON `planned_sessions` (`status`)")
    }
}

@Database(
    entities = [ProjectEntity::class, NodeEntity::class, FocusSessionEntity::class, UserSettingsEntity::class,
    FlashcardEntity::class, ReviewLogEntity::class, SchedulerSettingsEntity::class,
    ReferenceEntity::class, RoutineEntity::class, PlannedSessionEntity::class, WeeklyReflectionEntity::class,
    DetoxProfileEntity::class, DetoxAppEntity::class, NodeDetoxEntity::class,
    DetoxScheduleEntity::class, DetoxActivationEntity::class, ProjectTemplateEntity::class,
    DetoxGlobalAppEntity::class, DetoxWebRuleEntity::class,
    TollPassEntity::class, TollEventEntity::class,
    CustomTimerEntity::class, RelationshipConnector::class, MindMapSummary::class,
    DetoxLockRunEntity::class, PomodoroMarkEntity::class,    TodoItemEntity::class,
    TaskListEntity::class,
            DumbPhoneSlotEntity::class],
            version = 42,
            exportSchema = true,
        )
@TypeConverters(Converters::class)
abstract class FocusMapDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun pomodoroMarkDao(): PomodoroMarkDao
    abstract fun nodeDao(): NodeDao
    abstract fun sessionDao(): SessionDao
    abstract fun settingsDao(): SettingsDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun schedulerSettingsDao(): SchedulerSettingsDao2
    abstract fun referenceDao(): ReferenceDao
    abstract fun routineDao(): RoutineDao
    abstract fun plannedSessionDao(): PlannedSessionDao
    abstract fun weeklyReflectionDao(): WeeklyReflectionDao
    abstract fun detoxDao(): DetoxDao
    abstract fun tollDao(): TollDao
    abstract fun projectTemplateDao(): ProjectTemplateDao
    abstract fun customTimerDao(): CustomTimerDao
    abstract fun connectorDao(): RelationshipConnectorDao
    abstract fun summaryDao(): MindMapSummaryDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun taskListDao(): TaskListDao
    abstract fun dumbPhoneDao(): DumbPhoneDao


    companion object {
        @Volatile private var instance: FocusMapDatabase? = null
        fun get(context: Context): FocusMapDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, FocusMapDatabase::class.java, "focusmap.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_7_9, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31, MIGRATION_31_32, MIGRATION_32_33, MIGRATION_33_34, MIGRATION_34_35, MIGRATION_35_36, MIGRATION_36_37, MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40, MIGRATION_40_41, MIGRATION_41_42).build().also { instance = it }
        }
    }
}
