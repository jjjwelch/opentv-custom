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
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.opentv.desktop.DesktopDirs
import kotlinx.coroutines.Dispatchers

/** The Android app's diagnostics database. Only measurements, so a change of layout starts it afresh. */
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
            Room.databaseBuilder<DiagnosticsDatabase>(name = DesktopDirs.data.resolve("diagnostics.db").path)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
