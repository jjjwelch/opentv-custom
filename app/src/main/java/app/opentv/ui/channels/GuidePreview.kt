/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.ui.theme.menuShape
import app.opentv.ui.theme.glossy
import app.opentv.ui.theme.aeroGloss
import androidx.compose.ui.graphics.RectangleShape
import app.opentv.ui.WatchLabel
import app.opentv.ui.theme.sciFiBrackets
import app.opentv.ui.theme.isClearOverlay
import app.opentv.ui.theme.isSciFi
import androidx.compose.foundation.border
import app.opentv.ui.theme.LocalGlass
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.onFocusChanged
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
import app.opentv.ui.LIVE_VIDEO_HEIGHT
import app.opentv.ui.LiveVideoCard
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
    onOpenCategories: () -> Unit,
    headerFocusRequester: FocusRequester? = null,
    onHeaderFocusChanged: (Boolean) -> Unit = {},
    videoFocusRequester: FocusRequester? = null,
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
    val sciFi = isSciFi
    val gloss = aeroGloss
    if (isClearOverlay) {
        ClearGuideHeader(
            row = row,
            nowMillis = nowMillis,
            shown = focusedProgramme ?: row?.now,
            watchNumber = watchNumber,
            onWatch = onWatch,
            videoFocusRequester = videoFocusRequester,
            dayNavigation = {
                if (dayLabel.isNotEmpty()) DayNavigation(dayLabel, canGoPrevDay, onPrevDay, onNextDay)
            },
            actions = {
                GuideHeaderActions(
                    onCategories = onOpenCategories,
                    onOpenSearch = onOpenSearch,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings,
                    categoriesFocusRequester = headerFocusRequester,
                    onCategoriesFocusChanged = onHeaderFocusChanged,
                )
            },
            modifier = modifier,
        )
        return
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(LIVE_VIDEO_HEIGHT + 24.dp)
            .then(
                // One glass panel behind the video and the description, in the same space.
                if (LocalGlass.current != null) {
                    Modifier
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .background(MaterialTheme.colorScheme.surface, menuShape(16.dp))
                        .then(
                            when {
                                sciFi -> Modifier.sciFiBrackets(MaterialTheme.colorScheme.primary, arm = 26.dp, thickness = 3.dp)
                                gloss != null -> Modifier.glossy(gloss, menuShape(16.dp))
                                else -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline, menuShape(16.dp))
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                } else {
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                },
            ),
    ) {
        LiveVideoCard(
            player = if (row != null) previewPlayer else null,
            logoUrl = row?.primary?.logoUrl,
            watchNumber = watchNumber,
            onWatch = onWatch,
            modifier = if (videoFocusRequester != null) Modifier.focusRequester(videoFocusRequester) else Modifier,
        )
        Spacer(Modifier.width(18.dp))

        // ---- Now / next detail ------------------------------------------------------------
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // ---- Day navigation (Sky Q-style): ‹ Today › ----------------------------
                // Only shown once the caller wires a label in; keeps older callers unchanged.
                if (dayLabel.isNotEmpty()) DayNavigation(dayLabel, canGoPrevDay, onPrevDay, onNextDay)
                Spacer(Modifier.weight(1f))
                GuideHeaderActions(
                    onCategories = onOpenCategories,
                    onOpenSearch = onOpenSearch,
                    onRefresh = onRefresh,
                    onOpenSettings = onOpenSettings,
                    categoriesFocusRequester = headerFocusRequester,
                    onCategoriesFocusChanged = onHeaderFocusChanged,
                )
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

            (if (focusedProgramme == null || isLive) row.next else null)?.let { next ->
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

/** ‹ Today › */
@Composable
private fun DayNavigation(dayLabel: String, canGoPrevDay: Boolean, onPrevDay: () -> Unit, onNextDay: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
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
}

/** How much of the clear overlay's header is the description; the rest above it is open video. */
private val CLEAR_INFO_HEIGHT = 74.dp

/** Where the clear overlay's tinted panel begins, down from the top of the screen. */
internal val CLEAR_PANEL_TOP = LIVE_VIDEO_HEIGHT + 24.dp - CLEAR_INFO_HEIGHT - 6.dp

/**
 * The top of the guide in the clear overlay style. The video fills the screen behind (see
 * VideoBehindGuide), so there is no window here: a small Watch button stands in for it, and the
 * description is a strip along the top of the tinted panel. Same height as the other styles.
 */
@Composable
private fun ClearGuideHeader(
    row: ChannelsViewModel.Row?,
    nowMillis: Long,
    shown: Programme?,
    watchNumber: Int?,
    onWatch: () -> Unit,
    videoFocusRequester: FocusRequester?,
    dayNavigation: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(24.dp)
    Column(modifier.fillMaxWidth().height(LIVE_VIDEO_HEIGHT + 24.dp).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            var focused by remember { mutableStateOf(false) }
            WatchLabel(
                watchNumber,
                (if (videoFocusRequester != null) Modifier.focusRequester(videoFocusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .clip(pill)
                    .background(CLEAR_BUTTON)
                    .then(if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, pill) else Modifier)
                    .clickable(onClick = onWatch)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
            Spacer(Modifier.width(12.dp))
            Box(Modifier.background(CLEAR_BUTTON, pill)) { dayNavigation() }
            Spacer(Modifier.weight(1f))
            actions()
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.fillMaxWidth().height(CLEAR_INFO_HEIGHT)) {
            if (row == null) {
                Text(
                    stringResource(R.string.guide_highlight_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                )
                return@Column
            }
            val live = shown != null && nowMillis in shown.startUtcMillis until shown.endUtcMillis
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(row.primary.number?.toString(), row.shownName).joinToString("  "),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(18.dp))
                Text(
                    if (shown == null) stringResource(R.string.guide_no_info_channel)
                    else "${formatTime(shown.startUtcMillis)}–${formatTime(shown.endUtcMillis)}   ${shown.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(2f, fill = false),
                )
                if (shown != null && !live) {
                    Spacer(Modifier.width(18.dp))
                    Text(
                        upcomingLabel(shown.startUtcMillis, nowMillis),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            shown?.description?.takeIf { it.isNotBlank() }?.let { synopsis ->
                Spacer(Modifier.height(3.dp))
                Text(
                    synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (shown != null && live) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { shown.progressAt(nowMillis) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

private val CLEAR_ICON = RoundedCornerShape(12.dp)

/** Behind the buttons that sit straight on the video. */
private val CLEAR_BUTTON = Color(0xB8060812)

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
 * Categories, Search, Refresh, Settings in the guide's top-right corner. Each has a little pill
 * above it in the color of the remote button that does the same thing (Settings → Remote buttons
 * decides which). Also shown above the empty/loading screens so Settings is always reachable.
 */
@Composable
fun GuideHeaderActions(
    onCategories: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    categoriesFocusRequester: FocusRequester? = null,
    onCategoriesFocusChanged: (Boolean) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val buttons = remember { app.opentv.core.RemoteButtons.get(context) }
    val assigned by buttons.assignments.collectAsState()
    fun pill(action: app.opentv.core.RemoteAction) =
        assigned[action]?.let { app.opentv.core.RemoteButtons.colorOf(it) }

    HeaderIcon(
        Icons.AutoMirrored.Filled.List, stringResource(R.string.guide_categories_title),
        pill(app.opentv.core.RemoteAction.CATEGORIES), onCategories,
        (if (categoriesFocusRequester != null) Modifier.focusRequester(categoriesFocusRequester) else Modifier)
            .onFocusChanged { onCategoriesFocusChanged(it.isFocused) },
    )
    HeaderIcon(Icons.Default.Search, stringResource(R.string.nav_search), pill(app.opentv.core.RemoteAction.SEARCH), onOpenSearch)
    HeaderIcon(Icons.Default.Refresh, stringResource(R.string.guide_cd_refresh), pill(app.opentv.core.RemoteAction.REFRESH), onRefresh)
    HeaderIcon(Icons.Default.Settings, stringResource(R.string.nav_settings), pill(app.opentv.core.RemoteAction.SETTINGS), onOpenSettings)
}

@Composable
private fun HeaderIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    pill: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The remote button's color, or an empty gap the same size so the icons stay level.
        Box(
            (if (isSciFi || isClearOverlay || aeroGloss != null) Modifier.padding(start = 8.dp) else Modifier)
                .size(width = 30.dp, height = 12.dp)
                .then(
                    if (pill != null) {
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pill)
                    } else Modifier,
                ),
        )
        // A filled circle marks the focused icon, so it is plain where the cursor is.
        var focused by remember { mutableStateOf(false) }
        val sciFi = isSciFi
        val clear = isClearOverlay
        val gloss = aeroGloss
        val boxed = sciFi || clear || gloss != null
        val shape = when {
            sciFi -> RectangleShape
            clear -> CLEAR_ICON
            gloss != null -> menuShape(8.dp)
            else -> CircleShape
        }
        IconButton(
            onClick = onClick,
            modifier = (if (boxed) Modifier.padding(start = 8.dp, top = 3.dp) else Modifier)
                .then(modifier)
                .onFocusChanged { focused = it.isFocused }
                .clip(shape)
                .background(
                    when {
                        focused -> MaterialTheme.colorScheme.primary
                        sciFi -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        clear -> CLEAR_BUTTON
                        else -> Color.Transparent
                    },
                )
                .then(
                    when {
                        sciFi -> Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), shape)
                        clear -> Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), shape)
                        else -> Modifier.glossy(gloss, shape)
                    },
                ),
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (focused) MaterialTheme.colorScheme.onPrimary else LocalContentColor.current,
            )
        }
    }
}
