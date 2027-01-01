/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import app.opentv.desktop.DesktopStrings

@Composable
@ReadOnlyComposable
fun stringResource(id: Int): String = DesktopStrings.get(id)

@Composable
@ReadOnlyComposable
fun stringResource(id: Int, vararg formatArgs: Any?): String = DesktopStrings.get(id, *formatArgs)

@Composable
@ReadOnlyComposable
fun pluralStringResource(id: Int, count: Int, vararg formatArgs: Any?): String = DesktopStrings.plural(id, count, *formatArgs)
