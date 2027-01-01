/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.compose.ui.text.font

import app.opentv.desktop.DesktopStrings

fun Font(resId: Int, weight: FontWeight): Font =
    androidx.compose.ui.text.platform.Font(resource = "android/${DesktopStrings.name(resId)}.ttf", weight = weight)
