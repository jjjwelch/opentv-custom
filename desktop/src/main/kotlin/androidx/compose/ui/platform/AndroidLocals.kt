/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.compose.ui.platform

import android.app.DesktopApplication
import android.content.Context
import android.view.View
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.LifecycleOwner

val LocalContext: ProvidableCompositionLocal<Context> = staticCompositionLocalOf { DesktopApplication }
val LocalView: ProvidableCompositionLocal<View> = staticCompositionLocalOf { View(DesktopApplication) }
val LocalLifecycleOwner: ProvidableCompositionLocal<LifecycleOwner>
    get() = androidx.lifecycle.compose.LocalLifecycleOwner
