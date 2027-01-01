/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package coil.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import app.opentv.desktop.DesktopLogos

/** The Android app's image loader, by its older name. */
@Composable
fun AsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onSuccess: (() -> Unit)? = null,
    onError: (() -> Unit)? = null,
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = ContentScale.Fit,
) = coil3.compose.AsyncImage(
    model = if (model is String) DesktopLogos.find(model) else model,
    contentDescription = contentDescription,
    modifier = modifier,
    onSuccess = onSuccess?.let { done -> { _ -> done() } },
    onError = onError?.let { failed -> { _ -> failed() } },
    alignment = alignment,
    contentScale = contentScale,
)
