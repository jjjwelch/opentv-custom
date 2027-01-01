/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.opentv.desktop.DesktopBack
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Esc, where a remote has Back. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val current by rememberUpdatedState(onBack)
    val entry = remember { DesktopBack.Entry { current() } }
    DisposableEffect(entry) {
        DesktopBack.add(entry)
        onDispose { DesktopBack.remove(entry) }
    }
    androidx.compose.runtime.SideEffect { entry.enabled = enabled }
}

class FileLauncher<I>(private val onResult: (Uri?) -> Unit) {
    fun launch(input: I) {
        val dialog = FileDialog(null as Frame?, "", FileDialog.LOAD).apply { isVisible = true }
        onResult(dialog.file?.let { Uri.fromFile(File(dialog.directory, it)) })
    }
}

@Composable
fun <I> rememberLauncherForActivityResult(contract: ActivityResultContract<I>, onResult: (Uri?) -> Unit): FileLauncher<I> {
    val current by rememberUpdatedState(onResult)
    return remember { FileLauncher<I> { current(it) } }
}
