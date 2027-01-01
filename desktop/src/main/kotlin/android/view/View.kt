/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.view

import android.content.Context
import app.opentv.desktop.DesktopAwake

class Window {
    fun addFlags(flags: Int) = DesktopAwake.hold(this)
    fun clearFlags(flags: Int) = DesktopAwake.release(this)
}

open class View(val context: Context) {
    var isFocusable: Boolean = false
    var keepScreenOn: Boolean = false
    var layoutParams: ViewGroup.LayoutParams? = null
    fun setBackgroundColor(color: Int) = Unit
}

class ViewGroup {
    class LayoutParams(val width: Int, val height: Int) {
        companion object { const val MATCH_PARENT = -1 }
    }
}

class WindowManager {
    object LayoutParams { const val FLAG_KEEP_SCREEN_ON = 128 }
}

/** The button codes the remote-button settings are saved under. */
object KeyEvent {
    const val KEYCODE_HOME = 3
    const val KEYCODE_BACK = 4
    const val KEYCODE_DPAD_UP = 19
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_DPAD_CENTER = 23
    const val KEYCODE_VOLUME_UP = 24
    const val KEYCODE_VOLUME_DOWN = 25
    const val KEYCODE_POWER = 26
    const val KEYCODE_ENTER = 66
    const val KEYCODE_ESCAPE = 111
    const val KEYCODE_NUMPAD_ENTER = 160
    const val KEYCODE_VOLUME_MUTE = 164
    const val KEYCODE_GUIDE = 172
    const val KEYCODE_PROG_RED = 183
    const val KEYCODE_PROG_GREEN = 184
    const val KEYCODE_PROG_YELLOW = 185
    const val KEYCODE_PROG_BLUE = 186

    /** Any other key on the keyboard: its Java code, moved out of the way of Android's. */
    const val KEYBOARD_BASE = 100_000

    fun keyCodeToString(code: Int): String =
        if (code >= KEYBOARD_BASE) java.awt.event.KeyEvent.getKeyText(code - KEYBOARD_BASE).replace(' ', '_') else code.toString()
}
