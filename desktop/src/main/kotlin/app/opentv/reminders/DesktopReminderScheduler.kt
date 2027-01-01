/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.reminders

import android.content.Context
import app.opentv.R
import app.opentv.core.PlayRequests
import app.opentv.core.ServiceLocator
import app.opentv.desktop.DesktopMessages
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Program reminders, which here only go off while the app is open. */
object ReminderScheduler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val waiting = ConcurrentHashMap<Long, Job>()

    fun set(context: Context, reminderId: Long, triggerAtMillis: Long) {
        waiting.remove(reminderId)?.cancel()
        waiting[reminderId] = scope.launch {
            // In short steps, so that a computer that slept in between still gets the time right.
            while (true) {
                val left = triggerAtMillis - System.currentTimeMillis()
                if (left <= 0) break
                delay(left.coerceAtMost(30_000))
            }
            waiting.remove(reminderId)
            val repo = ServiceLocator.get(context).reminderRepository
            val reminder = repo.byId(reminderId) ?: return@launch
            DesktopMessages.show("${reminder.title}\n${context.getString(R.string.reminder_starting_now, reminder.channelName)}", 15_000)
            java.awt.Toolkit.getDefaultToolkit().beep()
            if (reminder.autoTune) PlayRequests.request(reminder.channelId)
            repo.markFired(reminderId)
        }
    }

    fun cancel(context: Context, reminderId: Long) {
        waiting.remove(reminderId)?.cancel()
    }
}
