/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row as LayoutRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val HALF_HOUR = 1_800_000L
private const val VISIBLE = 5 * HALF_HOUR
private const val ROWS = 7

private val Accent = Color(0xFF7C93FF)
private val Base = Color(0xFF0A0C1C)
private val Soft = Color(0xFFD6D7E0)
private val Cell = RoundedCornerShape(9.dp)
private val clock = DateTimeFormatter.ofPattern("h:mm a")

fun clockText(millis: Long): String = clock.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** The guide's cursor. Up and Down keep to one time slot, as in the Android app. */
class GuideState {
    var rows by mutableStateOf<List<Row>>(emptyList())
    var cursor by mutableIntStateOf(0)
    var slot by mutableLongStateOf(0L)
    var windowStart by mutableLongStateOf(0L)
    var tint by mutableFloatStateOf(0.76f)

    fun show(newRows: List<Row>) {
        rows = newRows
        open()
    }

    /** Opens on the channel that is playing, at what's on now. */
    fun open() {
        val now = System.currentTimeMillis()
        cursor = rows.indexOfFirst { it.playable }.coerceAtLeast(0)
        slot = now
        windowStart = now - now % HALF_HOUR
    }

    fun current(row: Row? = rows.getOrNull(cursor)): Programme? = row?.programmes?.firstOrNull { slot >= it.start && slot < it.stop }

    fun vertical(by: Int) {
        if (rows.isNotEmpty()) cursor = (cursor + by).mod(rows.size)
    }

    fun sideways(right: Boolean) {
        val now = System.currentTimeMillis()
        val at = current()
        slot = when {
            right -> at?.stop ?: (slot + HALF_HOUR)
            at != null -> at.start - 1
            else -> slot - HALF_HOUR
        }.coerceAtLeast(now).coerceAtMost(now + 23 * 3_600_000L)
        val earliest = now - now % HALF_HOUR
        while (slot >= windowStart + VISIBLE - HALF_HOUR) windowStart += HALF_HOUR
        while (slot < windowStart && windowStart > earliest) windowStart -= HALF_HOUR
    }
}

@Composable
fun GuideOverlay(state: GuideState, now: Long, figuresShown: Boolean, onPick: (Row) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Base.copy(alpha = state.tint)).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // The figures sit at the top right, so the description leaves them room.
        Box(Modifier.padding(end = if (figuresShown) 400.dp else 0.dp)) { Header(state, now) }
        LayoutRow(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(clockText(now), Modifier.width(CHANNEL_WIDTH), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            repeat(5) { i ->
                Text(clockText(state.windowStart + i * HALF_HOUR), Modifier.weight(1f).padding(start = 6.dp), color = Soft, fontSize = 13.sp)
            }
        }
        val rows = state.rows
        val shown = minOf(ROWS, rows.size)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(shown) { i ->
                // The cursor stays in the middle and the channels move past it.
                val index = (state.cursor - shown / 2 + i).mod(rows.size)
                GuideRow(state, rows[index], index == state.cursor, now, Modifier.weight(1f)) { at ->
                    state.cursor = index
                    if (at != null) state.slot = maxOf(at.start, now)
                    onPick(rows[index])
                }
            }
            repeat(ROWS - shown) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private val CHANNEL_WIDTH = 210.dp

@Composable
private fun Header(state: GuideState, now: Long) {
    val row = state.rows.getOrNull(state.cursor)
    val programme = state.current()
    Column(Modifier.fillMaxWidth().height(104.dp)) {
        Text(
            listOfNotNull(row?.number?.ifEmpty { null }, row?.name ?: "Loading the guide…").joinToString("  "),
            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        if (row != null) {
            Text(
                programme?.let { "${clockText(it.start)}–${clockText(it.stop)}   ${it.title}" } ?: "No guide information",
                color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val later = programme?.start?.let { it > now } == true
            Text(
                listOfNotNull(
                    if (later) "Starts at ${clockText(programme!!.start)}" else null,
                    programme?.description?.ifBlank { null },
                ).joinToString("  ·  "),
                color = Soft, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GuideRow(state: GuideState, row: Row, selected: Boolean, now: Long, modifier: Modifier, onClick: (Programme?) -> Unit) {
    LayoutRow(modifier.fillMaxWidth()) {
        Box(
            Modifier.width(CHANNEL_WIDTH - 4.dp).fillMaxHeight().clip(Cell)
                .background(if (row.playable) Accent.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.12f))
                .clickable { onClick(null) }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                listOf(row.number, row.name).filter { it.isNotEmpty() }.joinToString("  "),
                color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val end = state.windowStart + VISIBLE
            val visible = row.programmes.filter { it.stop > state.windowStart && it.start < end }
            val cursorOn = if (selected) state.current(row) else null
            if (visible.isEmpty()) {
                Block("No guide information", selected, false, Modifier.fillMaxSize()) { onClick(null) }
            }
            visible.forEach { p ->
                val from = maxOf(p.start, state.windowStart)
                val to = minOf(p.stop, end)
                Block(
                    p.title,
                    focused = p === cursorOn,
                    live = now >= p.start && now < p.stop,
                    modifier = Modifier
                        .offset(x = maxWidth * ((from - state.windowStart) / VISIBLE.toFloat()))
                        .width(maxWidth * ((to - from) / VISIBLE.toFloat())).fillMaxHeight().padding(end = 3.dp),
                ) { onClick(p) }
            }
        }
    }
}

@Composable
private fun Block(title: String, focused: Boolean, live: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(Cell)
            .background(
                when {
                    focused -> Accent
                    live -> Accent.copy(alpha = 0.28f)
                    else -> Color.White.copy(alpha = 0.09f)
                },
            )
            .then(if (focused) Modifier.border(2.dp, Color.White, Cell) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            title, color = if (focused) Color(0xFF10121E) else Color.White, fontSize = 14.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
