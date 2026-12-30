/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.ui.theme.glossy
import app.opentv.ui.theme.aeroGloss
import app.opentv.ui.theme.sciFiBrackets
import app.opentv.ui.theme.isClearOverlay
import app.opentv.ui.theme.menuShape
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.runtime.snapshotFlow
import app.opentv.ui.keyToDigit
import app.opentv.ui.appendDigit
import app.opentv.ui.NumberEntryBubble
import app.opentv.ui.NUMBER_ENTRY_TIMEOUT_MILLIS
import app.opentv.ui.NUMBER_ENTRY_MAX_DIGITS
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.ui.window.Dialog
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.core.findActivity
import app.opentv.core.requestIgnoreBatteryOptimizations
import app.opentv.data.model.Channel
import app.opentv.data.model.Programme
import app.opentv.data.model.Reminder
import app.opentv.data.model.shownName
import app.opentv.player.ExternalPlayer
import app.opentv.reminders.ReminderScheduler
import app.opentv.player.PlaybackQueue
import app.opentv.player.PlayerController
import app.opentv.player.LivePlaybackSession
import app.opentv.ui.ChannelsViewModel
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Live TV: a category rail on the left, the channel list on the right.
 *
 * The rail is vertical because provider category lists run to dozens of entries and a
 * horizontal chip row hides all but the first few — on a d-pad, anything you cannot see
 * you cannot reach. Favourites and All are pinned at the top.
 *
 * The list shows what is on *now* and *next* against every channel. That doubles as a
 * permanent, glanceable health indicator for the guide: when the EPG stops updating, these
 * lines say so honestly instead of going quietly stale.
 */
@Composable
fun HomeScreen(
    hasSources: Boolean,
    isSyncing: Boolean,
    onPlayChannel: (Channel) -> Unit,
    onAddSource: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    onPlayCatchup: (mediaKey: String, url: String, title: String, ua: String) -> Unit = { _, _, _, _ -> },
    viewModel: ChannelsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val graph = remember { ServiceLocator.get(context) }
    val settings = remember { graph.settings }
    val previewSetting by settings.guidePreviewVideo.collectAsState()
    val previewEnabled = previewSetting
    val liveSession = remember { graph.livePlaybackSession }
    val previewMode by settings.guidePreviewMode.collectAsState()
    val channelLayout by settings.channelLayout.collectAsState()
    val guideRows by settings.guideRows.collectAsState()

    val categories by viewModel.visibleCategoryGroups.collectAsState()
    val rows by viewModel.rows.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()
    val favouritesOnly by viewModel.favouritesOnly.collectAsState()
    val allSources by viewModel.sources.collectAsState()
    // A provider switched off in Settings → Providers has no channels here, so it gets no chip.
    val sources = remember(allSources) { allSources.filter { it.enabled } }
    val selectedSource by viewModel.selectedSource.collectAsState()
    val windowStart by viewModel.windowStartMillis.collectAsState()
    // How many days ahead the guide is scrolled (0 = live now). Drives the ‹ Today › nav.
    val guideDayOffset by viewModel.guideDayOffset.collectAsState()
    // Tri-state: null = still checking the catalogue, true = channels on disk, false = confirmed
    // empty. Drives the choice between the loading spinner and a recoverable error below.
    val channelsPresent by viewModel.channelsPresent.collectAsState()

    // The highlight is where the d-pad is in the grid. The preview stream is selected separately:
    // by default it remains on the last full-screen channel, with focus-following available as a
    // setting for viewers who prefer the old browse-to-preview behaviour.
    var highlightedRow by remember { mutableStateOf<ChannelsViewModel.Row?>(null) }
    // The programme block with focus, if any, with its row's key: the preview describes it.
    var focusedProgramme by remember { mutableStateOf<Pair<Any, app.opentv.data.model.Programme>?>(null) }
    var currentChannelId by remember { mutableLongStateOf(settings.lastChannelId) }
    var pendingGuideReturnSelection by remember { mutableStateOf(true) }
    var returnFilterResetAttempted by remember { mutableStateOf(false) }
    var guideFocusTargetKey by remember { mutableStateOf<Any?>(null) }
    var guideFocusRequestId by remember { mutableIntStateOf(0) }
    val previewSound by settings.guidePreviewSound.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // A scope for the menus' one-off jobs (external player, reminders, catch-up links).
    val recordScope = rememberCoroutineScope()
    // The programme the user pressed OK on in the grid — drives the per-programme menu.
    var recordTarget by remember { mutableStateOf<Pair<ChannelsViewModel.Row, Programme>?>(null) }
    // The channel whose OK menu (Watch / Favourite / Later) is open.
    var channelMenu by remember { mutableStateOf<ChannelsViewModel.Row?>(null) }
    // A held Select opens the dialog before release. While true, the dialog consumes that same
    // press's repeats and key-up so its initially focused Watch action cannot activate itself.
    var guardChannelMenuSelectUntilRelease by remember { mutableStateOf(false) }
    var channelMenuReleaseJob by remember { mutableStateOf<Job?>(null) }
    fun armChannelMenuSelectGuard() {
        channelMenuReleaseJob?.cancel()
        channelMenuReleaseJob = null
        guardChannelMenuSelectUntilRelease = true
    }
    fun releaseChannelMenuSelectGuardAfterEventTail() {
        channelMenuReleaseJob?.cancel()
        channelMenuReleaseJob = recordScope.launch {
            // Compose can synthesize the focused row's click immediately after key-up. Keep every
            // menu action inert until that tail of the original held press has drained.
            delay(CHANNEL_MENU_RELEASE_TAIL_MILLIS)
            guardChannelMenuSelectUntilRelease = false
            channelMenuReleaseJob = null
        }
    }
    fun clearChannelMenuSelectGuard() {
        channelMenuReleaseJob?.cancel()
        channelMenuReleaseJob = null
        guardChannelMenuSelectUntilRelease = false
    }

    // ---- Categories panel ---------------------------------------------------------------------
    // Closed until the Categories icon (or the remote's Categories button) opens it, so the guide
    // gets the whole width. Right or Back closes it again and returns to the icons.
    var railExpanded by remember { mutableStateOf(false) }
    val railWidth by animateDpAsState(
        targetValue = if (railExpanded) RAIL_WIDTH else 0.dp,
        label = "railWidth",
    )
    val railFocusRequester = remember { FocusRequester() }
    // The Categories icon in the guide's top-right corner: the panel returns focus here when it
    // closes, and Up from the top of the panel lands here too.
    val headerFocusRequester = remember { FocusRequester() }
    // The video window at the top left: Left from the channel list jumps up to it.
    val videoFocusRequester = remember { FocusRequester() }
    val railListState = rememberLazyListState()
    var railHasFocus by remember { mutableStateOf(false) }
    // Set when LEFT reopens the rail. It remains true until the rail confirms that one of its
    // entries owns focus, so another LEFT cannot escape to the app-wide navigation rail while the
    // width animation or a busy guide frame is still in progress.
    var pendingRailFocus by remember { mutableStateOf(false) }
    fun openCategories() {
        railExpanded = true
        pendingRailFocus = true
    }
    // Set when the panel closes: keep asking for the Categories icon until it really has focus,
    // because the closing panel and the guide can both still be settling focus for a few frames.
    var headerHasFocus by remember { mutableStateOf(false) }
    var pendingHeaderFocus by remember { mutableStateOf(false) }
    fun closeCategories() {
        railExpanded = false
        pendingRailFocus = false
        pendingHeaderFocus = true
    }
    LaunchedEffect(pendingHeaderFocus) {
        var tries = 0
        while (pendingHeaderFocus && !headerHasFocus && tries < 40) {
            delay(RAIL_FOCUS_RETRY_MILLIS)
            runCatching { headerFocusRequester.requestFocus() }
            tries++
        }
        pendingHeaderFocus = false
    }
    // The remote's Categories button (handled by the app shell) asks for the panel this way.
    val categoriesRequested by app.opentv.core.RemoteCommands.openCategories.collectAsState()
    LaunchedEffect(categoriesRequested) {
        if (categoriesRequested) {
            app.opentv.core.RemoteCommands.openCategories.value = false
            if (railExpanded) closeCategories() else openCategories()
        }
    }
    // A category picked from the panel: close it and move into the guide's first channel once
    // the filtered list arrives.
    var focusGuideAfterPick by remember { mutableStateOf(false) }
    fun pickedFromPanel() {
        railExpanded = false
        pendingRailFocus = false
        focusGuideAfterPick = true
    }
    // Settings keeps the preview playing: tell the shared player the settings screen will take it.
    fun openSettings() {
        liveSession.prepareHandoff(LivePlaybackSession.Surface.SETTINGS)
        onOpenSettings()
    }
    val railFocusCategoryKey = remember(selectedCategory, categories) {
        selectedCategory?.takeIf { selected -> categories.any { it.key == selected } }
    }
    val selectedRailIndex = remember(sources, favouritesOnly, railFocusCategoryKey, categories) {
        val providerPrefix = if (sources.size > 1) sources.size + 3 else 0
        when {
            favouritesOnly -> providerPrefix
            railFocusCategoryKey == null -> providerPrefix + 1
            else -> {
                val categoryIndex = categories.indexOfFirst { it.key == railFocusCategoryKey }
                providerPrefix + 2 + categoryIndex
            }
        }
    }
    LaunchedEffect(pendingRailFocus, selectedRailIndex) {
        while (pendingRailFocus && !railHasFocus) {
            // The selected category can be outside the lazy rail's composed viewport. Bring it
            // into composition first, then retry focus after layout until the rail confirms it.
            runCatching { railListState.scrollToItem(selectedRailIndex) }
            delay(RAIL_FOCUS_RETRY_MILLIS)
            runCatching { railFocusRequester.requestFocus() }
            delay(RAIL_FOCUS_RETRY_MILLIS)
        }
        if (railHasFocus) pendingRailFocus = false
    }

    val directionRepeatGate = remember { GuideDirectionRepeatGate() }

    // Re-evaluate "now" once a minute so progress bars advance without leaving the screen.
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            viewModel.tick()
            delay(60_000)
        }
    }

    // If the currently selected category gets hidden in settings, return to All Channels.
    LaunchedEffect(categories, selectedCategory) {
        if (selectedCategory != null && categories.isNotEmpty() && categories.none { it.key == selectedCategory }) {
            viewModel.selectCategory(null)
        }
    }

    LaunchedEffect(rows, focusGuideAfterPick) {
        if (!focusGuideAfterPick || rows.isEmpty()) return@LaunchedEffect
        focusGuideAfterPick = false
        highlightedRow = rows.first()
        guideFocusTargetKey = rows.first().key
        guideFocusRequestId++
    }

    // Returning from full-screen playback selects and focuses the row that contains the channel
    // just watched. If a category/provider filter hides it, return once to All channels so the
    // promised target is actually available. Later EPG refreshes preserve normal browsing focus.
    LaunchedEffect(
        rows,
        pendingGuideReturnSelection,
        currentChannelId,
        selectedSource,
        selectedCategory,
        favouritesOnly,
    ) {
        if (rows.isEmpty()) return@LaunchedEffect
        if (pendingGuideReturnSelection) {
            val currentIndex = GuidePreviewPolicy.returningRowIndex(
                currentChannelId = currentChannelId,
                rowChannelIds = rows.map { row ->
                    buildSet {
                        add(row.primary.id)
                        row.variants.forEach { add(it.id) }
                    }
                },
            )
            val filterActive = selectedSource != null || selectedCategory != null || favouritesOnly
            if (currentChannelId > 0L && currentIndex == null && filterActive && !returnFilterResetAttempted) {
                returnFilterResetAttempted = true
                viewModel.selectSource(null)
                return@LaunchedEffect
            }
            val target = currentIndex?.let(rows::get)
                ?: rows.firstOrNull { it.key == highlightedRow?.key }
                ?: rows.firstOrNull()
            highlightedRow = target
            pendingGuideReturnSelection = false
            target?.let {
                railExpanded = false
                guideFocusTargetKey = it.key
                guideFocusRequestId++
            }
        } else {
            highlightedRow = rows.firstOrNull { it.key == highlightedRow?.key } ?: rows.firstOrNull()
        }
    }

    // ---- Live preview player -----------------------------------------------------------------
    // The guide and full-screen destination share this controller. Only the PlayerView changes,
    // so returning to the current channel can retain its decoder, media item and buffered data.
    val previewController = liveSession.controller
    DisposableEffect(Unit) {
        liveSession.attach(LivePlaybackSession.Surface.GUIDE)
        previewController.disableText()
        onDispose {
            liveSession.detach(LivePlaybackSession.Surface.GUIDE)
        }
    }

    val externalDefault by settings.externalPlayerDefault.collectAsState()
    // inApp = true forces IPTV's own player even when the "external player" setting is on (the
    // menu's "Watch in IPTV"). Otherwise the setting decides.
    fun startLive(channel: Channel, inApp: Boolean = false) {
        if (externalDefault && !inApp) {
            liveSession.stop()
            recordScope.launch { ExternalPlayer.play(context, channel, chooser = false) }
            return
        }
        PlaybackQueue.items = rows.map {
            PlaybackQueue.Item(it.primary.id, it.shownName, it.primary.logoUrl, it.primary.number)
        }
        liveSession.prepareHandoff(LivePlaybackSession.Surface.PLAYER)
        onPlayChannel(channel)
    }
    fun requestLive(channel: Channel, inApp: Boolean = false) = startLive(channel, inApp)

    val lifecycleOwner = LocalLifecycleOwner.current
    var screenResumed by remember { mutableStateOf(true) }
    // Bumped on every resume. A pause and resume can land in the same frame (another app's window
    // flashing over the guide), which leaves screenResumed looking unchanged — but the pause has
    // already stopped the shared player, so the preview must be started again.
    var resumeCount by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    liveSession.attach(LivePlaybackSession.Surface.GUIDE)
                    previewController.disableText()
                    // PlayerScreen writes this before playback begins. Re-read it every time the
                    // guide returns so Back restores that channel in both the preview and focus.
                    currentChannelId = settings.lastChannelId
                    returnFilterResetAttempted = false
                    pendingGuideReturnSelection = true
                    screenResumed = true
                    resumeCount++
                }
                Lifecycle.Event.ON_PAUSE -> {
                    screenResumed = false
                    liveSession.detach(LivePlaybackSession.Surface.GUIDE)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hold the screen awake while the guide's live preview is playing — otherwise the box's
    // screensaver fires while you're browsing with a channel running in the preview pane.
    DisposableEffect(previewEnabled, screenResumed) {
        val window = context.findActivity()?.window
        if (previewEnabled && screenResumed) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Preview audio follows the setting. It defaults on so Back keeps the current channel audible.
    LaunchedEffect(previewSound, screenResumed) {
        if (screenResumed) previewController.player.volume = if (previewSound) 1f else 0f
    }

    // By default the preview returns to the channel that was playing full-screen and stays there
    // while focus moves through the guide. The alternate setting follows the highlighted channel;
    // only that mode is debounced so holding a direction doesn't re-tune every step.
    val highlightedChannel = highlightedRow?.primary
    val previewChannelId = GuidePreviewPolicy.channelId(
        mode = previewMode,
        currentChannelId = currentChannelId,
        highlightedChannelId = highlightedChannel?.id,
    )
    val previewVisible = previewEnabled
    // Bumped by OK on a channel box, so pressing it again retries a channel that failed to start.
    var tuneCount by remember { mutableIntStateOf(0) }
    /** OK on a channel box: changes the channel in the guide's video window and stays in the guide. */
    fun tuneInGuide(channel: Channel) {
        // Nothing to show it in here: open it the usual way instead.
        if (!previewEnabled || externalDefault) return requestLive(channel)
        settings.lastChannelId = channel.id
        currentChannelId = channel.id
        tuneCount++
    }
    // The number of the channel actually playing in the preview window (shown on the Watch bubble).
    var previewChannelNumber by remember { mutableStateOf<Int?>(null) }
    // The channel itself, so Watch goes back to what's playing rather than what's highlighted.
    var previewChannel by remember { mutableStateOf<Channel?>(null) }
    LaunchedEffect(
        previewChannelId,
        previewEnabled,
        screenResumed,
        resumeCount,
        tuneCount,
    ) {
        if (!screenResumed) return@LaunchedEffect
        if (!previewEnabled || previewChannelId == null) {
            previewChannelNumber = null
            previewChannel = null
            liveSession.stop()
            return@LaunchedEffect
        }
        val channel = if (previewChannelId == highlightedChannel?.id) {
            highlightedChannel
        } else {
            graph.catalogRepository.channel(previewChannelId)
        } ?: highlightedChannel ?: run {
            liveSession.stop()
            return@LaunchedEffect
        }
        previewChannelNumber = channel.number
        previewChannel = channel
        val source = graph.sourceRepository.byId(channel.sourceId)
        liveSession.playPreview(
            PlayerController.Request(
                url = channel.streamUrl,
                title = channel.shownName,
                userAgent = source?.userAgent ?: "OpenTV/0.1 (Android)",
                isLive = true,
                channelId = channel.id,
            ),
            debounce = previewMode == AppSettings.GuidePreviewMode.HIGHLIGHTED_CHANNEL,
        )
    }

    val guideBackEnabled = currentChannelId > 0L &&
        channelMenu == null &&
        recordTarget == null
    fun returnToCurrentChannel() {
        val visibleChannel = rows.asSequence()
            .flatMap { sequenceOf(it.primary) + it.variants.asSequence() }
            .firstOrNull { it.id == currentChannelId }
        if (visibleChannel != null) {
            requestLive(visibleChannel)
        } else {
            recordScope.launch {
                graph.catalogRepository.channel(currentChannelId)?.let(::requestLive)
            }
        }
    }

    // ---- Typing a channel number ---------------------------------------------------------------
    // Digits collect here; when they stop (or OK is pressed, or four are in) the guide's cursor
    // jumps to that channel. It only moves the cursor: what is playing stays as it is.
    var numberEntry by remember { mutableStateOf("") }
    var numberMessage by remember { mutableStateOf<String?>(null) }
    var numberJob by remember { mutableStateOf<Job?>(null) }
    // The key that finished or cancelled an entry: the rest of that press must not do its usual job.
    var swallowKey by remember { mutableStateOf<Key?>(null) }
    suspend fun jumpToNumber(number: Int) {
        fun find(list: List<ChannelsViewModel.Row>) = list.firstOrNull { it.primary.number == number }
            ?: list.firstOrNull { row -> row.variants.any { it.number == number } }
        var target = find(rows)
        if (target == null && graph.catalogRepository.hasChannelNumber(number)) {
            // It exists, but the guide is showing one category, favorites or provider: show all.
            viewModel.selectSource(null)
            target = withTimeoutOrNull(NUMBER_FILTER_TIMEOUT_MILLIS) {
                find(snapshotFlow { rows }.first { find(it) != null })
            }
        }
        if (target == null) {
            numberMessage = context.getString(R.string.guide_no_channel_number, number)
            delay(NUMBER_MESSAGE_MILLIS)
            numberMessage = null
            return
        }
        railExpanded = false
        pendingRailFocus = false
        pendingHeaderFocus = false
        highlightedRow = target
        guideFocusTargetKey = target.key
        guideFocusRequestId++
    }
    fun finishNumber(waitMillis: Long) {
        numberJob?.cancel()
        numberMessage = null
        numberJob = recordScope.launch {
            delay(waitMillis)
            val number = numberEntry.toIntOrNull()
            numberEntry = ""
            if (number != null) jumpToNumber(number)
        }
    }
    /** True when the key was part of typing a number. */
    fun handleNumberKey(event: KeyEvent): Boolean {
        val down = event.type == KeyEventType.KeyDown
        val freshPress = down && event.nativeKeyEvent.repeatCount == 0
        if (event.key == swallowKey) {
            if (!down || freshPress) swallowKey = null
            if (!freshPress) return true
        }
        if (!down) return false
        val digit = keyToDigit(event.key)
        if (digit != null) {
            if (freshPress) {
                numberEntry = appendDigit(numberEntry, digit)
                val full = numberEntry.length == NUMBER_ENTRY_MAX_DIGITS
                finishNumber(if (full) NUMBER_FULL_MILLIS else NUMBER_ENTRY_TIMEOUT_MILLIS)
            }
            return true
        }
        if (numberEntry.isEmpty()) return false
        if (event.key.isChannelMenuSelectKey()) {
            swallowKey = event.key
            finishNumber(0)
            return true
        }
        // Anything else drops the number. Back does only that; other keys then work as usual.
        numberJob?.cancel()
        numberEntry = ""
        if (event.key != Key.Back && event.key != Key.Escape) return false
        swallowKey = event.key
        return true
    }

    val clearOverlay = isClearOverlay
    val overlayTint by settings.overlayTint.collectAsState()
    if (clearOverlay && rows.isNotEmpty()) {
        app.opentv.ui.VideoBehindGuide(
            player = if (previewVisible && screenResumed) previewController.player else null,
            tint = MaterialTheme.colorScheme.background,
            tintAlpha = overlayTint.alpha,
            panelTop = CLEAR_PANEL_TOP,
        )
    }

    Row(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { handleNumberKey(it) }
            // The app shell normally treats Back on Live TV as an exit request. Consume both
            // event halves here and navigate on key-up so guide Back resumes the last watched
            // channel without leaking into either MainScreen or the newly-opened PlayerScreen.
            .onPreviewKeyEvent { event ->
                val verticalDirection = when (event.key) {
                    Key.DirectionUp -> GuideDirectionRepeatGate.Direction.UP
                    Key.DirectionDown -> GuideDirectionRepeatGate.Direction.DOWN
                    else -> null
                }
                when {
                    // Consume both halves of LEFT while the inner rail is taking focus. This is
                    // the containment boundary that prevents fallback focus search from reaching
                    // MainScreen's IPTV / Live TV / Recordings rail.
                    pendingRailFocus && event.key == Key.DirectionLeft -> true
                    guideBackEnabled && (event.key == Key.Back || event.key == Key.Escape) -> {
                        if (event.type == KeyEventType.KeyUp) returnToCurrentChannel()
                        true
                    }
                    event.type == KeyEventType.KeyDown && verticalDirection != null &&
                        directionRepeatGate.shouldConsume(
                            direction = verticalDirection,
                            eventTimeMillis = event.nativeKeyEvent.eventTime,
                        ) -> true
                    event.type == KeyEventType.KeyDown && verticalDirection == null -> {
                        directionRepeatGate.reset()
                        false
                    }
                    else -> false
                }
            },
    ) {

        // ---- Categories panel ---------------------------------------------------------------
        // Only there while open (the Categories icon or button). Right or Back closes it and puts
        // focus back on the icons; picking a category closes it and moves into the guide.
        if (railWidth > 0.dp) Column(
            Modifier
                .width(railWidth)
                .fillMaxHeight()
                // Over video, the panel needs its own tint all the way up.
                .then(
                    if (clearOverlay) Modifier.background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
                    else Modifier,
                )
                .background(MaterialTheme.colorScheme.surface)
                .sciFiBrackets(arm = 26.dp, thickness = 3.dp)
                .glossy(aeroGloss, androidx.compose.ui.graphics.RectangleShape, large = true)
                .clipToBounds()
                .focusGroup()
                .onFocusChanged {
                    railHasFocus = it.hasFocus
                    if (it.hasFocus) pendingRailFocus = false
                }
                .onPreviewKeyEvent { event ->
                    val closes = event.key == Key.DirectionRight || event.key == Key.Back || event.key == Key.Escape
                    if (!closes) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) closeCategories()
                    true
                }
                .padding(vertical = 16.dp),
        ) {
            Text(
                stringResource(R.string.guide_categories_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            Spacer(Modifier.height(12.dp))
            // The top "Search channels" bar was removed — Search now lives in the global nav rail.

            LazyColumn(
                state = railListState,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Provider switch — only when there's more than one source. Lets the user keep
                // several playlists and flip between them (cardiodoc's request); "All" folds them.
                if (sources.size > 1) {
                    item(key = "provider-header") {
                        Text(
                            stringResource(R.string.channels_manager_source_header),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    item(key = "provider-all") {
                        RailEntry(
                            label = stringResource(R.string.channels_manager_all_sources),
                            selected = selectedSource == null,
                            onClick = { viewModel.selectSource(null); pickedFromPanel() },
                            modifier = Modifier
                                .upToHeader(headerFocusRequester)
                                .containRailVerticalFocus(blockUp = true),
                        )
                    }
                    items(sources, key = { "src-${it.id}" }) { source ->
                        RailEntry(
                            label = source.name,
                            selected = selectedSource == source.id,
                            onClick = { viewModel.selectSource(source.id); pickedFromPanel() },
                        )
                    }
                    item(key = "provider-divider") { Spacer(Modifier.height(10.dp)) }
                }
                // The currently-selected entry carries the rail's FocusRequester, so reopening the
                // rail (d-pad LEFT in the guide) lands focus straight back on the current category.
                item {
                    RailEntry(
                        label = stringResource(R.string.guide_favourites),
                        selected = favouritesOnly,
                        onClick = { viewModel.selectFavourites(); pickedFromPanel() },
                        modifier = Modifier
                            .then(if (sources.size <= 1) Modifier.upToHeader(headerFocusRequester) else Modifier)
                            .containRailVerticalFocus(blockUp = sources.size <= 1)
                            .then(
                                if (favouritesOnly) Modifier.focusRequester(railFocusRequester)
                                else Modifier,
                            ),
                    )
                }
                item {
                    val allSelected = !favouritesOnly && selectedCategory == null
                    val allReceivesFocus = !favouritesOnly && railFocusCategoryKey == null
                    RailEntry(
                        label = stringResource(R.string.guide_all_channels),
                        selected = allSelected,
                        onClick = { viewModel.selectCategory(null); pickedFromPanel() },
                        modifier = Modifier
                            .containRailVerticalFocus(blockDown = categories.isEmpty())
                            .then(
                                if (allReceivesFocus) Modifier.focusRequester(railFocusRequester)
                                else Modifier,
                            ),
                    )
                }
                items(categories, key = { it.key }) { group ->
                    val groupSelected = !favouritesOnly && selectedCategory == group.key
                    RailEntry(
                        label = group.label,
                        selected = groupSelected,
                        onClick = { viewModel.selectCategory(group.key); pickedFromPanel() },
                        // Long-press (hold OK on a remote) switches the whole category off, to
                        // declutter ones you never watch. Back on via Channel manager or the phone.
                        onLongClick = {
                            viewModel.setCategoryOff(group, true)
                            // The focused entry is about to disappear; keep focus in the rail.
                            pendingRailFocus = true
                            Toast.makeText(
                                context,
                                context.getString(R.string.guide_category_hidden_toast, group.label),
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        modifier = Modifier
                            .containRailVerticalFocus(blockDown = group.key == categories.lastOrNull()?.key)
                            .then(
                                if (!favouritesOnly && group.key == railFocusCategoryKey) {
                                    Modifier.focusRequester(railFocusRequester)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }
        }

        // ---- Preview + guide ---------------------------------------------------------------
        Column(Modifier.weight(1f)) {
            if (rows.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    GuideHeaderActions(
                        onCategories = { if (railExpanded) closeCategories() else openCategories() },
                        onOpenSearch = onOpenSearch,
                        onRefresh = onRefresh,
                        onOpenSettings = ::openSettings,
                        categoriesFocusRequester = headerFocusRequester,
                        onCategoriesFocusChanged = { headerHasFocus = it },
                    )
                }
                when {
                    favouritesOnly -> NoFavouritesState()
                    // Work genuinely in progress: a sync is running, the catalogue check hasn't
                    // returned yet, or channels ARE on disk and the guide is still building. A
                    // large provider takes a while, and showing "No channels" during it reads as
                    // failure — which is how someone concludes an app is broken thirty seconds
                    // after installing it.
                    isSyncing || channelsPresent == null || channelsPresent == true -> LoadingState(isSyncing)
                    // Nothing is syncing and the catalogue is confirmed empty. With a provider
                    // configured, the last load failed or returned nothing — surface a clear error
                    // with Retry and a way back to setup instead of spinning forever.
                    // Every provider has been switched off in Settings → Providers: say so, rather than
                    // reporting a failed load.
                    hasSources && allSources.isNotEmpty() && sources.isEmpty() -> ChannelsErrorState(
                        onRetry = onRefresh,
                        onEditProvider = onAddSource,
                        allSwitchedOff = true,
                    )
                    hasSources -> ChannelsErrorState(onRetry = onRefresh, onEditProvider = onAddSource)
                    else -> EmptyState(onAddSource)
                }
            } else {
                // Hand the player the list you're browsing so it can zap channel up/down.
                fun goFullscreen(channel: Channel) = requestLive(channel)

                val dayLabel = when (guideDayOffset) {
                    0 -> stringResource(R.string.guide_today)
                    1 -> stringResource(R.string.guide_tomorrow)
                    else -> remember(windowStart) {
                        SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(windowStart))
                    }
                }
                GuidePreview(
                    row = highlightedRow,
                    nowMillis = nowMillis,
                    onWatch = { (previewChannel ?: highlightedRow?.primary)?.let { goFullscreen(it) } },
                    onRefresh = onRefresh,
                    onOpenSettings = ::openSettings,
                    onOpenSearch = onOpenSearch,
                    onOpenCategories = { if (railExpanded) closeCategories() else openCategories() },
                    headerFocusRequester = headerFocusRequester,
                    onHeaderFocusChanged = { headerHasFocus = it },
                    videoFocusRequester = videoFocusRequester,
                    previewPlayer = if (previewVisible && screenResumed) previewController.player else null,
                    watchNumber = previewChannelNumber,
                    focusedProgramme = focusedProgramme?.takeIf { it.first == highlightedRow?.key }?.second,
                    dayLabel = dayLabel,
                    canGoPrevDay = guideDayOffset > 0,
                    onPrevDay = { viewModel.nudgeGuideDay(-1) },
                    onNextDay = { viewModel.nudgeGuideDay(1) },
                )
                // Focus moving into the guide closes the Categories panel. LEFT from the channel
                // column does nothing now: the panel opens only from its icon or button.
                val onFocusChannel: (ChannelsViewModel.Row) -> Unit = {
                    highlightedRow = it
                    focusedProgramme = null
                    railExpanded = false
                    pendingRailFocus = false
                }
                // Left from the channel list goes up to the video window (then Right to the icons);
                // if the window isn't there, straight to the icons.
                val onExitLeftChannel: () -> Boolean = {
                    if (runCatching { videoFocusRequester.requestFocus() }.isFailure) {
                        runCatching { headerFocusRequester.requestFocus() }
                    }
                    true
                }
                if (channelLayout == AppSettings.ChannelLayout.LIST) {
                    ChannelList(
                        rows = rows,
                        selectedKey = highlightedRow?.key,
                        focusRequestKey = guideFocusTargetKey,
                        focusRequestId = guideFocusRequestId,
                        onSelectRow = { row -> requestLive(row.primary) },
                        onOpenRowOptions = { row ->
                            armChannelMenuSelectGuard()
                            channelMenu = row
                        },
                        onRowOptionsRelease = {
                            releaseChannelMenuSelectGuardAfterEventTail()
                        },
                        onFocusRow = onFocusChannel,
                        onExitLeftFromChannel = onExitLeftChannel,
                        modifier = Modifier.weight(1f).padding(start = 12.dp, end = 12.dp),
                    )
                } else {
                    GuideGrid(
                        rows = rows,
                        windowStartMillis = windowStart,
                        dayOffset = guideDayOffset,
                        selectedKey = highlightedRow?.key,
                        focusRequestKey = guideFocusTargetKey,
                        focusRequestId = guideFocusRequestId,
                        // OK on the channel box changes the channel and stays in the guide; OK on a
                        // program changes it and goes full screen. Holding OK opens the options.
                        onSelectRow = { row -> tuneInGuide(row.primary) },
                        onOpenRowOptions = { row ->
                            armChannelMenuSelectGuard()
                            channelMenu = row
                        },
                        onRowOptionsRelease = {
                            releaseChannelMenuSelectGuardAfterEventTail()
                        },
                        onFocusRow = onFocusChannel,
                        onProgramme = { row, _ -> requestLive(row.primary) },
                        onProgrammeOptions = { row, programme ->
                            armChannelMenuSelectGuard()
                            if (programme != null) {
                                recordTarget = row to programme
                            } else {
                                channelMenu = row
                            }
                        },
                        onFocusProgramme = { row, programme ->
                            highlightedRow = row
                            focusedProgramme = programme?.let { row.key to it }
                            railExpanded = false
                            pendingRailFocus = false
                        },
                        onExitLeftFromChannel = onExitLeftChannel,
                        visibleRows = guideRows,
                        modifier = Modifier.weight(1f).padding(start = 12.dp, end = 12.dp),
                    )
                }
            }
        }
    }

    // The program's menu, opened by holding OK on it in the grid. As with the channel menu below,
    // the rest of that press is swallowed so it can't pick the first action.
    recordTarget?.let { (targetRow, programme) ->
        val channel = targetRow.primary
        val heldPressFocusRequester = remember(programme) { FocusRequester() }
        Dialog(
            onDismissRequest = {
                clearChannelMenuSelectGuard()
                recordTarget = null
            },
        ) {
            LaunchedEffect(programme) { runCatching { heldPressFocusRequester.requestFocus() } }
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .onPreviewKeyEvent { event ->
                        if (
                            guardChannelMenuSelectUntilRelease &&
                            event.key.isChannelMenuSelectKey()
                        ) {
                            if (event.type == KeyEventType.KeyUp) {
                                releaseChannelMenuSelectGuardAfterEventTail()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .clip(menuShape(16.dp))
                    .background(app.opentv.ui.theme.dialogSurface)
                    .sciFiBrackets(arm = 26.dp, thickness = 3.dp)
                    .glossy(aeroGloss, menuShape(16.dp), large = true)
                    .padding(24.dp),
            ) {
                Box(Modifier.size(1.dp).focusRequester(heldPressFocusRequester).focusable())
                Text(
                    programme.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${formatTime(programme.startUtcMillis)}–${formatTime(programme.endUtcMillis)}   ${channel.shownName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))

                val isPast = programme.endUtcMillis <= nowMillis
                when {
                    // A finished programme on a catch-up channel plays back from the archive.
                    isPast && channel.tvArchive -> RecordActionRow(stringResource(R.string.guide_watch_from_start), primary = true, blockActivation = guardChannelMenuSelectUntilRelease) {
                        recordScope.launch {
                            val source = graph.sourceRepository.byId(channel.sourceId)
                            // Xtream builds the timeshift path from the login; an M3U playlist that
                            // describes its own catch-up supplies a template (see M3uCatchup).
                            val url = source?.let {
                                app.opentv.ui.catchupUrl(it, channel, programme, System.currentTimeMillis(), graph.xtreamApi)
                            }
                            if (source == null || url == null) {
                                Toast.makeText(context, context.getString(R.string.guide_catchup_link_failed), Toast.LENGTH_SHORT).show()
                            } else {
                                onPlayCatchup(
                                    "catchup:${channel.id}:${programme.startUtcMillis}",
                                    url,
                                    "${channel.shownName} — ${programme.title}",
                                    source.userAgent,
                                )
                            }
                        }
                        recordTarget = null
                    }
                }

                // Reminders — only for something that hasn't started yet.
                if (!isPast) {
                    var reminderSet by remember(channel.id, programme.startUtcMillis) {
                        mutableStateOf<Boolean?>(null)
                    }
                    LaunchedEffect(channel.id, programme.startUtcMillis) {
                        reminderSet =
                            graph.reminderRepository.forProgramme(channel.id, programme.startUtcMillis) != null
                    }
                    if (reminderSet == true) {
                        RecordActionRow(stringResource(R.string.guide_cancel_reminder), blockActivation = guardChannelMenuSelectUntilRelease) {
                            recordScope.launch {
                                graph.reminderRepository.forProgramme(channel.id, programme.startUtcMillis)?.let {
                                    ReminderScheduler.cancel(context, it.id)
                                    graph.reminderRepository.delete(it.id)
                                }
                            }
                            Toast.makeText(context, context.getString(R.string.guide_reminder_removed), Toast.LENGTH_SHORT).show()
                            recordTarget = null
                        }
                    } else {
                        RecordActionRow(stringResource(R.string.guide_remind_me), blockActivation = guardChannelMenuSelectUntilRelease) {
                            recordScope.launch { setReminder(graph, context, channel, programme, autoTune = false) }
                            Toast.makeText(context, context.getString(R.string.guide_reminder_set, programme.title), Toast.LENGTH_LONG).show()
                            recordTarget = null
                        }
                        RecordActionRow(stringResource(R.string.guide_auto_switch), blockActivation = guardChannelMenuSelectUntilRelease) {
                            recordScope.launch { setReminder(graph, context, channel, programme, autoTune = true) }
                            Toast.makeText(context, context.getString(R.string.guide_will_switch, channel.shownName), Toast.LENGTH_LONG).show()
                            recordTarget = null
                        }
                    }
                }
                RecordActionRow(stringResource(R.string.guide_watch_channel), blockActivation = guardChannelMenuSelectUntilRelease) {
                    recordTarget = null
                    requestLive(channel)
                }
                RecordActionRow(stringResource(R.string.common_cancel), blockActivation = guardChannelMenuSelectUntilRelease) { recordTarget = null }
            }
        }
    }

    // The number as it is typed. The app shell lays this screen out in a Box, so it sits on top.
    (numberMessage ?: numberEntry.ifEmpty { null })?.let { text ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) { NumberEntryBubble(text) }
    }

    // The channel menu — opened by pressing OK on a channel. Watch, favourite, open elsewhere or
    // pick a later programme. A plain vertical list, so it's reliable on any remote — no fiddly
    // timeline navigation needed.
    channelMenu?.let { menuRow ->
        val channel = menuRow.primary
        val nowProg = menuRow.now
        val upcoming = menuRow.programmes.filter { it.startUtcMillis > nowMillis }.take(8)
        val heldPressFocusRequester = remember(menuRow.key) { FocusRequester() }
        Dialog(
            onDismissRequest = {
                clearChannelMenuSelectGuard()
                channelMenu = null
            },
        ) {
            LaunchedEffect(menuRow.key) {
                runCatching { heldPressFocusRequester.requestFocus() }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp)
                    .onPreviewKeyEvent { event ->
                        if (
                            guardChannelMenuSelectUntilRelease &&
                            event.key.isChannelMenuSelectKey()
                        ) {
                            if (event.type == KeyEventType.KeyUp) {
                                releaseChannelMenuSelectGuardAfterEventTail()
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .clip(menuShape(16.dp))
                    .background(app.opentv.ui.theme.dialogSurface)
                    .sciFiBrackets(arm = 26.dp, thickness = 3.dp)
                    .glossy(aeroGloss, menuShape(16.dp), large = true)
                    .padding(20.dp),
            ) {
                // Own the remainder of the held press. Action rows stay disabled until the release
                // guard drains, and focus remains here afterwards. The user must make a fresh
                // directional choice before Select can activate Watch or another action.
                Box(
                    Modifier
                        .size(1.dp)
                        .focusRequester(heldPressFocusRequester)
                        .focusable(),
                )
                Text(
                    channel.shownName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                nowProg?.let {
                    Text(
                        stringResource(R.string.guide_now_title, it.title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(14.dp))

                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    RecordActionRow(
                        stringResource(if (externalDefault) R.string.guide_watch_in_app else R.string.guide_watch),
                        blockActivation = guardChannelMenuSelectUntilRelease,
                    ) {
                        channelMenu = null
                        requestLive(channel, inApp = true)
                    }
                    RecordActionRow(
                        stringResource(
                            if (channel.favourite) {
                                R.string.common_remove_favourite
                            } else {
                                R.string.common_favourite
                            },
                        ),
                        blockActivation = guardChannelMenuSelectUntilRelease,
                    ) {
                        viewModel.toggleFavourite(menuRow)
                        channelMenu = null
                    }
                    RecordActionRow(
                        stringResource(R.string.guide_open_external),
                        blockActivation = guardChannelMenuSelectUntilRelease,
                    ) {
                        channelMenu = null
                        recordScope.launch { ExternalPlayer.play(context, channel, chooser = true) }
                    }
                    if (upcoming.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.guide_later_header),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                        upcoming.forEach { programme ->
                            RecordActionRow(
                                "${formatTime(programme.startUtcMillis)}   ${programme.title}",
                                blockActivation = guardChannelMenuSelectUntilRelease,
                            ) {
                                // Open the programme dialog: remind, auto-switch or watch.
                                channelMenu = null
                                recordTarget = menuRow to programme
                            }
                        }
                    }
                    RecordActionRow(
                        stringResource(R.string.common_cancel),
                        blockActivation = guardChannelMenuSelectUntilRelease,
                    ) { channelMenu = null }
                }
            }
        }
    }

}

private fun Key.isChannelMenuSelectKey(): Boolean =
    this == Key.DirectionCenter || this == Key.Enter || this == Key.NumPadEnter

private fun Modifier.upToHeader(target: FocusRequester): Modifier = onPreviewKeyEvent { event ->
    if (event.key != Key.DirectionUp) return@onPreviewKeyEvent false
    if (event.type == KeyEventType.KeyDown) runCatching { target.requestFocus() }
    true
}

private fun Modifier.containRailVerticalFocus(
    blockUp: Boolean = false,
    blockDown: Boolean = false,
): Modifier = onPreviewKeyEvent { event ->
    val direction = when (event.key) {
        Key.DirectionUp -> GuideDirectionRepeatGate.Direction.UP
        Key.DirectionDown -> GuideDirectionRepeatGate.Direction.DOWN
        else -> null
    }
    event.type == KeyEventType.KeyDown && direction != null &&
        GuideVerticalFocusBoundary.shouldConsume(blockUp, blockDown, direction)
}

/** Inserts a reminder for a future programme and arms its alarm. No-op if one already exists. */
private suspend fun setReminder(
    graph: ServiceLocator.Graph,
    context: android.content.Context,
    channel: Channel,
    programme: Programme,
    autoTune: Boolean,
) {
    if (graph.reminderRepository.forProgramme(channel.id, programme.startUtcMillis) != null) return
    val id = graph.reminderRepository.insert(
        Reminder(
            channelId = channel.id,
            channelName = channel.displayName,
            logoUrl = channel.logoUrl,
            title = programme.title,
            startUtcMillis = programme.startUtcMillis,
            endUtcMillis = programme.endUtcMillis,
            autoTune = autoTune,
            createdAtMillis = System.currentTimeMillis(),
        ),
    )
    ReminderScheduler.set(context, id, programme.startUtcMillis)
}

/**
 * The category rail, laid on its side for a narrow screen: provider chips (only with more than
 * one provider) over a strip of Favourites / All channels / each category.
 */

@Composable
private fun RecordActionRow(
    label: String,
    primary: Boolean = false,
    blockActivation: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> MaterialTheme.colorScheme.primary
        primary -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        primary -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
        color = fg,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(menuShape(10.dp))
            .background(bg)
            .clickable(
                enabled = !blockActivation,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** A small focusable quality pill (FHD / HD / SD…) for the record dialog's "record HD or SD" choice. */
@Composable
private fun QualityChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        focused -> MaterialTheme.colorScheme.onPrimary
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = fg,
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(menuShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun RailEntry(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .fillMaxWidth()
            .clip(menuShape(8.dp))
            .background(
                // Unselected shows the panel itself; a second see-through layer would lighten it.
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
private fun ChannelRow(
    row: ChannelsViewModel.Row,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val background =
        if (isSelected) MaterialTheme.colorScheme.surfaceVariant
        else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(menuShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = row.primary.logoUrl,
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f)) {
            // Logo, name, guide — and nothing else. Quality is a playback decision;
            // its switch lives in the player, not as clutter on every row.
            Text(
                row.primary.shownName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = row.now?.let { "${formatTime(it.startUtcMillis)}  ${it.title}" }
                    // Honest rather than blank. A user who sees this on every channel knows
                    // the guide is the problem, not their provider.
                    ?: stringResource(R.string.guide_no_info),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            row.now?.let { programme ->
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { programme.progressAt(now) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
            row.next?.let { next ->
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.guide_next_prefix, formatTime(next.startUtcMillis), next.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onToggleFavourite) {
            Icon(
                imageVector = if (row.primary.favourite) Icons.Default.Star
                else Icons.Outlined.StarOutline,
                contentDescription = if (row.primary.favourite) stringResource(R.string.common_remove_favourite) else stringResource(R.string.common_favourite),
            )
        }
    }
}

@Composable
private fun LoadingState(isSyncing: Boolean) {
    val s by app.opentv.core.StatusBus.message.collectAsState()
    val p by app.opentv.core.StatusBus.progress.collectAsState()
    val status = s
    val progress = p
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            if (progress == null) {
                CircularProgressIndicator()
            } else {
                Text(
                    "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.guide_loading_channels), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    // Actively assembling — this is work in progress, not a failure.
                    status != null -> status
                    isSyncing -> stringResource(R.string.guide_fetching_desc)
                    // Channels are already on the device; the guide is being built from them.
                    // A big provider takes a moment (longer on this debug build) — not a failure.
                    else -> stringResource(R.string.guide_building_desc)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (progress != null) {
                Spacer(Modifier.height(20.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
        }
    }
}

@Composable
private fun NoFavouritesState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.guide_no_favourites_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.guide_no_favourites_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Shown when a provider is configured but there are no channels to display and nothing is
 * syncing — i.e. the last catalogue load failed or came back empty. Replaces the endless
 * "Loading your channels" spinner with something the user can act on.
 */
@Composable
private fun ChannelsErrorState(onRetry: () -> Unit, onEditProvider: () -> Unit, allSwitchedOff: Boolean = false) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Text(
                stringResource(if (allSwitchedOff) R.string.guide_providers_off_title else R.string.guide_load_failed_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (allSwitchedOff) R.string.guide_providers_off_desc else R.string.guide_load_failed_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!allSwitchedOff) androidx.compose.material3.Button(onClick = onRetry) {
                    Text(stringResource(R.string.common_try_again))
                }
                androidx.compose.material3.OutlinedButton(onClick = onEditProvider) {
                    Text(stringResource(R.string.guide_edit_provider))
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAddSource: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.guide_no_channels_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.guide_add_provider_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(onClick = onAddSource) { Text(stringResource(R.string.guide_add_provider_button)) }
        }
    }
}

/** UTC in the database, device zone on screen. Converted here and nowhere else. */
private const val CHANNEL_MENU_RELEASE_TAIL_MILLIS = 300L
private val RAIL_WIDTH = 160.dp

/** A full four-digit number is taken almost at once, just long enough to see the last digit. */
private const val NUMBER_FULL_MILLIS = 300L

/** How long "No channel 123" stays up. */
private const val NUMBER_MESSAGE_MILLIS = 2_000L

/** How long to wait for the full channel list after leaving a category to reach a number. */
private const val NUMBER_FILTER_TIMEOUT_MILLIS = 5_000L
private const val RAIL_FOCUS_RETRY_MILLIS = 16L
private val timeFormat = SimpleDateFormat("h:mm a", Locale.US)

private fun formatTime(utcMillis: Long): String = timeFormat.format(Date(utcMillis))
