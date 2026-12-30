/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

import app.opentv.ui.theme.menuShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.RemoteAction
import app.opentv.core.RemoteButtons
import app.opentv.core.RemoteCommands
import app.opentv.ui.ScreenHeader
import kotlinx.coroutines.flow.first

/**
 * Settings → Remote buttons: which remote button opens the guide, Categories, Search, Refresh and
 * Settings. Select a job, then press the button you want for it.
 */
@Composable
fun RemoteButtonsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val buttons = remember { RemoteButtons.get(context) }
    val assigned by buttons.assignments.collectAsState()
    // The job waiting for a button press, if any.
    var listeningFor by remember { mutableStateOf<RemoteAction?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val reservedText = stringResource(R.string.remote_reserved)

    DisposableEffect(listeningFor) {
        RemoteCommands.learning = listeningFor != null
        onDispose { RemoteCommands.learning = false }
    }
    BackHandler(enabled = listeningFor != null) { listeningFor = null }

    // The button pressed while waiting comes from the activity, so nothing on screen can swallow it.
    LaunchedEffect(listeningFor) {
        val action = listeningFor ?: return@LaunchedEffect
        val code = RemoteCommands.captured.first()
        buttons.assign(action, code)
        listeningFor = null
        message = null
    }
    val lastKey by RemoteCommands.lastKey.collectAsState()
    // A movement button pressed while waiting: say why it was not taken.
    LaunchedEffect(lastKey) {
        val code = lastKey?.first ?: return@LaunchedEffect
        if (listeningFor != null && code in RemoteButtons.reserved && code !in MOVE_KEYS) message = reservedText
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(stringResource(R.string.settings_remote_title)) {
            OutlinedButton(onClick = { buttons.resetToDefaults(); listeningFor = null }) {
                Text(stringResource(R.string.remote_reset))
            }
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.common_done)) }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.remote_desc),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        RemoteAction.entries.forEach { action ->
            val code = assigned[action] ?: RemoteButtons.NONE
            ActionRow(
                label = stringResource(action.labelRes()),
                button = if (listeningFor == action) stringResource(R.string.remote_press_now) else RemoteButtons.nameOf(code),
                pill = RemoteButtons.colorOf(code),
                listening = listeningFor == action,
                onClick = { listeningFor = if (listeningFor == action) null else action; message = null },
                onClear = if (code != RemoteButtons.NONE) ({ buttons.clear(action) }) else null,
            )
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(
                R.string.remote_last_button,
                lastKey?.let { (code, scan) -> "${RemoteButtons.nameOf(code)} (key $code, scan $scan)" }
                    ?: stringResource(R.string.remote_last_none),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Buttons that move around the screen; pressing them while waiting is not a mistake. */
private val MOVE_KEYS = setOf(
    android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN,
    android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER, android.view.KeyEvent.KEYCODE_BACK,
)

private fun RemoteAction.labelRes(): Int = when (this) {
    RemoteAction.GUIDE -> R.string.remote_action_guide
    RemoteAction.CATEGORIES -> R.string.remote_action_categories
    RemoteAction.SEARCH -> R.string.remote_action_search
    RemoteAction.REFRESH -> R.string.remote_action_refresh
    RemoteAction.SETTINGS -> R.string.remote_action_settings
}

@Composable
private fun ActionRow(
    label: String,
    button: String,
    pill: Color?,
    listening: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(menuShape(12.dp))
            .background(
                if (listening) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = menuShape(12.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(width = 30.dp, height = 12.dp)
                    .then(
                        if (pill != null) Modifier.clip(RoundedCornerShape(6.dp)).background(pill) else Modifier,
                    ),
            )
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                button,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (onClear != null) {
            TextButton(onClick = onClear, modifier = Modifier.padding(end = 8.dp)) {
                Text(stringResource(R.string.remote_clear))
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}
