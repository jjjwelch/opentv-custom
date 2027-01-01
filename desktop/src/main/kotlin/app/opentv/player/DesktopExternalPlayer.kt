/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.player

import android.content.Context
import android.widget.Toast
import app.opentv.R
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Channel
import app.opentv.data.model.shownName
import java.io.File

/** "Open in external player": hands the channel to whatever program opens playlists on this computer. */
object ExternalPlayer {
    suspend fun play(context: Context, channel: Channel, chooser: Boolean) {
        val graph = ServiceLocator.get(context)
        val source = graph.sourceRepository.byId(channel.sourceId)
        val spec = StreamSpec.parse(graph.catalogRepository.resolvePlaybackUrl(channel, source))
        runCatching {
            val file = File(context.cacheDir, "channel.m3u")
            file.writeText("#EXTM3U\n#EXTINF:-1,${channel.shownName}\n${spec.url}\n")
            java.awt.Desktop.getDesktop().open(file)
        }.onFailure {
            Toast.makeText(context, context.getString(R.string.guide_no_external_player), Toast.LENGTH_SHORT).show()
        }
    }
}
