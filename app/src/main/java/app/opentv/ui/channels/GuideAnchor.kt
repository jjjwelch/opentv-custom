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
     * The anchor for a program just moved to sideways: its start, or the left edge of the screen
     * for one that began before that and is too long to show whole.
     */
    fun anchorFor(programme: Programme, windowStartMillis: Long, leftEdgeMillis: Long, visibleMillis: Long): Long {
        val start = programme.startUtcMillis.coerceAtLeast(windowStartMillis)
        val fits = programme.endUtcMillis - start <= visibleMillis
        return if (fits || start >= leftEdgeMillis) start else leftEdgeMillis
    }
}
