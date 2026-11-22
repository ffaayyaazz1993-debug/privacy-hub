package com.privacyhub.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Additive only: old rows keep their ids, parents, sessions and statistics. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `colorArgb` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `nodes` ADD COLUMN `icon` TEXT NOT NULL DEFAULT ''")
    }
}
