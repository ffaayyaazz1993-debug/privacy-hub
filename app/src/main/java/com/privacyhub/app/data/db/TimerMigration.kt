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
