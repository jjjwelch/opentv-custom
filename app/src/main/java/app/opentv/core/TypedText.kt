/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * Letters typed on a real keyboard while the on-screen one is showing, sent by the desktop app's
 * window. [BACKSPACE] takes the last one back.
 */
object TypedText {
    const val BACKSPACE = "\b"
    /** True while a text box has the keyboard, so that letters in it aren't taken for shortcuts. */
    @Volatile var boxOpen = false
    val keys = MutableSharedFlow<String>(extraBufferCapacity = 32)
}
