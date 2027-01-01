/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import app.opentv.ui.theme.isClearOverlay
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.focus.onFocusChanged
import app.opentv.ui.theme.cursorOutline
import app.opentv.ui.theme.aeroGloss
import app.opentv.ui.theme.isSciFi
import app.opentv.ui.theme.menuShape
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.opentv.R
import app.opentv.core.ServiceLocator
import app.opentv.data.model.shownName
import app.opentv.player.LivePlaybackSession
import app.opentv.player.PlayerController
import coil.compose.AsyncImage

/** How tall the video window is everywhere it appears: the guide and every settings screen. */
val LIVE_VIDEO_HEIGHT = 188.dp

/** Opens a channel full screen. Provided by the app shell so any screen's video window can. */
val LocalWatchChannel = compositionLocalOf<(Long) -> Unit> { {} }

/**
 * The live video window: the channel's logo behind, the video on top, and a "▶ Watch 296"
 * bubble. Selecting it opens the channel full screen.
 */
@OptIn(UnstableApi::class)
@Composable
fun LiveVideoCard(
    player: ExoPlayer?,
    logoUrl: String?,
    watchNumber: Int?,
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val gloss = aeroGloss
    Box(
        modifier
            .height(LIVE_VIDEO_HEIGHT)
            .aspectRatio(16f / 9f)
            .clip(menuShape(12.dp))
            .background(Color.Black)
            .border(
                width = if (focused) 3.dp else if (isSciFi || gloss != null) 1.dp else 0.dp,
                color = when {
                    focused -> cursorOutline
                    gloss != null -> gloss.edge
                    isSciFi -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    else -> Color.Transparent
                },
                shape = menuShape(12.dp),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onWatch),
        contentAlignment = Alignment.Center,
    ) {
        // The logo sits behind as the shutter, so buffering shows something, not a black hole.
        if (logoUrl != null) {
            AsyncImage(model = logoUrl, contentDescription = null, modifier = Modifier.fillMaxSize(0.6f))
        }
        if (player != null) {
            LiveVideoSurface(player)
        }
        WatchLabel(
            watchNumber,
            Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .background(Color.Black.copy(alpha = 0.55f), menuShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** "▶ Watch 296". */
@Composable
internal fun WatchLabel(watchNumber: Int?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            listOfNotNull(stringResource(R.string.guide_watch_label), watchNumber?.toString()).joinToString(" "),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Just the picture, filling the space it is given. */
@OptIn(UnstableApi::class)
@Composable
private fun LiveVideoSurface(player: ExoPlayer) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                isFocusable = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                this.player = player
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        },
        // Only re-bind when the player really changes: re-binding the same one tears the
        // surface down and restarts the decoder, a visible stall on a cheap box.
        update = { view -> if (view.player !== player) view.player = player },
    )
}

/**
 * The clear overlay's background: the live channel at full size, tinted so that what is drawn over
 * it can be read. The app shell keeps this one view behind the guide, Search and Settings alike, so
 * going from one to another never interrupts the picture. Same decoder as the small window.
 */
@Composable
fun LiveVideoBackdrop() {
    val context = LocalContext.current
    val graph = remember { ServiceLocator.get(context) }
    val tint by graph.settings.overlayTint.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LiveVideoSurface(graph.livePlaybackSession.controller.player)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = tint.alpha)))
    }
}

/** Stands in for the video window where the video is the whole background: back to full screen. */
@Composable
fun WatchPill(watchNumber: Int?, onWatch: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    WatchLabel(
        watchNumber,
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(WATCH_PILL)
            .background(WATCH_PILL_FILL)
            .then(if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, WATCH_PILL) else Modifier)
            .clickable(onClick = onWatch)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

private val WATCH_PILL = RoundedCornerShape(24.dp)
private val WATCH_PILL_FILL = Color(0xB8060812)

/**
 * The video window on Search and the settings screens: keeps playing whatever the guide was playing (or the last
 * channel watched, if nothing is), and opens it full screen when selected.
 */
@Composable
fun SettingsLiveVideo(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val graph = remember { ServiceLocator.get(context) }
    val session = remember { graph.livePlaybackSession }
    val watch = LocalWatchChannel.current

    DisposableEffect(Unit) {
        session.attach(LivePlaybackSession.Surface.SETTINGS)
        onDispose {
            // Leaving one settings screen for another, or back to the guide: give the next screen
            // a moment to pick the video up rather than stopping it in between.
            session.prepareHandoff(LivePlaybackSession.Surface.SETTINGS)
            session.detach(LivePlaybackSession.Surface.SETTINGS)
        }
    }

    var channelId by remember { mutableStateOf(session.nowPlaying?.channelId ?: 0L) }
    var number by remember { mutableStateOf<Int?>(null) }
    var logo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        var id = session.nowPlaying?.channelId ?: 0L
        if (id == 0L) id = graph.settings.lastChannelId
        val channel = if (id != 0L) graph.catalogRepository.channel(id) else null
        if (channel != null) {
            channelId = channel.id
            number = channel.number
            logo = channel.logoUrl
            // Nothing playing (Settings opened straight after launch): start the last channel.
            if (session.nowPlaying == null) {
                val source = graph.sourceRepository.byId(channel.sourceId)
                session.playPreview(
                    PlayerController.Request(
                        url = channel.streamUrl,
                        title = channel.shownName,
                        userAgent = source?.userAgent ?: "OpenTV/0.1 (Android)",
                        isLive = true,
                        channelId = channel.id,
                    ),
                    debounce = false,
                )
            }
        }
    }

    val onWatch = {
        if (channelId != 0L) {
            session.prepareHandoff(LivePlaybackSession.Surface.PLAYER)
            watch(channelId)
        }
    }
    if (isClearOverlay) {
        // The picture is already behind the whole screen (LiveVideoBackdrop).
        WatchPill(number, onWatch, modifier)
        return
    }
    LiveVideoCard(
        player = session.controller.player,
        logoUrl = logo,
        watchNumber = number,
        onWatch = onWatch,
        modifier = modifier,
    )
}
