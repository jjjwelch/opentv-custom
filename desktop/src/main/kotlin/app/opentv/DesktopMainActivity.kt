/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import android.app.Activity
import androidx.savedstate.SavedState
import androidx.savedstate.read

/** The main window, under the name the shared screens know it by. */
class MainActivity(close: () -> Unit, restart: () -> Unit) : Activity(close, restart) {
    fun enterPipNow() = Unit
}

/** Reads a screen's arguments the way Android's own bundles are read. */
internal fun SavedState.getString(key: String): String? = read { getStringOrNull(key) }
