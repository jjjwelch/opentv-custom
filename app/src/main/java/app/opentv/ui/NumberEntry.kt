/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import app.opentv.ui.theme.menuShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp

/** Typing a channel number on the remote, shared by the full-screen player and the guide. */

/** The longest channel number that can be typed. */
internal const val NUMBER_ENTRY_MAX_DIGITS = 4

/** How long after the last digit the number is taken as finished. */
internal const val NUMBER_ENTRY_TIMEOUT_MILLIS = 2_000L

/** Adds [digit] to what has been typed so far; digits past the longest number are ignored. */
internal fun appendDigit(entry: String, digit: Char): String =
    (entry + digit).take(NUMBER_ENTRY_MAX_DIGITS)

/** Maps a remote's number keys (top row and numeric keypad) to a digit, or null for other keys. */
internal fun keyToDigit(key: Key): Char? = when (key) {
    Key.Zero, Key.NumPad0 -> '0'
    Key.One, Key.NumPad1 -> '1'
    Key.Two, Key.NumPad2 -> '2'
    Key.Three, Key.NumPad3 -> '3'
    Key.Four, Key.NumPad4 -> '4'
    Key.Five, Key.NumPad5 -> '5'
    Key.Six, Key.NumPad6 -> '6'
    Key.Seven, Key.NumPad7 -> '7'
    Key.Eight, Key.NumPad8 -> '8'
    Key.Nine, Key.NumPad9 -> '9'
    else -> null
}

/** The number as it is typed, or a short message about it. */
@Composable
internal fun NumberEntryBubble(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(32.dp)
            .clip(menuShape(12.dp))
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = 28.dp, vertical = 16.dp),
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.displaySmall)
    }
}
