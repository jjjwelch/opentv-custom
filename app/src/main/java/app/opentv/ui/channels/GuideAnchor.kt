/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.data.model.Programme

/**
 * Which program Up and Down land on when the cursor is on a program rather than a channel.
 *
 * The cursor keeps to one moment in time (the "anchor": where the program you last moved sideways
 * to begins), so it runs straight down the guide. Picking whatever block is nearest on screen, as
 * the system does by itself, drifts right a little with every long show.
 */
internal object GuideAnchor {
    /** Looks just past the anchor, so a show with a minute left doesn't win over the next one. */
    private const val LOOK_PAST_MILLIS = 2 * 60_000L

    /** The program on at [anchorMillis], or failing that the nearest one; null if there are none. */
    fun programmeAt(programmes: List<Programme>, anchorMillis: Long): Programme? {
        val moment = anchorMillis + LOOK_PAST_MILLIS
        return programmes.firstOrNull { moment >= it.startUtcMillis && moment < it.endUtcMillis }
            ?: programmes.minByOrNull {
                if (it.startUtcMillis > moment) it.startUtcMillis - moment else moment - it.endUtcMillis
            }
    }

    /**
     * The slot to use for [anchorMillis] at [nowMillis]: one that has gone by means "what's on now",
     * so a show that began a while ago doesn't lead to one that has already finished next door.
     * Whole minutes, so the rows are not worked out again on every press.
     */
    fun slotFor(anchorMillis: Long, nowMillis: Long): Long = maxOf(anchorMillis, nowMillis - nowMillis % 60_000L)

    /**
     * The slot that keeps the cursor on [programme] when the guide has just been read again, or
     * [anchorMillis] when that program is no longer listed (or there was none).
     */
    fun slotAfterRefresh(
        programme: Programme?,
        anchorMillis: Long,
        programmes: List<Programme>,
        windowStartMillis: Long,
    ): Long {
        val moment = anchorMillis.coerceAtLeast(windowStartMillis)
        val same = programme?.let { p -> programmes.firstOrNull { p.isSameShowAs(it) } } ?: return moment
        return if (programmeAt(programmes, moment) === same) moment else same.startUtcMillis.coerceAtLeast(windowStartMillis)
    }

    private fun Programme.isSameShowAs(other: Programme) =
        startUtcMillis == other.startUtcMillis && title == other.title

    /**
     * The anchor for a program just moved to sideways: its start, or the left edge of the screen
     * for one that began before that and is too long to show whole.
     */
    fun anchorFor(programme: Programme, windowStartMillis: Long, leftEdgeMillis: Long, visibleMillis: Long): Long {
        val start = programme.startUtcMillis.coerceAtLeast(windowStartMillis)
        val fits = programme.endUtcMillis - start <= visibleMillis
        return if (fits || start >= leftEdgeMillis) start else leftEdgeMillis
    }
}
