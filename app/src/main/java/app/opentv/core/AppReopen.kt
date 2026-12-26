/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import kotlinx.coroutines.flow.MutableSharedFlow

/** How the activity tells the app shell it has been opened again after being left. */
object AppReopen {
    /**
     * Sent when the app comes back after Home, another app or the TV sleeping. True when OpenTV
     * itself opened the other app (an external player, a web page), so the screen should stay put.
     */
    val reopened = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)

    /** The activity is being rebuilt in place (a language change), not opened by the user. */
    @Volatile var rebuilding = false
}
