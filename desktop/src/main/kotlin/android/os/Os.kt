/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.os

object Build {
    object VERSION { const val SDK_INT = 36 }
    object VERSION_CODES { const val M = 23; const val O = 26; const val S = 31 }
}

object SystemClock {
    fun elapsedRealtime(): Long = System.nanoTime() / 1_000_000
}
