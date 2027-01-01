/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.channels

import androidx.compose.ui.text.style.TextAlign
import app.opentv.ui.theme.sciFiBrackets
import app.opentv.ui.theme.isClearOverlay
import app.opentv.ui.theme.glossy
import app.opentv.ui.theme.cursorOutline
import app.opentv.ui.theme.aeroGloss
import app.opentv.ui.settings.HubTextButton
import app.opentv.ui.SettingsLiveVideo
import app.opentv.ui.ScreenHeader
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Search
import app.opentv.ui.theme.menuShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.IconButton
import android.widget.Toast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import app.opentv.ui.RemoteTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import app.opentv.core.ServiceLocator
import app.opentv.player.ExternalPlayer
import kotlinx.coroutines.launch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.opentv.R
import app.opentv.core.DeepLinks
import app.opentv.data.model.Channel
import app.opentv.data.model.shownName
import app.opentv.data.parser.displayTitle
import app.opentv.ui.ChannelsViewModel
import coil.compose.AsyncImage

/**
 * Channel search with an on-screen keyboard.
 *
 * Android TV's default text field punts to "type on your phone", which is useless if your phone
 * isn't to hand. This screen draws its own d-pad keyboard so search works with the remote alone,
 * and shows matching channels live as you type. The channel you were watching keeps playing: in a
 * window above the keyboard, or behind the whole screen in the clear overlay style.
 */
@Composable
fun SearchScreen(
    onPlayChannel: (Channel) -> Unit,
    onBack: () -> Unit,
    initialQuery: String = "",
    viewModel: ChannelsViewModel = viewModel(),
) {
    // Starts with whatever a deep link (opentv://search?q=…) asked for; empty otherwise. Kept while a
    // result is being watched, so Back returns to the same search.
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val externalDefault by remember { ServiceLocator.get(context).settings.externalPlayerDefault }.collectAsState()
    val channelResults by viewModel.searchResults.collectAsState()
    val anyResults = channelResults.isNotEmpty()

    LaunchedEffect(query) {
        viewModel.setSearchQuery(query)
    }
    BackHandler { onBack() }

    val results: @Composable () -> Unit = {
        when {
            query.isBlank() -> Hint(stringResource(R.string.search_start_hint))
            query.trim().length < 2 -> Hint(stringResource(R.string.common_keep_typing))
            !anyResults -> Hint(stringResource(R.string.search_no_results, query))
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (channelResults.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.common_channels)) }
                    items(channelResults, key = { "c${it.key}" }) { row ->
                        val toggleFavourite = {
                            val adding = !row.primary.favourite
                            viewModel.toggleFavourite(row)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (adding) R.string.guide_favourite_added else R.string.guide_favourite_removed,
                                    row.shownName,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        SearchResultRow(
                            row = row,
                            onClick = {
                                // The "external player" setting applies here too.
                                if (externalDefault) {
                                    ServiceLocator.get(context).livePlaybackSession.stop()
                                    scope.launch { ExternalPlayer.play(context, row.primary, chooser = false) }
                                } else {
                                    onPlayChannel(row.primary)
                                }
                            },
                            onToggleFavourite = toggleFavourite,
                        )
                    }
                }
            }
        }
    }

    LiveSearchLayout(
        title = stringResource(R.string.nav_search),
        query = query,
        onQueryChange = { query = it },
        closeLabel = stringResource(R.string.common_done),
        onClose = onBack,
        results = results,
    )
}

/**
 * Finding something with the remote while the channel keeps playing: the keyboard, what has been
 * typed, and [results] beside them. Shared by Search and the diagnostics channel picker.
 */
@Composable
internal fun LiveSearchLayout(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    closeLabel: String,
    onClose: () -> Unit,
    results: @Composable () -> Unit,
) {
    // The system keyboard sends a clear and the new text in one go, before this is drawn again.
    var typed by remember { mutableStateOf(query) }
    LaunchedEffect(query) { typed = query }
    fun change(to: String) {
        typed = to
        onQueryChange(to)
    }
    val keyboard: @Composable (Dp) -> Unit = { keySize ->
        OnScreenKeyboard(
            onKey = { if (typed.length < 40) change(typed + it) },
            onSpace = { if (typed.length < 40) change(typed + " ") },
            onBackspace = { change(typed.dropLast(1)) },
            onClear = { change("") },
            value = query,
            keySize = keySize,
            keyGap = KEY_GAP,
        )
    }

    if (isClearOverlay) {
        // Drawn over the full-size picture, like the guide: one slim bar, then keyboard and results.
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
            ScreenHeader(title, icon = Icons.Filled.Search) {
                HubTextButton(closeLabel, onClose)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(keyboardWidth(CLEAR_KEY, KEY_GAP))) {
                    SearchField(query)
                    Spacer(Modifier.height(12.dp))
                    keyboard(CLEAR_KEY)
                }
                Spacer(Modifier.width(24.dp))
                Box(Modifier.weight(1f).fillMaxSize()) { results() }
            }
        }
        return
    }

    // The live window with the keyboard under it; what you've typed and the matches have the rest
    // of the screen, top to bottom.
    Row(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp)) {
        Column(Modifier.width(keyboardWidth(KEY, KEY_GAP))) {
            Row(Modifier.fillMaxWidth()) {
                SettingsLiveVideo()
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp).size(32.dp),
                    )
                    Text(
                        title,
                        style = if (title.length > 8) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(16.dp))
                    HubTextButton(closeLabel, onClose)
                }
            }
            Spacer(Modifier.height(14.dp))
            keyboard(KEY)
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f).fillMaxSize()) {
            SearchField(query)
            Spacer(Modifier.height(12.dp))
            results()
        }
    }
}

private val KEY_GAP = 6.dp
private val KEY = 40.dp
private val CLEAR_KEY = 44.dp

/** What has been typed so far. The keyboard does the typing; this only shows it. */
@Composable
private fun SearchField(query: String) {
    val shape = menuShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            // The end of a long search is the part being typed.
            when {
                query.isEmpty() -> stringResource(R.string.search_type_name)
                query.length > 30 -> "…" + query.takeLast(28)
                else -> query
            },
            style = MaterialTheme.typography.titleLarge,
            color = if (query.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

/**
 * A channel in the results. OK plays it; a long press, or Right to the star and OK, adds it to
 * favourites or takes it off, without leaving the search. (#60)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultRow(row: ChannelsViewModel.Row, onClick: () -> Unit, onToggleFavourite: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
    Row(
        Modifier
            .weight(1f)
            .onFocusChanged { focused = it.isFocused }
            .clip(menuShape(10.dp))
            .background(if (focused) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .sciFiBrackets()
            .glossy(aeroGloss, menuShape(10.dp))
            .then(
                if (focused) Modifier.border(2.dp, cursorOutline, menuShape(10.dp))
                else Modifier,
            )
            .combinedClickable(onClick = onClick, onLongClick = onToggleFavourite)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = row.primary.logoUrl,
            contentDescription = null,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.shownName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Search doesn't look the guide up, so there is no program to name here.
            row.primary.number?.let { number ->
                Text(
                    stringResource(R.string.search_channel_number, number),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
    Spacer(Modifier.width(6.dp))
    IconButton(onClick = onToggleFavourite) {
        Icon(
            if (row.primary.favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
            contentDescription = stringResource(R.string.common_favourite),
            tint = if (row.primary.favourite) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}
