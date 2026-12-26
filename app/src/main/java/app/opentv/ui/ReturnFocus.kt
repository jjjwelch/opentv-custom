/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay

/**
 * Puts the cursor back on the item that opened another page once that page is closed. Navigation
 * rebuilds a screen when you come back to it and would otherwise start at its first button.
 *
 * Call [opening] with the item's key as it opens its page, and add [item] to that item's modifier.
 */
class ReturnFocus internal constructor(private val saved: MutableState<String>) {
    /** The item to go back to on this visit; empty when the screen was opened afresh. */
    private val target = saved.value
    private val requester = FocusRequester()
    private var reached = false

    fun opening(key: String) {
        saved.value = key
    }

    fun item(key: String): Modifier =
        if (target.isEmpty() || key != target) Modifier
        else Modifier.focusRequester(requester).onFocusChanged { if (it.hasFocus) reached = true }

    /** Asks until the item has the cursor: a list may need a few frames to lay it out. */
    internal suspend fun restore() {
        if (target.isEmpty()) return
        saved.value = ""
        var tries = 0
        while (!reached && tries++ < 60) {
            runCatching { requester.requestFocus() }
            if (!reached) delay(16)
        }
    }
}

@Composable
fun rememberReturnFocus(): ReturnFocus {
    val saved = rememberSaveable { mutableStateOf("") }
    val focus = remember { ReturnFocus(saved) }
    LaunchedEffect(focus) { focus.restore() }
    return focus
}
