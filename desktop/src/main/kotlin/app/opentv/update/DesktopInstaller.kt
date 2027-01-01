/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.update

import android.content.Context
import okhttp3.OkHttpClient

/** The desktop app doesn't update itself yet (BuildConfig.PLAY_STORE keeps the whole updater out of sight). */
class ApkInstaller(@Suppress("UNUSED_PARAMETER") http: OkHttpClient) {
    fun downloadAndInstall(context: Context, url: String, expectedBytes: Long, onProgress: (Float) -> Unit) {
        java.awt.Desktop.getDesktop().browse(java.net.URI(app.opentv.core.ProjectInfo.RELEASES_URL))
    }
}
