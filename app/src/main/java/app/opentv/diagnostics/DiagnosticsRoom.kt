/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.diagnostics

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Deliberately a separate database file from the catalogue.
 *
 * The catalogue database holds things users care about losing (favourites, overrides, recordings),
 * so its schema changes need careful migrations. Diagnostics are disposable measurements: keeping
 * them in their own file means this feature can evolve its schema by simply starting again, and can
 * never be the reason somebody's channel list had to be rebuilt.
 */
@Database(
    entities = [StreamSession::class, ProbeResult::class, StreamStrength::class, PartStrength::class],
    version = 3,
    exportSchema = false,
)
abstract class DiagnosticsDatabase : RoomDatabase() {
    abstract fun sessions(): StreamSessionDao
    abstract fun probes(): ProbeResultDao
    abstract fun strength(): StreamStrengthDao
    abstract fun partStrength(): PartStrengthDao

    companion object {
        fun build(context: Context): DiagnosticsDatabase =
            Room.databaseBuilder(context.applicationContext, DiagnosticsDatabase::class.java, "diagnostics.db")
                .addMigrations(ADD_DAY_PARTS)
                .fallbackToDestructiveMigration()
                .build()

        /** Adds the per-part-of-day table without throwing away what was already measured. */
        private val ADD_DAY_PARTS = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `strength_by_part` (`channelId` INTEGER NOT NULL, " +
                        "`part` INTEGER NOT NULL, `ratio` REAL NOT NULL, `measured` INTEGER NOT NULL, " +
                        "`samples` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`channelId`, `part`))",
                )
            }
        }
    }
}
