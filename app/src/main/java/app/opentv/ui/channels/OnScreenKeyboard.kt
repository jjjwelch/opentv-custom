/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import app.opentv.ui.theme.cursorOutline
import app.opentv.ui.theme.aeroGloss
import app.opentv.ui.theme.glossy
import app.opentv.ui.theme.sciFiBrackets
import androidx.compose.ui.unit.Dp
import app.opentv.ui.theme.menuShape
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.TypedText
import app.opentv.ui.RemoteTextField

/**
 * A d-pad-navigable on-screen keyboard, shared by every screen that needs text entry on a TV.
 * Android TV's system text field punts to "type on your phone"; this keeps entry on the remote.
 *
 * Pass [value] (the text typed so far) and the keyboard steps aside for a plain text box when
 * the viewer has asked for the TV's own keyboard in settings — the way to other alphabets, lower
 * case and voice typing that these four rows cannot offer.
 */
@Composable
internal fun OnScreenKeyboard(
    onKey: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    value: String? = null,
    keySize: Dp = 48.dp,
    keyGap: Dp = 8.dp,
) {
    val context = LocalContext.current
    val useSystemKeyboard by remember { AppSettings.get(context) }.systemKeyboard.collectAsState()
    if (useSystemKeyboard && value != null) {
        val box = remember { FocusRequester() }
        RemoteTextField(
            value = value,
            // Callers only know key presses, so a new value is a clear followed by one long key.
            onValueChange = { typed ->
                onClear()
                if (typed.isNotEmpty()) onKey(typed)
            },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.kbd_system_hint)) },
            modifier = Modifier.width(keyboardWidth(keySize, keyGap)).focusRequester(box),
        )
        LaunchedEffect(Unit) { runCatching { box.requestFocus() } }
        return
    }

    val typeKey by rememberUpdatedState(onKey)
    val typeBackspace by rememberUpdatedState(onBackspace)
    LaunchedEffect(Unit) {
        TypedText.keys.collect { if (it == TypedText.BACKSPACE) typeBackspace() else typeKey(it) }
    }

    val keyRows = listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    val firstKey = remember { FocusRequester() }

    Column(verticalArrangement = Arrangement.spacedBy(keyGap)) {
        keyRows.forEachIndexed { rowIndex, line ->
            Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
                line.forEachIndexed { colIndex, ch ->
                    KeyCap(
                        label = ch.toString(),
                        size = keySize,
                        gap = keyGap,
                        focusRequester = if (rowIndex == 0 && colIndex == 0) firstKey else null,
                        onClick = { onKey(ch.toString()) },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(keyGap)) {
            KeyCap(label = stringResource(R.string.kbd_space), size = keySize, gap = keyGap, wide = 3, onClick = onSpace)
            // Paste the clipboard through the same onKey callback the letter keys use, so it lands
            // in whatever field this keyboard is driving. Empty clipboard just says so, no crash.
            KeyCap(
                label = stringResource(R.string.kbd_paste),
                size = keySize,
                gap = keyGap,
                wide = 2,
                onClick = {
                    val pasted = readClipboardText(context)
                    if (pasted != null) onKey(pasted)
                    else Toast.makeText(context, context.getString(R.string.kbd_clipboard_empty), Toast.LENGTH_SHORT).show()
                },
            )
            KeyCap(label = stringResource(R.string.kbd_del), size = keySize, gap = keyGap, icon = true, wide = 2, onClick = onBackspace)
            KeyCap(label = stringResource(R.string.kbd_clear), size = keySize, gap = keyGap, wide = 2, onClick = onClear)
        }
    }

    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }
}

/** Ten keys across. */
internal fun keyboardWidth(keySize: Dp, keyGap: Dp): Dp = keySize * 10 + keyGap * 9

@Composable
private fun KeyCap(
    label: String,
    size: Dp,
    gap: Dp,
    onClick: () -> Unit,
    wide: Int = 1,
    icon: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (focused) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .height(size)
            .width(size * wide + gap * (wide - 1))
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(menuShape(8.dp))
            .background(bg)
            .sciFiBrackets(arm = 8.dp)
            .glossy(aeroGloss, menuShape(8.dp))
            .then(
                if (focused) Modifier.border(2.dp, cursorOutline, menuShape(8.dp))
                else Modifier,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon) {
            Icon(Icons.Filled.Backspace, contentDescription = label, tint = fg)
        } else {
            Text(label, style = MaterialTheme.typography.titleMedium, color = fg, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Plain text currently on the system clipboard, trimmed — or null when there's nothing to paste.
 * Shared by this keyboard's Paste key and the provider form's paste buttons so both read the
 * clipboard the same way.
 */
internal fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    val text = clip.getItemAt(0)?.coerceToText(context)?.toString()
    return text?.trim()?.takeIf { it.isNotEmpty() }
}
