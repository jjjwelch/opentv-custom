/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import app.opentv.core.RemoteButtons
import app.opentv.core.RemoteCommands
import app.opentv.core.TypedText
import android.app.DesktopApplication
import com.sun.jna.Platform
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import javax.swing.Timer

/** What Esc does, newest first, the way a remote's Back button works. */
object DesktopBack {
    class Entry(val action: () -> Unit) {
        var enabled = true
    }

    private val entries = mutableListOf<Entry>()

    fun add(entry: Entry) { entries += entry }
    fun remove(entry: Entry) { entries -= entry }

    fun press(): Boolean {
        val entry = entries.lastOrNull { it.enabled } ?: return false
        entry.action()
        return true
    }
}

/** The part of the window the arrow keys move around in: the page itself, or the box open over it. */
object DesktopFocus {
    private class Part(val focus: FocusManager, val mode: InputModeManager)

    private val managers = mutableListOf<Part>()
    val current: FocusManager? get() = managers.lastOrNull()?.focus

    /** After a click Compose stops marking the selected item; the keys bring that back. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun keysInUse() {
        managers.lastOrNull()?.mode?.let { if (it.inputMode != InputMode.Keyboard) it.requestInputMode(InputMode.Keyboard) }
    }
    val boxOpen: Boolean get() = managers.size > 1

    @Composable
    fun Register() {
        val focus = LocalFocusManager.current
        val mode = LocalInputModeManager.current
        DisposableEffect(focus, mode) {
            val part = Part(focus, mode)
            managers += part
            onDispose { managers -= part }
        }
    }
}

/**
 * Hears every key before the window does: keeps count of a key that is held, and does the jobs the
 * remote's colored buttons have on a television.
 */
object DesktopKeys : KeyEventDispatcher {
    var repeats = 0
        private set
    var downAt = 0L
        private set
    var eventAt = 0L
        private set

    var onFullScreen: () -> Unit = {}
    var onGuide: () -> Unit = {}

    private var down = 0
    private var heldRelease: Timer? = null
    /** Let go of after closing a box: the page underneath must not take it as Back. */
    private var swallowEscape = false
    /** A shortcut's key: its release belongs to it too. */
    private var taken = 0

    private val shortcuts = mapOf(
        KeyEvent.VK_F1 to android.view.KeyEvent.KEYCODE_GUIDE,
        KeyEvent.VK_F2 to android.view.KeyEvent.KEYCODE_PROG_RED,
        KeyEvent.VK_F3 to android.view.KeyEvent.KEYCODE_PROG_GREEN,
        KeyEvent.VK_F4 to android.view.KeyEvent.KEYCODE_PROG_YELLOW,
        KeyEvent.VK_F5 to android.view.KeyEvent.KEYCODE_PROG_BLUE,
        KeyEvent.VK_UP to android.view.KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.VK_DOWN to android.view.KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.VK_LEFT to android.view.KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.VK_RIGHT to android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.VK_ENTER to android.view.KeyEvent.KEYCODE_ENTER,
        KeyEvent.VK_ESCAPE to android.view.KeyEvent.KEYCODE_ESCAPE,
    )

    fun install() {
        RemoteButtons.ownNames = shortcuts.entries.associate { (key, code) -> code to KeyEvent.getKeyText(key) }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = when (event.id) {
        KeyEvent.KEY_PRESSED -> pressed(event)
        KeyEvent.KEY_RELEASED -> released(event)
        // The letter of a shortcut must not land in the text box the shortcut opens.
        else -> taken != 0
    }

    private fun pressed(event: KeyEvent): Boolean {
        eventAt = System.nanoTime() / 1_000_000
        DesktopFocus.keysInUse()
        // Linux reports a held key as let go and pressed again, over and over.
        heldRelease?.stop()
        heldRelease = null
        if (event.keyCode == down) {
            repeats++
        } else {
            down = event.keyCode
            downAt = eventAt
            repeats = 0
        }
        if (event.keyCode == KeyEvent.VK_ESCAPE && repeats == 0) swallowEscape = DesktopFocus.boxOpen
        if (shortcut(event)) {
            taken = event.keyCode
            return true
        }
        return false
    }

    private fun shortcut(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.VK_F11) {
            if (repeats == 0) onFullScreen()
            return true
        }
        // Letters with a job, unless something is being typed or a box is open.
        val typing = TypedText.boxOpen || TypedText.keys.subscriptionCount.value > 0
        if (!typing && !event.isControlDown && !event.isAltDown && !event.isMetaDown) {
            if (event.keyCode == KeyEvent.VK_F) {
                if (repeats == 0) onFullScreen()
                return true
            }
            if (event.keyCode == KeyEvent.VK_U && !DesktopFocus.boxOpen) {
                if (repeats == 0) StreamTest.open()
                return true
            }
            if (event.keyCode == KeyEvent.VK_G && !DesktopFocus.boxOpen) {
                if (repeats == 0) onGuide()
                return true
            }
        }
        val writes = event.keyChar != KeyEvent.CHAR_UNDEFINED
        val code = shortcuts[event.keyCode] ?: (android.view.KeyEvent.KEYBOARD_BASE + event.keyCode)
        if (repeats == 0) RemoteCommands.lastKey.value = code to event.keyCode
        // Letters and digits are for typing, so they can't be given a job.
        if (code in RemoteButtons.reserved || writes || event.isActionKey.not()) return false
        if (RemoteCommands.learning) {
            if (repeats == 0) RemoteCommands.captured.tryEmit(code)
            return true
        }
        val action = RemoteButtons.get(DesktopApplication).actionFor(code) ?: return false
        if (repeats == 0) RemoteCommands.actions.tryEmit(action)
        return true
    }

    private fun released(event: KeyEvent): Boolean {
        if (Platform.isWindows()) return finish(event)
        val target = event.component
        heldRelease = Timer(RELEASE_WAIT_MILLIS) {
            heldRelease = null
            if (!finish(event)) KeyboardFocusManager.getCurrentKeyboardFocusManager().redispatchEvent(target, event)
        }.apply { isRepeats = false; start() }
        return true
    }

    /** True when the release goes no further. */
    private fun finish(event: KeyEvent): Boolean {
        eventAt = System.nanoTime() / 1_000_000
        if (event.keyCode == down) {
            down = 0
            // Still readable by whoever handles this release; the next press starts from zero.
        }
        if (event.keyCode == taken) {
            taken = 0
            return true
        }
        if (event.keyCode == KeyEvent.VK_ESCAPE && swallowEscape) {
            swallowEscape = false
            return true
        }
        return false
    }

    private const val RELEASE_WAIT_MILLIS = 12
}
