/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
@file:OptIn(ExperimentalFoundationApi::class)

package app.opentv.ui.channels

import app.opentv.ui.theme.cursorOutline
import app.opentv.ui.theme.guideCellShape
import app.opentv.ui.theme.glossy
import app.opentv.ui.theme.aeroGloss
import androidx.compose.ui.graphics.RectangleShape
import app.opentv.ui.theme.brackets
import app.opentv.ui.theme.isSciFi
import app.opentv.ui.theme.LocalGlass
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.produceState
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Channel
import app.opentv.data.model.Programme
import app.opentv.data.model.shownName
import app.opentv.diagnostics.DiagnosticsRepository
import app.opentv.diagnostics.StreamStrength
import app.opentv.diagnostics.StrengthGrade
import app.opentv.diagnostics.score
import app.opentv.ui.ChannelsViewModel
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The programme guide: channels down the left, a scrolling time-line to the right, with
 * each programme drawn as a block whose width is its duration. This is the "grid" a TV guide
 * is supposed to be — you can see what is on now, what is next, and read across the evening.
 *
 * ## How it lays out without a custom Layout
 *
 * Every row and the time header share one [horizontalScroll] state, so scrolling any of them
 * scrolls all of them in lock-step and the columns stay time-aligned. Within a row, blocks
 * are placed left to right at [MINUTE] width per minute; a leading spacer covers any gap
 * before the first programme, and gaps between programmes get their own spacer. No absolute
 * positioning, no measuring pass — just widths, which is cheap enough for a lazy list of
 * hundreds of channels on a weak TV box.
 */
@Composable
fun GuideGrid(
    rows: List<ChannelsViewModel.Row>,
    windowStartMillis: Long,
    selectedKey: Any?,
    focusRequestKey: Any? = null,
    focusRequestId: Int = 0,
    onSelectRow: (ChannelsViewModel.Row) -> Unit,
    onOpenRowOptions: (ChannelsViewModel.Row) -> Unit,
    onRowOptionsRelease: () -> Unit,
    onFocusRow: (ChannelsViewModel.Row) -> Unit,
    /** OK on a program (null: a channel with no guide info). */
    onProgramme: (ChannelsViewModel.Row, Programme?) -> Unit = { _, _ -> },
    /** OK held on a program. Followed by [onRowOptionsRelease], like [onOpenRowOptions]. */
    onProgrammeOptions: (ChannelsViewModel.Row, Programme?) -> Unit = { _, _ -> },
    /** A programme block took focus (so the preview can describe an upcoming show). */
    onFocusProgramme: (ChannelsViewModel.Row, Programme?) -> Unit = { _, _ -> },
    // Returns true if it handled the key (rail was hidden, so consume it); false to let normal
    // left-navigation carry focus into the already-visible rail.
    onExitLeftFromChannel: () -> Boolean = { false },
    onExitRightFromChannel: () -> Boolean = { false },
    dayOffset: Int = 0,
    /** Whole channel rows on screen at once (the "Guide rows on screen" setting). */
    visibleRows: Int = 7,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val listState = rememberLazyListState()
    var focusedRowKey by remember { mutableStateOf<Any?>(null) }
    // On a program, Up and Down keep to one moment in time (see [GuideAnchor]) and never slide the
    // timeline. Null while the cursor is on the channels.
    val anchor = remember { ProgrammeAnchor() }
    val sideways = remember { SidewaysBringIntoView() }
    // The row the cursor stays on: the middle one (with an even count, the one just above middle).
    val centerRow = (visibleRows - 1) / 2
    val now = System.currentTimeMillis()
    // Jumping to another day resets the horizontal scroll to that day's start; a within-day time
    // drift (dayOffset unchanged) leaves the user's scroll position untouched.
    androidx.compose.runtime.LaunchedEffect(dayOffset) { scroll.scrollTo(0) }
    // The anchor the rows have a program picked out for. Separate, so that moving sideways does
    // not make every row on screen work it out again; only the next Up or Down does.
    var rowAnchorMillis by remember { mutableStateOf<Long?>(null) }
    val programmeRequesters = remember { HashMap<Any, FocusRequester>() }
    val rowRequesters = remember { HashMap<Any, FocusRequester>() }
    /** Puts the cursor on what a channel has on at [moment], waiting for its row to be laid out. */
    suspend fun focusProgrammeAt(key: Any, moment: Long) {
        rowAnchorMillis = moment
        repeat(GUIDE_RETURN_FOCUS_ATTEMPTS) { attempt ->
            delay(if (attempt == 0) GUIDE_RETURN_INITIAL_DELAY_MILLIS else GUIDE_RETURN_RETRY_DELAY_MILLIS)
            anchor.millis = moment
            anchor.vertical = true
            sideways.hold = true
            val cameFrom = anchor.row?.key
            (programmeRequesters[key] ?: rowRequesters[key])?.let { runCatching { it.requestFocus() } }
            // Losing the old row on the way can have cleared these.
            anchor.millis = moment
            anchor.vertical = true
            // Checked at once, so that moving off straight away isn't undone by another try.
            if (anchor.row?.key == key) return
            androidx.compose.runtime.withFrameNanos { }
            if (anchor.row?.key == key) return
            delay(GUIDE_RETURN_SETTLE_DELAY_MILLIS)
            // Somewhere else by now: the viewer moved on.
            if (anchor.row != null && anchor.row?.key != cameFrom) return
        }
    }
    // Sent straight to a channel (opening the guide, back from full screen, a typed number, a
    // category): the cursor goes to its program, at the time slot it was in, or else what's on now.
    androidx.compose.runtime.LaunchedEffect(focusRequestId, focusRequestKey) {
        val index = rows.indexOfFirst { it.key == focusRequestKey }
        if (focusRequestId > 0 && index >= 0) {
            val kept = anchor.millis
            if (kept == null) scroll.scrollTo(0)
            listState.scrollToItem((index - centerRow).coerceAtLeast(0))
            focusProgrammeAt(
                rows[index].key,
                GuideAnchor.slotFor((kept ?: windowStartMillis).coerceAtLeast(windowStartMillis), System.currentTimeMillis()),
            )
        }
    }
    // New listings can replace the very block the cursor is on, which would drop the cursor out of
    // the guide. Note where it was before the new rows are drawn, and put it back afterwards.
    val cursorBefore = remember(rows) {
        val row = anchor.row
        val millis = anchor.millis
        if (row != null && millis != null) CursorPlace(row, anchor.programme, millis) else null
    }
    androidx.compose.runtime.LaunchedEffect(rows) {
        val before = cursorBefore ?: return@LaunchedEffect
        val row = rows.firstOrNull { it.key == before.row.key } ?: return@LaunchedEffect
        if (row.programmes == before.row.programmes) return@LaunchedEffect
        val moment = GuideAnchor.slotFor(
            GuideAnchor.slotAfterRefresh(before.programme, before.millis, row.programmes, windowStartMillis),
            if (before.programme == null) System.currentTimeMillis() else 0L,
        )
        rowAnchorMillis = moment
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }
        // Moved on in the meantime, to another channel or to the icons: leave it there.
        val still = anchor.row
        if (still != null && still.key != row.key) return@LaunchedEffect
        val programme = GuideAnchor.programmeAt(row.programmes, moment)
        sideways.hold = true
        anchor.vertical = true
        programmeRequesters[row.key]?.let { runCatching { it.requestFocus() } }
        androidx.compose.runtime.withFrameNanos { }
        if (anchor.row == null) focusProgrammeAt(row.key, moment)
        if (anchor.row?.key != row.key) return@LaunchedEffect
        anchor.millis = moment
        // The same block can now be showing another program without having gained focus again.
        anchor.row = row
        anchor.programme = programme
        onFocusProgramme(row, programme)
    }
    // Wrap-around: Up on the first channel goes to the last, Down on the last goes to the first.
    val wrapFocus = remember { FocusRequester() }
    var wrapKey by remember { mutableStateOf<Any?>(null) }
    var wrapRequest by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(wrapRequest) {
        if (wrapRequest == 0) return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == wrapKey }
        if (index >= 0) {
            listState.scrollToItem((index - centerRow).coerceAtLeast(0))
            requestGuideRowFocus(wrapFocus) { focusedRowKey == wrapKey }
        }
    }
    val wrapTo: (Int) -> Unit = { index ->
        rows.getOrNull(index)?.let { target ->
            wrapKey = target.key
            wrapRequest++
        }
    }

    // Held Up/Down is moved by hand: one row per frame, straight to the next channel, with any
    // presses that arrive meanwhile dropped. Leaving it to Compose's focus search on every repeat
    // could stall the main thread on a TV box until Android killed the app (an ANR).
    val holdScope = rememberCoroutineScope()
    var focusedIndex by remember { mutableStateOf(-1) }
    var holdMoveRunning by remember { mutableStateOf(false) }
    val currentRows by androidx.compose.runtime.rememberUpdatedState(rows)
    val currentCenterRow by androidx.compose.runtime.rememberUpdatedState(centerRow)

    fun moveOnProgrammes(direction: GuideDirectionRepeatGate.Direction, freshPress: Boolean) {
        val moment = GuideAnchor.slotFor(anchor.millis ?: return, System.currentTimeMillis())
        val list = currentRows
        var target = focusedIndex + if (direction == GuideDirectionRepeatGate.Direction.UP) -1 else 1
        if (target !in list.indices) {
            // The same wrap-around as on the channels: a fresh press only, a held key stops.
            if (!freshPress || list.isEmpty()) return
            target = if (target < 0) list.lastIndex else 0
        }
        sideways.hold = true
        anchor.vertical = true
        holdMoveRunning = true
        val glide = !GuideScrollPace.held && kotlin.math.abs(target - focusedIndex) == 1
        holdScope.launch {
            try {
                if (rowAnchorMillis != moment) {
                    // Two frames: one to recompose the rows, one for the new targets to be in place.
                    rowAnchorMillis = moment
                    repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                }
                val key = list[target].key
                val laidOut = listState.layoutInfo.visibleItemsInfo.any { it.index == target }
                if (!glide || !laidOut) {
                    listState.scrollToItem((target - currentCenterRow).coerceAtLeast(0))
                    androidx.compose.runtime.withFrameNanos { }
                }
                val requester = programmeRequesters[key] ?: rowRequesters[key]
                requester?.let { runCatching { it.requestFocus() } }
                // Losing the old row on the way can have cleared these.
                anchor.millis = moment
                anchor.vertical = true
            } finally {
                holdMoveRunning = false
            }
        }
    }
    val heldVerticalKeys = Modifier.onPreviewKeyEvent { event ->
        val direction = event.key.guideVerticalDirection()
        if (event.type == KeyEventType.KeyDown && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight)) {
            sideways.hold = false
            anchor.vertical = false
        }
        // The Info or Menu key opens the channel's options from its programs too.
        if (event.type == KeyEventType.KeyDown && (event.key == Key.Info || event.key == Key.Menu)) {
            val row = anchor.row ?: return@onPreviewKeyEvent false
            onOpenRowOptions(row)
            onRowOptionsRelease()
            return@onPreviewKeyEvent true
        }
        if (event.type != KeyEventType.KeyDown || direction == null) return@onPreviewKeyEvent false
        GuideScrollPace.onVerticalPress(event.nativeKeyEvent.eventTime, event.nativeKeyEvent.repeatCount)
        if (anchor.millis != null && focusedIndex >= 0) {
            if (!holdMoveRunning) moveOnProgrammes(direction, freshPress = event.nativeKeyEvent.repeatCount == 0)
            return@onPreviewKeyEvent true
        }
        if (!GuideScrollPace.held || focusedIndex < 0) return@onPreviewKeyEvent false
        if (holdMoveRunning) return@onPreviewKeyEvent true
        val target = focusedIndex + if (direction == GuideDirectionRepeatGate.Direction.UP) -1 else 1
        val list = currentRows
        if (target !in list.indices) return@onPreviewKeyEvent true // held: stop at the ends
        holdMoveRunning = true
        holdScope.launch {
            try {
                // Keep the highlighted channel on the middle row; the list stops by itself at its ends.
                listState.scrollToItem((target - currentCenterRow).coerceAtLeast(0))
                androidx.compose.runtime.withFrameNanos { }
                rowRequesters[list[target].key]?.let { runCatching { it.requestFocus() } }
            } finally {
                holdMoveRunning = false
            }
        }
        true
    }

    Column(modifier.fillMaxSize()) {
        // No pager buttons: the programme blocks are d-pad focusable, so moving right along a row
        // scrolls the whole timeline (header and every row in lock-step) on its own.
        TimeHeader(windowStartMillis, scroll)

        // Exactly [visibleRows] whole rows: each row's height is worked out from the space
        // there is, so scrolling a row at a time never leaves part of a row above or below.
        @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Up/Down never leave the guide by themselves: a fast-held Up used to overshoot
                // into the header (video, Settings, profile) when the next row wasn't laid out yet.
                .focusProperties {
                    exit = { direction ->
                        if (direction == FocusDirection.Up || direction == FocusDirection.Down) {
                            FocusRequester.Cancel
                        } else {
                            FocusRequester.Default
                        }
                    }
                }
                // Off in the icons or the video: no channel has the cursor.
                .onFocusChanged {
                    if (!it.hasFocus) {
                        focusedRowKey = null
                        if (!holdMoveRunning) {
                            anchor.row = null
                            anchor.programme = null
                            anchor.millis = null
                            anchor.vertical = false
                            sideways.hold = false
                        }
                    }
                }
                .focusGroup()
                .then(heldVerticalKeys)
                // OK on a program, handled once here rather than by each of the hundreds of blocks.
                .guideSelectKeys(
                    enabled = { anchor.row != null },
                    onClick = { anchor.row?.let { onProgramme(it, anchor.programme) } },
                    onLongClick = { anchor.row?.let { onProgrammeOptions(it, anchor.programme) } },
                    onLongClickRelease = onRowOptionsRelease,
                ),
        ) {
        val density = LocalDensity.current
        // Whole pixels, and the list exactly that many rows tall, so every step lands on a row edge.
        val gapPx = with(density) { ROW_GAP.roundToPx() }
        val gridWidthPx = constraints.maxWidth
        val rowPx = ((constraints.maxHeight - gapPx * (visibleRows - 1)) / visibleRows).coerceAtLeast(1)
        val rowHeight = with(density) { rowPx.toDp() }
        val listHeight = with(density) { (rowPx * visibleRows + gapPx * (visibleRows - 1)).toDp() }
        // The cursor stays on the middle row and the channels move past it. The scroll target is an
        // exact row edge, so there are never part-rows at the top or bottom; near either end of the
        // list there is nothing left to scroll and the cursor moves to the first or last row.
        val centerSpec = remember(rowPx, gapPx, centerRow) {
            CenterRowBringIntoView(((rowPx + gapPx) * centerRow).toFloat())
        }
        @OptIn(ExperimentalFoundationApi::class)
        CompositionLocalProvider(LocalBringIntoViewSpec provides centerSpec) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(ROW_GAP),
            modifier = Modifier.fillMaxWidth().height(listHeight),
        ) {
            itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                val holdRequester = remember(row.key) { FocusRequester() }
                androidx.compose.runtime.DisposableEffect(row.key) {
                    rowRequesters[row.key] = holdRequester
                    onDispose { if (rowRequesters[row.key] === holdRequester) rowRequesters.remove(row.key) }
                }
                // Sideways, across a channel's programs, still scrolls only as far as needed.
                CompositionLocalProvider(LocalBringIntoViewSpec provides sideways) {
                GuideRow(
                    holdRequester = holdRequester,
                    anchorMillis = rowAnchorMillis,
                    programmeRequesters = programmeRequesters,
                    row = row,
                    isFirstRow = index == 0,
                    isLastRow = index == rows.lastIndex,
                    windowStartMillis = windowStartMillis,
                    nowMillis = now,
                    scroll = scroll,
                    isSelected = row.key == selectedKey,
                    strength = null,
                    focusRequester = if (row.key == wrapKey) wrapFocus else null,
                    onWrapUp = { wrapTo(rows.lastIndex) },
                    onWrapDown = { wrapTo(0) },
                    onSelect = { onSelectRow(row) },
                    onOpenOptions = { onOpenRowOptions(row) },
                    onOptionsRelease = onRowOptionsRelease,
                    onFocus = {
                        focusedRowKey = row.key
                        focusedIndex = index
                        anchor.row = null
                        anchor.programme = null
                        anchor.millis = null
                        onFocusRow(row)
                    },
                    onProgramme = { programme -> onProgramme(row, programme) },
                    // No guide info: the one block fills the row, so Left and Right move the
                    // timeline half an hour at a time, and Left at its start goes to the channel.
                    onNoInfoSideways = { right ->
                        val halfHourPx = with(density) { HALF_HOUR_WIDTH.toPx() }
                        val moved = scroll.dispatchRawDelta(if (right) halfHourPx else -halfHourPx)
                        if (moved != 0f) {
                            val shift = (moved / halfHourPx * HALF_HOUR_MS).toLong()
                            anchor.millis = anchor.millis?.let { (it + shift).coerceAtLeast(windowStartMillis) }
                        } else if (!right) {
                            runCatching { holdRequester.requestFocus() }
                        }
                    },
                    onFocusProgramme = { programme ->
                        focusedIndex = index
                        focusedRowKey = null // on a program, not on the channel itself
                        anchor.row = row
                        anchor.programme = programme
                        if (!anchor.vertical) {
                            val millisPerPx = 60_000f / with(density) { MINUTE_DP.dp.toPx() }
                            val stripPx = with(density) { gridWidthPx - CHANNEL_COLUMN.toPx() }
                            val leftEdge = windowStartMillis + (scroll.value * millisPerPx).toLong()
                            anchor.millis = if (programme == null) leftEdge else GuideAnchor.anchorFor(
                                programme = programme,
                                windowStartMillis = windowStartMillis,
                                leftEdgeMillis = leftEdge,
                                visibleMillis = (stripPx * millisPerPx).toLong(),
                            )
                        }
                        onFocusProgramme(row, programme)
                    },
                    onExitLeft = onExitLeftFromChannel,
                    onExitRight = onExitRightFromChannel,
                    rowHeight = rowHeight,
                )
                }
            }
        }
        }
        }
    }
}

/**
 * The live channels as a plain vertical list instead of the time-grid — one channel per row with
 * its logo, name, and now/next line. This is the "list mode instead of tiles" some users prefer on
 * a busy line-up. It keeps the exact same focus/key contract as [GuideGrid] so [HomeScreen] can
 * swap between the two with nothing else changing: focus follows the d-pad (updating the preview),
 * OK opens the channel menu, and LEFT from a row asks the host to reopen the category rail.
 */
@Composable
fun ChannelList(
    rows: List<ChannelsViewModel.Row>,
    selectedKey: Any?,
    focusRequestKey: Any? = null,
    focusRequestId: Int = 0,
    onSelectRow: (ChannelsViewModel.Row) -> Unit,
    onOpenRowOptions: (ChannelsViewModel.Row) -> Unit,
    onRowOptionsRelease: () -> Unit,
    onFocusRow: (ChannelsViewModel.Row) -> Unit,
    onExitLeftFromChannel: () -> Boolean = { false },
    onExitRightFromChannel: () -> Boolean = { false },
    modifier: Modifier = Modifier,
    /** Touch only: what a long press does (a remote has no long press — OK is [onSelectRow]). */
    onLongPressRow: ((ChannelsViewModel.Row) -> Unit)? = null,
) {
    val now = System.currentTimeMillis()
    val listState = rememberLazyListState()
    val returnFocus = remember { FocusRequester() }
    var focusedRowKey by remember { mutableStateOf<Any?>(null) }
    androidx.compose.runtime.LaunchedEffect(focusRequestId, focusRequestKey) {
        val index = rows.indexOfFirst { it.key == focusRequestKey }
        if (focusRequestId > 0 && index >= 0) {
            listState.scrollToItem(index)
            requestGuideRowFocus(returnFocus) { focusedRowKey == focusRequestKey }
        }
    }
    // Wrap-around: Up on the first channel goes to the last, Down on the last goes to the first.
    val wrapFocus = remember { FocusRequester() }
    var wrapKey by remember { mutableStateOf<Any?>(null) }
    var wrapRequest by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(wrapRequest) {
        if (wrapRequest == 0) return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == wrapKey }
        if (index >= 0) {
            listState.scrollToItem(index)
            requestGuideRowFocus(wrapFocus) { focusedRowKey == wrapKey }
        }
    }
    val wrapTo: (Int) -> Unit = { index ->
        rows.getOrNull(index)?.let { target ->
            wrapKey = target.key
            wrapRequest++
        }
    }
    // Same as the grid: the cursor stays in the middle and the channels move past it.
    @OptIn(ExperimentalFoundationApi::class)
    CompositionLocalProvider(LocalBringIntoViewSpec provides CenterBringIntoView) {
    LazyColumn(
        modifier = modifier.fillMaxSize().onFocusChanged { if (!it.hasFocus) focusedRowKey = null },
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
            ChannelListRow(
                row = row,
                isFirstRow = index == 0,
                isLastRow = index == rows.lastIndex,
                nowMillis = now,
                isSelected = row.key == selectedKey,
                strength = null,
                focusRequester = when (row.key) {
                        focusRequestKey -> returnFocus
                        wrapKey -> wrapFocus
                        else -> null
                    },
                    onWrapUp = { wrapTo(rows.lastIndex) },
                    onWrapDown = { wrapTo(0) },
                onSelect = { onSelectRow(row) },
                onOpenOptions = { onOpenRowOptions(row) },
                onOptionsRelease = onRowOptionsRelease,
                onFocus = {
                    focusedRowKey = row.key
                    onFocusRow(row)
                },
                onExitLeft = onExitLeftFromChannel,
                onLongPress = onLongPressRow?.let { { it(row) } },
            )
        }
    }
    }
}

/** Every copy's measured strength by channel id; empty until something has been tested or watched. */
@Composable
private fun rememberStrength(): State<(Channel, List<Channel>) -> StreamStrength?> {
    val context = LocalContext.current
    val repo = remember { ServiceLocator.get(context).diagnostics }
    val measured by repo.current.collectAsState()
    val picks by repo.picks.collectAsState()
    // The score is for the copy the row will actually open, which is not always its first.
    return remember(measured, picks) {
        mutableStateOf({ primary: Channel, variants: List<Channel> ->
            val opens = if (picks.isEmpty()) primary else DiagnosticsRepository.preferredAmong(primary, variants, picks)
            measured[opens.id]
        })
    }
}

/**
 * How well the copy this row opens has been arriving on this device, as a mark out of 100:
 * green plays with room to spare, amber only just keeps up, red cannot. A copy that has played
 * but whose bitrate is unknown gets a plain dot. Nothing at all for a channel never measured —
 * no mark means "not known", never "fine".
 */
@Composable
private fun StrengthMark(strength: StreamStrength?) {
    val grade = strength?.grade ?: return
    val score = strength.score
    val (color, label) = when (grade) {
        StrengthGrade.STRONG, StrengthGrade.PLAYS -> Color(0xFF43A047) to R.string.guide_strength_good
        StrengthGrade.BORDERLINE -> Color(0xFFFFB300) to R.string.guide_strength_fair
        StrengthGrade.TOO_SLOW, StrengthGrade.DEAD -> Color(0xFFE53935) to R.string.guide_strength_poor
    }
    val description = stringResource(label)
    Spacer(Modifier.width(6.dp))
    if (score != null) {
        Text(
            score.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(color)
                .padding(horizontal = 5.dp)
                .semantics { contentDescription = "$description, $score" },
        )
        return
    }
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = description },
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ChannelListRow(
    row: ChannelsViewModel.Row,
    isFirstRow: Boolean,
    isLastRow: Boolean,
    nowMillis: Long,
    isSelected: Boolean,
    strength: StreamStrength?,
    focusRequester: FocusRequester?,
    onSelect: () -> Unit,
    onOpenOptions: () -> Unit,
    onOptionsRelease: () -> Unit,
    onFocus: () -> Unit,
    onExitLeft: () -> Boolean,
    onExitRight: () -> Boolean = { false },
    onLongPress: (() -> Unit)? = null,
    onWrapUp: () -> Unit = {},
    onWrapDown: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = guideCellShape()
    val gloss = aeroGloss
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface,
                shape,
            )
            .glossy(gloss, shape)
            .then(
                if (focused) Modifier.border(2.dp, cursorOutline, shape)
                else Modifier,
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            // LEFT from a row reopens the collapsed rail, exactly like the grid's channel column.
            .onPreviewKeyEvent { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    isFirstRow && e.key == Key.DirectionUp -> {
                        if (e.nativeKeyEvent.repeatCount == 0) onWrapUp()
                        true
                    }
                    isLastRow && e.key == Key.DirectionDown -> {
                        if (e.nativeKeyEvent.repeatCount == 0) onWrapDown()
                        true
                    }
                    e.key == Key.DirectionLeft -> onExitLeft()
                    e.key == Key.DirectionRight -> onExitRight()
                    else -> false
                }
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .guideChannelActivation(
                enabled = focused,
                onClick = onSelect,
                onLongClick = { onLongPress?.invoke() ?: onOpenOptions() },
                onLongClickRelease = onOptionsRelease,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        row.primary.number?.let { num ->
            Text(
                "$num",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.width(42.dp),
            )
        }
        AsyncImage(
            model = row.primary.logoUrl,
            contentDescription = null,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.shownName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.variants.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.guide_qualities_count, row.variants.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            val nowProg = row.now
            Text(
                text = nowProg?.let { "${clockFormat.format(Date(it.startUtcMillis))}  ${it.title}" }
                    ?: stringResource(R.string.guide_no_info),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (nowProg != null) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(nowProg.progressAt(nowMillis).coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            row.next?.let { next ->
                Spacer(Modifier.height(3.dp))
                Text(
                    stringResource(R.string.guide_next_prefix, clockFormat.format(Date(next.startUtcMillis)), next.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Favouriting lives in the long-press menu now; the row only shows a small marker.
        if (row.primary.favourite) FavouriteMarker()
    }
}

/** A small, non-focusable star on favourite channels — status only, not a button. */
@Composable
private fun FavouriteMarker() {
    Icon(
        imageVector = Icons.Filled.Star,
        contentDescription = stringResource(R.string.common_favourite),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp).size(16.dp),
    )
}

@Composable
private fun TimeHeader(windowStartMillis: Long, scroll: androidx.compose.foundation.ScrollState) {
    Row(Modifier.fillMaxWidth().height(28.dp)) {
        // A live clock in the corner above the channel column.
        Box(Modifier.width(CHANNEL_COLUMN).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val clock by produceState(clockFormat.format(Date())) {
                while (true) {
                    value = clockFormat.format(Date())
                    delay(1_000L - System.currentTimeMillis() % 1_000L)
                }
            }
            Text(
                clock,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = if (isSciFi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        Row(
            Modifier
                .horizontalScroll(scroll)
                .background(if (LocalGlass.current != null) Color.Transparent else MaterialTheme.colorScheme.surface),
        ) {
            // A label every half hour across the whole window.
            repeat(HOURS_IN_WINDOW * 2) { i ->
                val slotStart = windowStartMillis + i * HALF_HOUR_MS
                Box(
                    Modifier.width(HALF_HOUR_WIDTH).height(28.dp).padding(start = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        clockFormat.format(Date(slotStart)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GuideRow(
    holdRequester: FocusRequester? = null,
    /** The moment Up and Down keep to while on programs; this row's program for it takes [programmeRequesters]. */
    anchorMillis: Long? = null,
    programmeRequesters: HashMap<Any, FocusRequester>? = null,
    row: ChannelsViewModel.Row,
    isFirstRow: Boolean,
    isLastRow: Boolean,
    windowStartMillis: Long,
    nowMillis: Long,
    scroll: androidx.compose.foundation.ScrollState,
    isSelected: Boolean,
    strength: StreamStrength? = null,
    focusRequester: FocusRequester?,
    onSelect: () -> Unit,
    onOpenOptions: () -> Unit,
    onOptionsRelease: () -> Unit,
    onFocus: () -> Unit,
    onProgramme: (Programme?) -> Unit,
    onFocusProgramme: (Programme?) -> Unit = {},
    onNoInfoSideways: (right: Boolean) -> Unit = {},
    onExitLeft: () -> Boolean = { false },
    onExitRight: () -> Boolean = { false },
    onWrapUp: () -> Unit = {},
    onWrapDown: () -> Unit = {},
    rowHeight: Dp = ROW_HEIGHT,
) {
    // Focus (the d-pad border) just moves the highlight. Selection (the filled cell) is the
    // channel the preview is playing — it only changes when you press OK.
    var focused by remember { mutableStateOf(false) }
    val sciFi = isSciFi
    val gloss = aeroGloss
    val shape = guideCellShape()
    // With many rows on screen there is only room for one line of text.
    val slim = rowHeight < SLIM_ROW_HEIGHT

    Row(
        Modifier
            .fillMaxWidth()
            .height(rowHeight)
            // Never let a held vertical direction fall out of the lazy guide at either edge.
            // Without this boundary Compose's spatial search can choose MainScreen's global rail.
            // At the top or bottom a fresh press wraps around to the other end; a held key stops
            // at the edge instead of racing round and round.
            .onPreviewKeyEvent { event ->
                val direction = event.key.guideVerticalDirection()
                if (event.type != KeyEventType.KeyDown || direction == null) return@onPreviewKeyEvent false
                val atEdge = GuideVerticalFocusBoundary.shouldConsume(
                    blockUp = isFirstRow,
                    blockDown = isLastRow,
                    direction = direction,
                )
                if (atEdge && event.nativeKeyEvent.repeatCount == 0) {
                    if (direction == GuideDirectionRepeatGate.Direction.UP) onWrapUp() else onWrapDown()
                }
                atEdge
            },
    ) {

        // ---- Fixed channel cell (does not scroll) --------------------------------------
        Row(
            Modifier
                .width(CHANNEL_COLUMN)
                .fillMaxSize()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .background(
                    when {
                        // Stronger than the tint for what's on now, but see-through enough for any logo.
                        focused && LocalGlass.current != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    },
                    shape,
                )
                .glossy(gloss, shape)
                .then(
                    if (focused) Modifier.border(
                        if (sciFi) 1.dp else 2.dp,
                        cursorOutline,
                        shape,
                    ) else Modifier,
                )
                .brackets(
                    when {
                        !sciFi -> null
                        focused -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    },
                    focused,
                )
                .then(if (holdRequester != null) Modifier.focusRequester(holdRequester) else Modifier)
                // LEFT from this leftmost column asks the host to reopen the collapsed category
                // rail; onExitLeft consumes the key only when it handled it (rail was hidden), so
                // moving left onto programme blocks and into an already-visible rail still works.
                // The remote's Menu / Info key opens the channel menu too, for remotes (Fire TV)
                // where holding OK is awkward.
                .onPreviewKeyEvent { e -> 
                    // No OK is being held here, so the options must not wait for one to be let go.
                    handleChannelKey(e, onExitLeft, onExitRight) { onOpenOptions(); onOptionsRelease() }
                }
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
                .guideChannelActivation(
                    enabled = focused,
                    onClick = onSelect,
                    onLongClick = onOpenOptions,
                    onLongClickRelease = onOptionsRelease,
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            row.primary.number?.let { num ->
                Text(
                    "$num",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.width(40.dp),
                )
            }
            // With a logo, the box shows the number and the logo alone, and the logo gets the
            // rest of the cell. The name only appears while the logo is loading, or when the
            // channel has no logo or it fails to load.
            val logoUrl = row.primary.logoUrl
            var logoShown by remember(logoUrl) { mutableStateOf(false) }
            Box(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = if (slim) 3.dp else 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (!logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = row.shownName,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.Center,
                        onSuccess = { logoShown = true },
                        onError = { logoShown = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (!logoShown) {
                    Column {
                        Text(
                            row.shownName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (row.variants.size > 1 && !slim) {
                            Text(
                                stringResource(R.string.guide_qualities_count, row.variants.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            // Favouriting lives in the long-press menu now; the cell only shows a small marker.
            if (row.primary.favourite) FavouriteMarker()
        }

        Spacer(Modifier.width(3.dp))

        // ---- Scrolling programme strip -------------------------------------------------
        Row(Modifier.horizontalScroll(scroll)) {
            val programmes = row.programmes
            val anchored = remember(programmes, anchorMillis) {
                anchorMillis?.let { GuideAnchor.programmeAt(programmes, it) }
            }
            val anchorRequester = remember { FocusRequester() }
            if (anchorMillis != null && programmeRequesters != null) {
                androidx.compose.runtime.DisposableEffect(row.key) {
                    programmeRequesters[row.key] = anchorRequester
                    onDispose {
                        if (programmeRequesters[row.key] === anchorRequester) programmeRequesters.remove(row.key)
                    }
                }
            }
            if (programmes.isEmpty()) {
                // Honest placeholder spanning the window, so a guide-less channel reads as
                // "no guide" rather than as a suspiciously empty gap. It takes the cursor like a program.
                NoInfoBlock(
                    scroll = scroll,
                    focusRequester = if (anchorMillis != null) anchorRequester else null,
                    onClick = { onProgramme(null) },
                    onFocus = { onFocusProgramme(null) },
                    onSideways = onNoInfoSideways,
                )
            } else {
                var cursor = windowStartMillis
                // A programme almost over (or a very short one) would otherwise be a sliver too
                // thin to read its name — the "Poi n..." problem. We floor each block at
                // [MIN_BLOCK_WIDTH] so the title stays legible, then carry the borrowed width as
                // `debt` and repay it out of the following gaps, so everything downstream stays
                // aligned with the time header instead of drifting right.
                var debt = 0.dp
                for (programme in programmes) {
                    // Clamp to the window's left edge; a programme that started earlier is
                    // drawn from `windowStart` so its block does not push everything right.
                    val start = programme.startUtcMillis.coerceAtLeast(windowStartMillis)
                    val gap = widthFor(cursor, start)
                    val repaid = minOf(debt, gap)
                    debt -= repaid
                    val spacer = gap - repaid
                    if (spacer > 0.dp) {
                        Spacer(Modifier.width(spacer))
                    }
                    val end = programme.endUtcMillis
                    val isNow = nowMillis in programme.startUtcMillis until end
                    val trueWidth = widthFor(start, end)
                    val drawnWidth = maxOf(trueWidth, MIN_BLOCK_WIDTH)
                    debt += drawnWidth - trueWidth
                    ProgrammeBlock(
                        title = programme.title,
                        width = drawnWidth,
                        titleLines = if (slim) 1 else 2,
                        isNow = isNow,
                        progress = if (isNow) programme.progressAt(nowMillis) else 0f,
                        onClick = { onProgramme(programme) },
                        onFocus = { onFocusProgramme(programme) },
                        focusRequester = if (programme === anchored) anchorRequester else null,
                    )
                    cursor = end
                }
            }
        }
    }
}

/** The one block of a channel with no guide info: as long as the timeline, and highlighted like a program. */
@Composable
private fun NoInfoBlock(
    scroll: androidx.compose.foundation.ScrollState,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    onSideways: (right: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val sciFi = isSciFi
    val gloss = aeroGloss
    val shape = guideCellShape()
    Box(
        Modifier
            .width(HALF_HOUR_WIDTH * HOURS_IN_WINDOW.toFloat() * 2)
            .fillMaxSize()
            .padding(end = 3.dp)
            .background(
                if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                shape,
            )
            .glossy(gloss, shape)
            .brackets(blockBracket(sciFi, focused, isNow = false), focused)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onPreviewKeyEvent { event ->
                val right = event.key == Key.DirectionRight
                if (!right && event.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) onSideways(right)
                true
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            stringResource(R.string.guide_no_info),
            style = MaterialTheme.typography.bodyMedium,
            color = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            // Stays at the left of the screen however far along the timeline is.
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(scroll.value, 0) }
                .padding(horizontal = 8.dp),
        )
    }
}

/** Sci-fi corner brackets for a program: bright on the cursor, plain for what's on now, faint after that. */
@Composable
private fun blockBracket(sciFi: Boolean, focused: Boolean, isNow: Boolean): Color? = when {
    !sciFi -> null
    focused -> MaterialTheme.colorScheme.onSurface
    else -> MaterialTheme.colorScheme.primary.copy(alpha = if (isNow) 0.85f else 0.4f)
}

@Composable
private fun ProgrammeBlock(
    title: String,
    width: Dp,
    titleLines: Int,
    isNow: Boolean,
    progress: Float,
    onClick: () -> Unit,
    onFocus: () -> Unit = {},
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val glass = LocalGlass.current != null
    val sciFi = isSciFi
    val gloss = aeroGloss
    val shape = guideCellShape()
    // Performance on TV boxes: a guide screen holds hundreds of these, so no `clip()` (each one
    // would get its own render layer) - the shape is drawn by background/border instead - and a
    // single focus node via `clickable` (an extra `focusable()` doubled the focus tree).
    Box(
        Modifier
            .width(width)
            .fillMaxSize()
            .padding(end = 3.dp)
            .background(
                when {
                    focused -> MaterialTheme.colorScheme.primary
                    isNow -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                shape,
            )
            .glossy(gloss, shape)
            .brackets(blockBracket(sciFi, focused, isNow), focused)
            .then(
                // On glass the tint alone marks what's on now.
                if (focused || (isNow && !glass)) Modifier.border(
                    if (focused) 2.dp else 1.dp,
                    if (focused) cursorOutline else MaterialTheme.colorScheme.primary,
                    shape,
                ) else Modifier,
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocus()
            }
            .clickable(onClick = onClick),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                focused -> MaterialTheme.colorScheme.onPrimary
                isNow -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 8.dp),
        )
        // How far through the current programme we are — a live fill along the bottom edge.
        if (isNow && progress > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    // Inset so the bar sits inside the rounded corners without needing a clip.
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * Shared key handling for a channel cell/row: LEFT may reopen the category rail (consumed only
 * when [onExitLeft] handled it); the remote's Menu or Info key opens the channel menu.
 */
private fun handleChannelKey(
    e: androidx.compose.ui.input.key.KeyEvent,
    onExitLeft: () -> Boolean,
    onExitRight: () -> Boolean,
    onMenu: () -> Unit,
): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when (e.key) {
        Key.DirectionLeft -> onExitLeft()
        Key.DirectionRight -> onExitRight()
        Key.Menu, Key.Info -> { onMenu(); true }
        else -> false
    }
}

/** Minutes between two instants, as guide width. Never negative; tiny slots stay legible. */
private fun widthFor(fromMillis: Long, toMillis: Long): Dp {
    val minutes = ((toMillis - fromMillis) / 60_000L).coerceAtLeast(0)
    return (minutes * MINUTE_DP).dp
}

// A weak TV box will happily scroll this; the whole strip is ~12h * 60 * 4dp = ~2880dp wide.
private const val MINUTE_DP = 4f
/**
 * Lazy rows are not guaranteed to have a focus target in the same frame as a scroll. Try
 * again only while Compose rejects the request; once accepted, stop immediately so a fast user
 * can move away with the d-pad without a later retry snapping focus back.
 */
private suspend fun requestGuideRowFocus(requester: FocusRequester, isTargetFocused: () -> Boolean) {
    repeat(GUIDE_RETURN_FOCUS_ATTEMPTS) { attempt ->
        if (isTargetFocused()) return
        delay(if (attempt == 0) GUIDE_RETURN_INITIAL_DELAY_MILLIS else GUIDE_RETURN_RETRY_DELAY_MILLIS)
        if (isTargetFocused()) return
        runCatching { requester.requestFocus() }
        delay(GUIDE_RETURN_SETTLE_DELAY_MILLIS)
        if (isTargetFocused()) return
    }
}

private fun Key.guideVerticalDirection(): GuideDirectionRepeatGate.Direction? = when (this) {
    Key.DirectionUp -> GuideDirectionRepeatGate.Direction.UP
    Key.DirectionDown -> GuideDirectionRepeatGate.Direction.DOWN
    else -> null
}

/**
 * TV remotes report Select as key events, and Compose's pointer long-click detector does not
 * consistently interpret Android TV key repeats. Start a timer on key-down so the menu opens as
 * soon as the threshold is reached, without waiting for release. Native long-press/repeat events
 * can trigger it earlier; key-up retains an elapsed-time fallback. Pointer/touch users still get
 * combinedClickable.
 * When the row's favourite child owns focus this handler is disabled, preserving the star action.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.guideChannelActivation(
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLongClickRelease: () -> Unit,
): Modifier = guideSelectKeys({ enabled }, onClick, onLongClick, onLongClickRelease).combinedClickable(
    onClick = onClick,
    onLongClick = {
        // Pointer/touch long-clicks have no Select key-up for the dialog guard to observe.
        onLongClick()
        onLongClickRelease()
    },
)

/** The remote's half of [guideChannelActivation]: a short OK against a held one. */
@Composable
private fun Modifier.guideSelectKeys(
    enabled: () -> Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onLongClickRelease: () -> Unit,
): Modifier {
    val scope = rememberCoroutineScope()
    var activeDownTimeMillis by remember { mutableLongStateOf(0L) }
    var longPressTriggered by remember { mutableStateOf(false) }
    var longPressJob by remember { mutableStateOf<Job?>(null) }
    return onPreviewKeyEvent { event ->
        if (!enabled() || !event.key.isGuideSelectKey()) return@onPreviewKeyEvent false
        when (event.type) {
            KeyEventType.KeyDown -> {
                val nativeEvent = event.nativeKeyEvent
                if (activeDownTimeMillis != nativeEvent.downTime) {
                    longPressJob?.cancel()
                    activeDownTimeMillis = nativeEvent.downTime
                    longPressTriggered = false
                    val pressDownTimeMillis = nativeEvent.downTime
                    longPressJob = scope.launch {
                        delay(GuideChannelActivationPolicy.LONG_PRESS_MILLIS)
                        if (
                            activeDownTimeMillis == pressDownTimeMillis &&
                            !longPressTriggered
                        ) {
                            longPressTriggered = true
                            longPressJob = null
                            onLongClick()
                        }
                    }
                }
                if (
                    !longPressTriggered &&
                    (nativeEvent.isLongPress || nativeEvent.repeatCount > 0)
                ) {
                    longPressJob?.cancel()
                    longPressJob = null
                    longPressTriggered = true
                    onLongClick()
                }
                true
            }
            KeyEventType.KeyUp -> {
                longPressJob?.cancel()
                longPressJob = null
                // Let go here but pressed somewhere else (a menu that just closed): not a press.
                if (activeDownTimeMillis == 0L) return@onPreviewKeyEvent true
                val wasLongPress = longPressTriggered
                val heldMillis = (
                    event.nativeKeyEvent.eventTime - activeDownTimeMillis
                ).coerceAtLeast(0L)
                activeDownTimeMillis = 0L
                longPressTriggered = false
                if (wasLongPress) {
                    onLongClickRelease()
                    return@onPreviewKeyEvent true
                }
                val action = GuideChannelActivationPolicy.action(
                    heldMillis = heldMillis,
                    systemReportedLongPress = false,
                )
                when (action) {
                    GuideChannelActivationPolicy.Action.WATCH -> onClick()
                    GuideChannelActivationPolicy.Action.OPEN_OPTIONS -> {
                        onLongClick()
                        // This fallback opens on key-up, so no later release event is coming.
                        onLongClickRelease()
                    }
                }
                true
            }
            else -> true
        }
    }
}

private fun Key.isGuideSelectKey(): Boolean =
    this == Key.DirectionCenter || this == Key.Enter || this == Key.NumPadEnter

private const val GUIDE_RETURN_FOCUS_ATTEMPTS = 6
private const val GUIDE_RETURN_INITIAL_DELAY_MILLIS = 100L
private const val GUIDE_RETURN_RETRY_DELAY_MILLIS = 250L
private const val GUIDE_RETURN_SETTLE_DELAY_MILLIS = 50L
private const val HOURS_IN_WINDOW = 24
private const val HALF_HOUR_MS = 30 * 60 * 1000L
private val CHANNEL_COLUMN = 220.dp
private val ROW_HEIGHT = 64.dp

/** Below this, a row fits one line of a program's title instead of two. */
private val SLIM_ROW_HEIGHT = 38.dp
/**
 * When the last Up/Down press arrived. While a direction is held (a key repeat, or presses closer
 * together than [HELD_GAP_MILLIS]) GuideGrid moves row to row itself, one per frame; a single press
 * is left to normal focus movement and glides.
 */
internal object GuideScrollPace {
    @Volatile var lastVerticalPressMillis = 0L
    @Volatile var held = false

    fun onVerticalPress(eventTimeMillis: Long, repeatCount: Int) {
        held = repeatCount > 0 || eventTimeMillis - lastVerticalPressMillis < HELD_GAP_MILLIS
        lastVerticalPressMillis = eventTimeMillis
    }

    private const val HELD_GAP_MILLIS = 220L
}

private val GLIDE = androidx.compose.animation.core.tween<Float>(
    durationMillis = 130,
    easing = androidx.compose.animation.core.FastOutSlowInEasing,
)

/** Keeps the focused row on the guide's middle row, at an exact row edge (see GuideGrid). */
@OptIn(ExperimentalFoundationApi::class)
private class CenterRowBringIntoView(private val centerOffsetPx: Float) : BringIntoViewSpec {
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float>
        get() = GLIDE

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - centerOffsetPx
}

/** Keeps the focused row in the middle of a list whose rows are not a fixed height. */
@OptIn(ExperimentalFoundationApi::class)
private object CenterBringIntoView : BringIntoViewSpec {
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float>
        get() = GLIDE

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset + size / 2f - containerSize / 2f
}

/** Where the cursor was, remembered across a guide refresh. */
private class CursorPlace(val row: ChannelsViewModel.Row, val programme: Programme?, val millis: Long)

/** Where the cursor is in time while it is on programs. Plain fields: nothing redraws for them. */
private class ProgrammeAnchor {
    var millis: Long? = null

    /** The channel and program the cursor is on; [programme] is null where there is no guide info. */
    var row: ChannelsViewModel.Row? = null
    var programme: Programme? = null

    /** The last arrow pressed was Up or Down, so the move under way must not change [millis]. */
    var vertical = false
}

/**
 * Sideways, across a channel's programs: scrolls only as far as needed. While [hold] is set (the
 * cursor is moving up or down) the timeline stays exactly where it is.
 */
@OptIn(ExperimentalFoundationApi::class)
private class SidewaysBringIntoView : BringIntoViewSpec {
    var hold = false

    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float>
        get() = GLIDE

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val trailing = offset + size
        return when {
            hold -> 0f
            // Wider than the screen: show its start, or leave it if it already fills the view.
            size > containerSize -> when {
                offset > 0f -> offset
                trailing < containerSize -> trailing - containerSize
                else -> 0f
            }
            offset < 0f -> offset
            trailing > containerSize -> trailing - containerSize
            else -> 0f
        }
    }
}
private val ROW_GAP = 3.dp
// Floor for a programme block so a nearly-finished or very short show still shows its name.
private val MIN_BLOCK_WIDTH = 72.dp
private val HALF_HOUR_WIDTH: Dp = (30 * MINUTE_DP).dp

private val clockFormat = SimpleDateFormat("h:mm a", Locale.US)
