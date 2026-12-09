/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.data.model.Programme
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import app.opentv.R
import app.opentv.data.model.shownName
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.opentv.ui.ChannelsViewModel
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The detail pane at the top of the guide.
 *
 * As focus moves down the channel list, [row] follows it and the pane shows that channel's
 * logo alongside what's on now, how far through it is, what's next, and a synopsis when the
 * guide carries one — the "info on the EPG" people ask for before they'll judge a guide.
 * Pressing it plays the channel full-screen.
 *
 * ## Inline video
 * When [previewPlayer] is non-null the highlighted channel plays, muted, inside the card. The
 * earlier version of this that locked up cheap boxes ran a *second* decoder behind the
 * full-screen one; here there is only ever this single, muted, debounced player — and the
 * caller ([HomeScreen]) stops it before handing off to full-screen and whenever the screen is
 * backgrounded, so the device never has two decoders alive at once. Low-end boxes can turn the
 * whole thing off in settings, in which case [previewPlayer] is null and this falls back to the
 * logo. The logo stays behind the video as the shutter, so a buffering or failed stream still
 * shows something rather than a black hole.
 */
@OptIn(UnstableApi::class)
@Composable
fun GuidePreview(
    row: ChannelsViewModel.Row?,
    nowMillis: Long,
    onWatch: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenProfiles: () -> Unit,
    profileName: String,
    headerFocusRequester: FocusRequester? = null,
    previewPlayer: ExoPlayer?,
    /** Number of the channel playing in the video window, shown on the Watch bubble. */
    watchNumber: Int? = null,
    /** A programme focused in the grid; described in place of what's on now. */
    focusedProgramme: Programme? = null,
    dayLabel: String = "",
    canGoPrevDay: Boolean = false,
    onPrevDay: () -> Unit = {},
    onNextDay: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Too narrow for the video card beside the details (a tablet held upright, split screen): the
    // card is left out and the details get the width, as on a phone. Tapping a channel still plays it.
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val narrow = maxWidth < 600.dp
    Row(
        Modifier
            .fillMaxWidth()
            .height(212.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (!narrow) {
        // ---- Logo / "watch" card ----------------------------------------------------------
        Box(
            Modifier
                .fillMaxHeight()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
                .clickable(onClick = onWatch),
            contentAlignment = Alignment.Center,
        ) {
            // Logo sits behind everything as the fallback / shutter.
            if (row != null) {
                AsyncImage(
                    model = row.primary.logoUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(0.6f),
                )
            }

            // Live video on top of the logo when preview playback is on. The transparent
            // shutter means the logo behind shows through until the first frame arrives.
            if (previewPlayer != null && row != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            player = previewPlayer
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    // Only when the player actually changes. This block runs on every
                    // recomposition of the preview — which is every time the highlight moves
                    // down a channel — and handing PlayerView the same player again makes it
                    // re-attach: the surface is torn down and the decoder restarts, which is
                    // a visible stall on a cheap box and the reason the guide felt slow.
                    update = { view -> if (view.player !== previewPlayer) view.player = previewPlayer },
                )
            }

            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    listOfNotNull(stringResource(R.string.guide_watch_label), watchNumber?.toString())
                        .joinToString(" "),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        Spacer(Modifier.width(18.dp))
        }

        // ---- Now / next detail ------------------------------------------------------------
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // ---- Day navigation (Sky Q-style): ‹ Today › ----------------------------
                // Only shown once the caller wires a label in; keeps older callers unchanged.
                if (dayLabel.isNotEmpty()) {
                    IconButton(onClick = onPrevDay, enabled = canGoPrevDay) {
                        Icon(
                            Icons.Default.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.guide_prev_day),
                            tint = if (canGoPrevDay) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        )
                    }
                    Text(
                        dayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    IconButton(onClick = onNextDay) {
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.guide_next_day),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                GuideHeaderActions(onOpenSearch, onRefresh, onOpenProfiles, profileName, onOpenSettings, headerFocusRequester)
            }

            if (row == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    Text(
                        stringResource(R.string.guide_highlight_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                return@Column
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(row.primary.number?.toString(), row.shownName).joinToString("  "),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (row.variants.size > 1) {
                    Text(
                        stringResource(R.string.guide_qualities_count, row.variants.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // A focused programme block (an upcoming show) is described in place of what's on now.
            val shown = focusedProgramme ?: row.now
            val nowProg = shown
            val isLive = nowProg != null && nowMillis in nowProg.startUtcMillis until nowProg.endUtcMillis
            if (nowProg != null) {
                Text(
                    "${formatTime(nowProg.startUtcMillis)}–${formatTime(nowProg.endUtcMillis)}   ${nowProg.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                if (isLive) {
                    LinearProgressIndicator(
                        progress = { nowProg.progressAt(nowMillis) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                } else {
                    Text(
                        upcomingLabel(nowProg.startUtcMillis, nowMillis),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
                nowProg.description?.takeIf { it.isNotBlank() }?.let { synopsis ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    stringResource(R.string.guide_no_info_channel),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            (if (focusedProgramme == null) row.next else null)?.let { next ->
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.guide_next_prefix, formatTime(next.startUtcMillis), next.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    }
}

/** "Starts in 45 min", "Starts in 2 hr 10 min", "Thursday at 9:00 PM", or "Aired at" for past shows. */
private fun upcomingLabel(startMillis: Long, nowMillis: Long): String {
    val minutes = (startMillis - nowMillis) / 60_000L
    if (minutes < 0) return "Aired at ${formatTime(startMillis)}"
    val today = java.util.Calendar.getInstance().apply { timeInMillis = nowMillis }
    val then = java.util.Calendar.getInstance().apply { timeInMillis = startMillis }
    val sameDay = today.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR) &&
        today.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR)
    return when {
        minutes < 60 -> "Starts in ${minutes.coerceAtLeast(1)} min"
        sameDay && minutes < 6 * 60 -> "Starts in ${minutes / 60} hr" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""
        sameDay -> "Later today at ${formatTime(startMillis)}"
        else -> SimpleDateFormat("EEEE", Locale.US).format(Date(startMillis)) + " at ${formatTime(startMillis)}"
    }
}

private val previewTimeFormat = SimpleDateFormat("h:mm a", Locale.US)

private fun formatTime(utcMillis: Long): String = previewTimeFormat.format(Date(utcMillis))

/**
 * Search, Refresh, Profile, Settings: the side menu is gone, so everything it held lives in the
 * guide's top-right corner. Also shown above the empty/loading screens so Settings is always reachable.
 */
@Composable
fun GuideHeaderActions(
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProfiles: () -> Unit,
    profileName: String,
    onOpenSettings: () -> Unit,
    searchFocusRequester: FocusRequester? = null,
) {
    IconButton(
        onClick = onOpenSearch,
        modifier = if (searchFocusRequester != null) Modifier.focusRequester(searchFocusRequester) else Modifier,
    ) {
        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.nav_search))
    }
    IconButton(onClick = onRefresh) {
        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.guide_cd_refresh))
    }
    IconButton(onClick = onOpenProfiles) {
        Icon(Icons.Default.Person, contentDescription = profileName)
    }
    IconButton(onClick = onOpenSettings) {
        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.nav_settings))
    }
}
