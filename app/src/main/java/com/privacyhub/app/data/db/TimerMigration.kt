package com.privacyhub.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Additive v7: new timer modes and reusable configurations. Old rows stay POMODORO. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN timerType TEXT NOT NULL DEFAULT 'POMODORO'")
        db.execSQL("ALTER TABLE sessions ADD COLUMN configJson TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sessions ADD COLUMN pausedSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sessions ADD COLUMN activeSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sessions ADD COLUMN lapsJson TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sessions ADD COLUMN pauseTimestamp INTEGER")
        db.execSQL("UPDATE sessions SET activeSeconds = actualDurationSeconds WHERE activeSeconds = 0")
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_timers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, timerType TEXT NOT NULL, configJson TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_custom_timers_name ON custom_timers(name)")
    }
}

/** Additive v8: multiple concurrent timer instances (name + creation/update stamps). */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sessions ADD COLUMN name TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sessions ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sessions ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE sessions SET createdAt = startTimestamp, updatedAt = startTimestamp WHERE createdAt = 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_sessions_status ON sessions(status)")
    }
}


/**
 * Room compares column defaults exactly. The earlier v7/v8 ALTER TABLE statements added
 * DEFAULT literals that the entity does not declare, so rebuild the table instead of
 * altering it. All rows, IDs and history are preserved.
 */
private const val SESSIONS_DDL =
    "CREATE TABLE IF NOT EXISTS `sessions_new` (" +
        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
        "`projectId` INTEGER NOT NULL, `nodeId` INTEGER NOT NULL, `type` TEXT NOT NULL, " +
        "`startTimestamp` INTEGER NOT NULL, `endTimestamp` INTEGER, " +
        "`plannedDurationSeconds` INTEGER NOT NULL, `actualDurationSeconds` INTEGER NOT NULL, " +
        "`status` TEXT NOT NULL, `notes` TEXT NOT NULL, `review` TEXT, `understood` INTEGER, " +
        "`accumulatedSeconds` INTEGER NOT NULL, `resumeTimestamp` INTEGER, " +
        "`timerType` TEXT NOT NULL, `configJson` TEXT NOT NULL, " +
        "`pausedSeconds` INTEGER NOT NULL, `activeSeconds` INTEGER NOT NULL, " +
        "`lapsJson` TEXT NOT NULL, `pauseTimestamp` INTEGER, " +
        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"

private fun SupportSQLiteDatabase.rebuildSessions(columns: String, select: String) {
    execSQL(SESSIONS_DDL)
    execSQL("INSERT INTO sessions_new ($columns) SELECT $select FROM sessions")
    execSQL("DROP TABLE sessions")
    execSQL("ALTER TABLE sessions_new RENAME TO sessions")
    execSQL("CREATE INDEX IF NOT EXISTS index_sessions_projectId ON sessions(projectId)")
    execSQL("CREATE INDEX IF NOT EXISTS index_sessions_nodeId ON sessions(nodeId)")
    execSQL("CREATE INDEX IF NOT EXISTS index_sessions_startTimestamp ON sessions(startTimestamp)")
    execSQL("CREATE INDEX IF NOT EXISTS index_sessions_status ON sessions(status)")
}

/** v7 rows predate the multi-timer identity columns. */
val MIGRATION_7_9 = object : Migration(7, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.rebuildSessions(
            "id, projectId, nodeId, type, startTimestamp, endTimestamp, plannedDurationSeconds, " +
                "actualDurationSeconds, status, notes, review, understood, accumulatedSeconds, " +
                "resumeTimestamp, timerType, configJson, pausedSeconds, activeSeconds, lapsJson, " +
                "pauseTimestamp, name, createdAt, updatedAt",
            "id, projectId, nodeId, type, startTimestamp, endTimestamp, plannedDurationSeconds, " +
                "actualDurationSeconds, status, notes, review, understood, accumulatedSeconds, " +
                "resumeTimestamp, timerType, configJson, pausedSeconds, activeSeconds, lapsJson, " +
                "pauseTimestamp, '', startTimestamp, startTimestamp")
    }
}

/** Repairs databases already migrated by the broken v8 ALTER TABLE path. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.rebuildSessions(
            "id, projectId, nodeId, type, startTimestamp, endTimestamp, plannedDurationSeconds, " +
                "actualDurationSeconds, status, notes, review, understood, accumulatedSeconds, " +
                "resumeTimestamp, timerType, configJson, pausedSeconds, activeSeconds, lapsJson, " +
                "pauseTimestamp, name, createdAt, updatedAt",
            "id, projectId, nodeId, type, startTimestamp, endTimestamp, plannedDurationSeconds, " +
                "actualDurationSeconds, status, notes, review, understood, accumulatedSeconds, " +
                "resumeTimestamp, timerType, configJson, pausedSeconds, activeSeconds, lapsJson, " +
                "pauseTimestamp, name, createdAt, updatedAt")
    }
}
