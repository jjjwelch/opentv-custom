/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.data.work

import android.content.Context
import app.opentv.core.ServiceLocator
import app.opentv.data.repo.CatalogRepository
import app.opentv.desktop.DesktopLog
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Refreshes channels and guide every three hours while the app is open, as on Android. */
object SyncWorker {
    private const val EVERY = 3 * 3_600_000L
    private const val FIRST_RETRY = 15 * 60_000L
    private const val LAST_RUN = "last_sync"
    private var now: Job? = null

    fun refreshNow(context: Context) {
        now?.cancel()
        now = scope.launch { sync(context) }
    }

    fun schedule(context: Context) {
        val prefs = context.getSharedPreferences("opentv", Context.MODE_PRIVATE)
        scope.launch {
            var retry = FIRST_RETRY
            delay((prefs.getLong(LAST_RUN, 0) + EVERY - System.currentTimeMillis()).coerceIn(0, EVERY))
            while (true) {
                if (sync(context)) {
                    prefs.edit().putLong(LAST_RUN, System.currentTimeMillis()).apply()
                    retry = FIRST_RETRY
                    delay(EVERY)
                } else {
                    delay(retry)
                    retry = (retry * 2).coerceAtMost(EVERY)
                }
            }
        }
    }

    private suspend fun sync(context: Context): Boolean = try {
        val graph = ServiceLocator.get(context)
        val time = System.currentTimeMillis()
        var fine = true
        for (source in graph.sourceRepository.enabled()) {
            when (val result = graph.catalogRepository.sync(source, time)) {
                is CatalogRepository.SyncResult.Success -> DesktopLog.write("Channels: ${result.channelCount}")
                is CatalogRepository.SyncResult.Failed -> {
                    fine = false
                    DesktopLog.write("Channels failed: ${result.reason}")
                }
            }
        }
        val summary = graph.epgRepository.syncAll(time)
        DesktopLog.write("Guide: ${summary.programmesWritten} programs, ${summary.channelsMatched} of ${summary.channelsTotal} channels matched")
        fine && summary.feedsFailed == 0
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        DesktopLog.write("Refresh failed", e)
        false
    }
}

/** Tests channel copies, now or at three in the morning if the app is open then. */
object OptimiseWorker {
    private const val NIGHTLY_HOUR = 3
    private const val NIGHTLY_BUDGET_MILLIS = 4 * 3_600_000L
    private var running: Job? = null
    private var nightly: Job? = null

    fun runNow(context: Context) {
        if (running?.isActive != true) running = start(context, manual = true, until = Long.MAX_VALUE)
    }

    fun stop(context: Context) {
        running?.cancel()
    }

    fun syncNightly(context: Context, replace: Boolean = false) {
        nightly?.cancel()
        if (!ServiceLocator.get(context).settings.optimiseNightly.value) return
        nightly = scope.launch {
            while (true) {
                delay(millisUntilNight(System.currentTimeMillis()))
                if (running?.isActive != true) {
                    running = start(context, manual = false, until = System.currentTimeMillis() + NIGHTLY_BUDGET_MILLIS)
                }
                delay(60_000)
            }
        }
    }

    private fun start(context: Context, manual: Boolean, until: Long): Job = scope.launch {
        ServiceLocator.get(context).optimizer.run(manual, until)
    }

    fun millisUntilNight(now: Long): Long {
        val next = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, NIGHTLY_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }
        return next.timeInMillis - now
    }
}
