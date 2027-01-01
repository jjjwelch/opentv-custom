/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.text.format

object DateUtils {
    const val MINUTE_IN_MILLIS = 60_000L

    fun formatElapsedTime(seconds: Long): String {
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    fun getRelativeTimeSpanString(time: Long, now: Long, resolution: Long): CharSequence {
        val minutes = (now - time) / MINUTE_IN_MILLIS
        fun ago(count: Long, unit: String) = "$count $unit${if (count == 1L) "" else "s"} ago"
        return when {
            minutes < 60 -> ago(minutes, "minute")
            minutes < 24 * 60 -> ago(minutes / 60, "hour")
            minutes < 7 * 24 * 60 -> ago(minutes / (24 * 60), "day")
            else -> java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date(time))
        }
    }
}
