/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Short messages near the bottom of the window, as Android shows them. */
object DesktopMessages {
    private class Message(val text: String, val millis: Long, val atTop: Boolean)

    private val current = MutableStateFlow<Message?>(null)

    /** [atTop] keeps it clear of the player's buttons. */
    fun show(text: String, millis: Long, atTop: Boolean = false) {
        current.value = Message(text, millis, atTop)
    }

    @Composable
    fun Show() {
        val message by current.collectAsState()
        val shown = message ?: return
        LaunchedEffect(shown) {
            delay(shown.millis)
            if (current.value === shown) current.value = null
        }
        Box(Modifier.fillMaxSize().padding(vertical = if (shown.atTop) 24.dp else 48.dp),
            contentAlignment = if (shown.atTop) Alignment.TopCenter else Alignment.BottomCenter,
       ) {
            Text(
                shown.text,
                Modifier.background(Color(0xF0303038), RoundedCornerShape(24.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
                color = Color.White,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
