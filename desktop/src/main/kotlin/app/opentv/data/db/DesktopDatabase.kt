/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.opentv.data.model.Category
import app.opentv.data.model.Channel
import app.opentv.data.model.Download
import app.opentv.data.model.EpgChannelAlias
import app.opentv.data.model.EpgFeed
import app.opentv.data.model.Episode
import app.opentv.data.model.Movie
import app.opentv.data.model.PlaybackPosition
import app.opentv.data.model.Profile
import app.opentv.data.model.Programme
import app.opentv.data.model.Recording
import app.opentv.data.model.Reminder
import app.opentv.data.model.Series
import app.opentv.data.model.SeriesRule
import app.opentv.data.model.Source
import app.opentv.desktop.DesktopDirs
import kotlinx.coroutines.Dispatchers

/**
 * The same database as the Android app's, which can't share its class: that one carries upgrade
 * steps written against Android's own SQLite. The first desktop version starts at the newest
 * layout, so it has none to run yet. A layout change from here on needs a step added here too.
 */
@Database(
    entities = [
        Source::class, Category::class, Channel::class, Download::class, EpgFeed::class,
        EpgChannelAlias::class, Programme::class, Movie::class, Series::class, Episode::class,
        PlaybackPosition::class, Profile::class, Recording::class, SeriesRule::class, Reminder::class,
    ],
    version = DATABASE_VERSION,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class OpenTvDatabase : RoomDatabase() {
    abstract fun sources(): SourceDao
    abstract fun categories(): CategoryDao
    abstract fun channels(): ChannelDao
    abstract fun epgFeeds(): EpgFeedDao
    abstract fun epgAliases(): EpgChannelAliasDao
    abstract fun programmes(): ProgrammeDao
    abstract fun movies(): MovieDao
    abstract fun series(): SeriesDao
    abstract fun episodes(): EpisodeDao
    abstract fun positions(): PlaybackPositionDao
    abstract fun profiles(): ProfileDao
    abstract fun recordings(): RecordingDao
    abstract fun seriesRules(): SeriesRuleDao
    abstract fun reminders(): ReminderDao
    abstract fun downloads(): DownloadDao

    companion object {
        fun build(context: Context): OpenTvDatabase =
            Room.databaseBuilder<OpenTvDatabase>(name = DesktopDirs.data.resolve("opentv.db").path)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
