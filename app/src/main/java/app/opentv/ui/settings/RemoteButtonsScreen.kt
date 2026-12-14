/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.opentv.R
import app.opentv.core.RemoteAction
import app.opentv.core.RemoteButtons
import app.opentv.core.RemoteCommands
import app.opentv.ui.ScreenHeader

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

    Column(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                val action = listeningFor ?: return@onPreviewKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                if (code in RemoteButtons.reserved) {
                    // Back still cancels (BackHandler); the d-pad keeps working.
                    if (event.type == KeyEventType.KeyDown && code != android.view.KeyEvent.KEYCODE_BACK) message = reservedText
                    return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
                    buttons.assign(action, code)
                    listeningFor = null
                    message = null
                }
                true
            }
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
        message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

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
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (listening) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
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
