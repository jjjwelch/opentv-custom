/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import app.opentv.data.model.Programme
import app.opentv.ui.channels.GuideAnchor
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GuideAnchorTest {
    private fun min(m: Int) = m * 60_000L
    private fun show(from: Int, to: Int) = Programme(
        feedId = 1, epgChannelId = "c", startUtcMillis = min(from), endUtcMillis = min(to), title = "$from-$to",
    )

    @Test
    fun `long shows do not pull the cursor to the right`() {
        val rows = listOf(
            listOf(show(0, 180), show(180, 240)),
            listOf(show(0, 30), show(30, 60), show(60, 90)),
            listOf(show(0, 90), show(90, 120)),
        )
        val landed = rows.map { GuideAnchor.programmeAt(it, min(0))?.title }
        assertThat(landed).containsExactly("0-180", "0-30", "0-90").inOrder()
    }

    @Test
    fun `a show about to end gives way to the next`() {
        assertThat(GuideAnchor.programmeAt(listOf(show(0, 61), show(61, 90)), min(60))?.title).isEqualTo("61-90")
    }

    @Test
    fun `a gap picks the nearest show and an empty row picks nothing`() {
        assertThat(GuideAnchor.programmeAt(listOf(show(0, 30), show(100, 130)), min(40))?.title).isEqualTo("0-30")
        assertThat(GuideAnchor.programmeAt(emptyList(), 0)).isNull()
    }

    @Test
    fun `the anchor is the start of the show, or the screen edge for a very long one`() {
        assertThat(GuideAnchor.anchorFor(show(30, 60), min(0), min(45), min(180))).isEqualTo(min(30))
        assertThat(GuideAnchor.anchorFor(show(-60, 60), min(0), min(0), min(180))).isEqualTo(min(0))
        assertThat(GuideAnchor.anchorFor(show(0, 600), min(0), min(200), min(180))).isEqualTo(min(200))
    }
}
