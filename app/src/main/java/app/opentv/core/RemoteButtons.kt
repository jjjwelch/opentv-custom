/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.core

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The remote's shortcut buttons: Guide, and the four colored buttons. Each action can be given any
 * button in Settings → Remote buttons (some remotes send their own codes for the colored keys).
 */
enum class RemoteAction(val defaultKeyCode: Int) {
    GUIDE(KeyEvent.KEYCODE_GUIDE),
    CATEGORIES(KeyEvent.KEYCODE_PROG_RED),
    SEARCH(KeyEvent.KEYCODE_PROG_GREEN),
    REFRESH(KeyEvent.KEYCODE_PROG_YELLOW),
    SETTINGS(KeyEvent.KEYCODE_PROG_BLUE),
}

/** Which button does what, saved on the device. A key code of [NONE] means no button. */
class RemoteButtons private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("remote_buttons", Context.MODE_PRIVATE)

    private val _assignments = MutableStateFlow(read())
    val assignments: StateFlow<Map<RemoteAction, Int>> = _assignments.asStateFlow()

    private fun read(): Map<RemoteAction, Int> =
        RemoteAction.entries.associateWith { prefs.getInt(it.name, it.defaultKeyCode) }

    fun assign(action: RemoteAction, keyCode: Int) {
        val edit = prefs.edit()
        // One button, one job: giving a button to this action takes it from any other.
        RemoteAction.entries.filter { it != action && _assignments.value[it] == keyCode }
            .forEach { edit.putInt(it.name, NONE) }
        edit.putInt(action.name, keyCode).apply()
        _assignments.value = read()
    }

    fun clear(action: RemoteAction) {
        prefs.edit().putInt(action.name, NONE).apply()
        _assignments.value = read()
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
        _assignments.value = read()
    }

    fun actionFor(keyCode: Int): RemoteAction? =
        if (keyCode == NONE) null else _assignments.value.entries.firstOrNull { it.value == keyCode }?.key

    companion object {
        const val NONE = -1

        @Volatile private var instance: RemoteButtons? = null
        fun get(context: Context): RemoteButtons =
            instance ?: synchronized(this) { instance ?: RemoteButtons(context).also { instance = it } }

        /** The color a colored button is drawn in above its icon; null for any other button. */
        fun colorOf(keyCode: Int): Color? = when (keyCode) {
            KeyEvent.KEYCODE_PROG_RED -> Color(0xFFE53935)
            KeyEvent.KEYCODE_PROG_GREEN -> Color(0xFF43A047)
            KeyEvent.KEYCODE_PROG_YELLOW -> Color(0xFFFDD835)
            KeyEvent.KEYCODE_PROG_BLUE -> Color(0xFF1E88E5)
            else -> null
        }

        /** Names for buttons that stand for something else, such as the desktop app's F1 for Guide. */
        var ownNames: Map<Int, String> = emptyMap()

        /** A readable name for a button, for the settings screen. */
        fun nameOf(keyCode: Int): String = ownNames[keyCode] ?: when (keyCode) {
            NONE -> "Not set"
            KeyEvent.KEYCODE_GUIDE -> "Guide"
            KeyEvent.KEYCODE_PROG_RED -> "Red"
            KeyEvent.KEYCODE_PROG_GREEN -> "Green"
            KeyEvent.KEYCODE_PROG_YELLOW -> "Yellow"
            KeyEvent.KEYCODE_PROG_BLUE -> "Blue"
            else -> KeyEvent.keyCodeToString(keyCode)
                .removePrefix("KEYCODE_")
                .split('_')
                .joinToString(" ") { part -> part.lowercase().replaceFirstChar { it.uppercase() } }
        }

        /** Buttons that can't be given a job: the ones every screen needs to move around. */
        val reserved = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }
}

/**
 * Hand-offs between the app shell (which hears the buttons) and the guide (which owns the
 * Categories panel), plus a switch the "press a button" screen uses to hear buttons itself.
 */
object RemoteCommands {
    /** Set by the guide-key handler; the guide opens its Categories panel and clears it. */
    val openCategories = MutableStateFlow(false)

    /** Buttons pressed anywhere in the app, heard by the activity and acted on by the app shell. */
    val actions = kotlinx.coroutines.flow.MutableSharedFlow<RemoteAction>(extraBufferCapacity = 8)

    /** While true, buttons go to the Remote buttons screen instead of doing their jobs. */
    @Volatile var learning = false

    /** The last button the app saw (key code to scan code), shown on the Remote buttons screen. */
    val lastKey = MutableStateFlow<Pair<Int, Int>?>(null)

    /** While [learning], the next button that can be given a job. */
    val captured = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4)
}
