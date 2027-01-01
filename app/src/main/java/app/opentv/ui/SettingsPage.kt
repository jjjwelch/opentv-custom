/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.opentv.ui.theme.isClearOverlay
import app.opentv.ui.theme.menuShape

private val VIDEO_WIDTH = LIVE_VIDEO_HEIGHT * 16f / 9f
private val PAGE_GAP = 24.dp

/**
 * The main Settings menu and every page inside it. The video window, the title and the page's buttons stay where they are on
 * the left, and [content] has the full height of the screen beside them, so what scrolls is the
 * settings and never the picture. In the clear overlay style the picture is behind everything, and
 * what stays put is a slim bar along the top.
 *
 * [scroll] makes the content one scrolling column; leave it off for a page with a list of its own.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsPage(
    title: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    showVideo: Boolean = true,
    scroll: Boolean = false,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clear = isClearOverlay
    var barHeight by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        if (clear) {
            ScreenHeader(
                title,
                modifier = Modifier.onSizeChanged { barHeight = it.height },
                icon = icon,
                subtitle = subtitle,
                showVideo = showVideo,
                actions = actions,
            )
        } else {
            Column(Modifier.width(VIDEO_WIDTH)) {
                if (showVideo) {
                    SettingsLiveVideo()
                } else {
                    // Keeps its place, so nothing jumps when the picture stops and comes back.
                    Box(Modifier.size(VIDEO_WIDTH, LIVE_VIDEO_HEIGHT).background(Color.Black, menuShape(12.dp)))
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                }
                if (subtitle != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { actions() }
            }
        }

        // One place for the content whichever way the page is laid out, so that changing the menu
        // style from the Display page keeps the cursor and the scroll position.
        val spec = if (scroll) PivotBringIntoView else LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            Column(
                Modifier
                    .padding(
                        start = if (clear) 0.dp else VIDEO_WIDTH + PAGE_GAP,
                        top = if (clear) with(LocalDensity.current) { barHeight.toDp() } + 16.dp else 0.dp,
                    )
                    .fillMaxSize()
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                content = content,
            )
        }
    }
}

/**
 * Keeps the item under the cursor about a third of the way down, so there is always something in
 * view before and after it, and a heading above the first item comes back into view too.
 */
@OptIn(ExperimentalFoundationApi::class)
private object PivotBringIntoView : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // Taller than what is left below the pivot: line up its end, or its start if it can't fit.
        val pivot = minOf(0.3f * containerSize, (containerSize - size).coerceAtLeast(0f))
        return offset - pivot
    }
}
