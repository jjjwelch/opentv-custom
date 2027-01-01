/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.compose.foundation.layout

import androidx.compose.runtime.Composable

/** A PC has no keyboard that slides over the screen. */
val WindowInsets.Companion.isImeVisible: Boolean
    @Composable get() = false
