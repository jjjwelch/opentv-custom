/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import android.app.DesktopApplication
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import app.opentv.Routes
import app.opentv.core.TypedText
import app.opentv.ui.theme.dialogSurface
import java.net.URLEncoder

/** Plays any stream address typed in by hand, without adding it to the channels. */
object StreamTest {
    private const val LAST = "last_address"
    private val prefs = DesktopApplication.getSharedPreferences("desktop", Context.MODE_PRIVATE)

    var boxOpen by mutableStateOf(false)
        private set

    /** The address being tried, until what it turned out to be has been shown. */
    @Volatile private var waitingFor: String? = null

    fun open() {
        boxOpen = true
    }

    @Composable
    fun Box(nav: NavHostController) {
        if (!boxOpen) return
        // An address that was just copied is most likely the one to try; otherwise the last one.
        val offered = remember {
            ClipboardManager.primaryClip?.getItemAt(0)?.coerceToText(DesktopApplication)?.toString()?.trim()
                ?.takeIf { SCHEME.containsMatchIn(it) && it.none(Char::isWhitespace) }
                ?: prefs.getString(LAST, "").orEmpty()
        }
        var address by remember { mutableStateOf(TextFieldValue(offered, TextRange(0, offered.length))) }
        val field = remember { FocusRequester() }

        fun play() {
            val typed = address.text.trim()
            if (typed.isEmpty()) return
            boxOpen = false
            play(nav, if ("://" in typed) typed else "http://$typed")
        }

        Dialog(onDismissRequest = { boxOpen = false }) {
            Column(
                Modifier.width(640.dp).clip(RoundedCornerShape(16.dp)).background(dialogSurface).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Test a stream", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    label = { Text("Stream address (.m3u8, .ts, ...)") },
                    modifier = Modifier.fillMaxWidth().focusRequester(field)
                        .onFocusChanged { TypedText.boxOpen = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                            // On letting go, so that the player's page doesn't get half of the press.
                            if (event.type == KeyEventType.KeyUp) play()
                            true
                        },
                )
                Text(
                    "It plays once and isn't added to your channels. Headers can follow a | at the end, as in playlists.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { boxOpen = false }) { Text("Cancel") }
                    Button(onClick = ::play, enabled = address.text.isNotBlank()) { Text("Play") }
                }
            }
            LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
            DisposableEffect(Unit) { onDispose { TypedText.boxOpen = false } }
        }
    }

    private fun play(nav: NavHostController, address: String) {
        prefs.edit().putString(LAST, address).apply()
        waitingFor = address.substringBefore('|')
        // Encoded twice because it is decoded twice on the way: once by the navigation and once by
        // the page. Otherwise a % or + that belongs to the address would be lost.
        fun twice(text: String) = URLEncoder.encode(URLEncoder.encode(text, "UTF-8"), "UTF-8")
        nav.navigate("vod?key=test${System.currentTimeMillis()}&url=${twice(address)}&title=${twice("Test stream")}&ua=") {
            // Trying another one replaces the one before, so Back leads out at once.
            popUpTo(Routes.VOD_PLAYER) { inclusive = true }
        }
    }

    /** Told by the player how a stream is going; says once what the one being tried is made of. */
    fun playing(address: String, figure: (String) -> String?) {
        if (address != waitingFor) return
        waitingFor = null
        val parts = listOfNotNull(
            "${figure("width")} x ${figure("height")}",
            figure("container-fps")?.toDoubleOrNull()?.let { "%.4g frames a second".format(it) },
            figure("video-format")?.uppercase(),
            figure("audio-codec-name")?.uppercase()?.let { "sound $it" } ?: "no sound",
            figure("hls-bitrate")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { "%.1f Mb/s".format(it / 1e6) },
        )
        DesktopLog.write("tested stream: $parts")
        DesktopMessages.show("It works:  " + parts.joinToString("  ·  "), 8_000, atTop = true)
    }

    private val SCHEME = Regex("^(https?|rtsp|rtmp|udp|rtp|srt|file)://", RegexOption.IGNORE_CASE)
}
