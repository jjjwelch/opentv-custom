/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import app.opentv.ui.RemoteTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import android.content.Context
import android.widget.Toast
import app.opentv.R
import app.opentv.core.AppSettings
import app.opentv.core.BufferPreset
import app.opentv.core.DecoderPreference
import app.opentv.core.SleepTimer
import app.opentv.core.findActivity
import app.opentv.data.work.SyncWorker
import app.opentv.ui.ScreenHeader
import app.opentv.ui.rememberReturnFocus

/**
 * Display & playback preferences: the app-behaviour settings, kept apart from the guide/data
 * settings so neither screen becomes a junk drawer. Everything here writes straight to
 * [AppSettings] and takes effect immediately.
 */
@Composable
fun AppSettingsScreen(
    onBack: () -> Unit,
    onOpenCategories: () -> Unit = {},
) {
    val context = LocalContext.current
    val settings = remember { AppSettings.get(context) }
    val returnFocus = rememberReturnFocus()
    val themeMode by settings.themeMode.collectAsState()
    val playlistMode by settings.playlistMode.collectAsState()
    val colorTheme by settings.colorTheme.collectAsState()
    val menuStyle by settings.menuStyle.collectAsState()
    val channelLayout by settings.channelLayout.collectAsState()
    val guideRows by settings.guideRows.collectAsState()
    val previewMode by settings.guidePreviewMode.collectAsState()
    val previewVideo by settings.guidePreviewVideo.collectAsState()
    val previewSound by settings.guidePreviewSound.collectAsState()
    val captions by settings.subtitlesEnabled.collectAsState()
    val systemKeyboard by settings.systemKeyboard.collectAsState()
    val decoder by settings.decoderPreference.collectAsState()
    val guideHistory by settings.guideHistory.collectAsState()
    val resumeLast by settings.resumeLastChannel.collectAsState()
    val externalDefault by settings.externalPlayerDefault.collectAsState()
    val invertChannelKeys by settings.invertChannelKeys.collectAsState()
    val language by settings.languageTag.collectAsState()
    val uiScale by settings.uiScale.collectAsState()
    var languageExpanded by remember { mutableStateOf(false) }
    val languageLabel = if (language.isBlank()) {
        stringResource(R.string.settings_language_system)
    } else {
        OpenTvLanguages.firstOrNull { it.first == language }?.second ?: language
    }

    // A refresh next to each content toggle kicks a full catalogue re-sync (which now honours the
    // toggles, so a type just switched on is fetched). Runs as background work so it isn't cut short
    // if you leave this screen; a quick Toast confirms it started.
    val refreshingMessage = stringResource(R.string.settings_content_refreshing)
    val onRefreshContent: () -> Unit = {
        SyncWorker.refreshNow(context)
        Toast.makeText(context, refreshingMessage, Toast.LENGTH_SHORT).show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 24.dp),
    ) {
        ScreenHeader(stringResource(R.string.settings_display_title)) {
            OutlinedButton(onClick = onBack) { Text(stringResource(R.string.common_done)) }
        }

        Spacer(Modifier.height(20.dp))

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_appearance)) {
            ThemeOption(stringResource(R.string.settings_theme_system), themeMode == AppSettings.ThemeMode.SYSTEM) {
                settings.setThemeMode(AppSettings.ThemeMode.SYSTEM)
            }
            ThemeOption(stringResource(R.string.settings_theme_dark), themeMode == AppSettings.ThemeMode.DARK) {
                settings.setThemeMode(AppSettings.ThemeMode.DARK)
            }
            ThemeOption(stringResource(R.string.settings_theme_light), themeMode == AppSettings.ThemeMode.LIGHT) {
                settings.setThemeMode(AppSettings.ThemeMode.LIGHT)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_theme_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.settings_menu_style_title), style = MaterialTheme.typography.titleMedium)
            ThemeOption(stringResource(R.string.settings_menu_style_frosted), menuStyle == AppSettings.MenuStyle.FROSTED) {
                settings.setMenuStyle(AppSettings.MenuStyle.FROSTED)
            }
            ThemeOption(stringResource(R.string.settings_menu_style_aero), menuStyle == AppSettings.MenuStyle.AERO) {
                settings.setMenuStyle(AppSettings.MenuStyle.AERO)
            }
            ThemeOption(stringResource(R.string.settings_menu_style_scifi), menuStyle == AppSettings.MenuStyle.SCIFI) {
                settings.setMenuStyle(AppSettings.MenuStyle.SCIFI)
            }
            ThemeOption(stringResource(R.string.settings_menu_style_clear), menuStyle == AppSettings.MenuStyle.CLEAR) {
                settings.setMenuStyle(AppSettings.MenuStyle.CLEAR)
            }
            ThemeOption(stringResource(R.string.settings_menu_style_solid), menuStyle == AppSettings.MenuStyle.SOLID) {
                settings.setMenuStyle(AppSettings.MenuStyle.SOLID)
            }
            if (menuStyle == AppSettings.MenuStyle.CLEAR) {
                val overlayTint by settings.overlayTint.collectAsState()
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.settings_overlay_tint_title), style = MaterialTheme.typography.titleMedium)
                listOf(
                    AppSettings.OverlayTint.LIGHT to R.string.settings_overlay_tint_light,
                    AppSettings.OverlayTint.MEDIUM to R.string.settings_overlay_tint_medium,
                    AppSettings.OverlayTint.DARK to R.string.settings_overlay_tint_dark,
                ).forEach { (tint, label) ->
                    ThemeOption(stringResource(label), overlayTint == tint) { settings.setOverlayTint(tint) }
                }
                Text(
                    stringResource(R.string.settings_overlay_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.settings_color_theme_title), style = MaterialTheme.typography.titleMedium)
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_blue), Color(0xFF7C93FF),
                colorTheme == AppSettings.ColorTheme.BLUE,
            ) { settings.setColorTheme(AppSettings.ColorTheme.BLUE) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_red), Color(0xFFF2777A),
                colorTheme == AppSettings.ColorTheme.RED,
            ) { settings.setColorTheme(AppSettings.ColorTheme.RED) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_yellow), Color(0xFFF5D547),
                colorTheme == AppSettings.ColorTheme.YELLOW,
            ) { settings.setColorTheme(AppSettings.ColorTheme.YELLOW) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_green), Color(0xFF6FD98A),
                colorTheme == AppSettings.ColorTheme.GREEN,
            ) { settings.setColorTheme(AppSettings.ColorTheme.GREEN) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_orange), Color(0xFFFFA45C),
                colorTheme == AppSettings.ColorTheme.ORANGE,
            ) { settings.setColorTheme(AppSettings.ColorTheme.ORANGE) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_purple), Color(0xFFC7A2FF),
                colorTheme == AppSettings.ColorTheme.PURPLE,
            ) { settings.setColorTheme(AppSettings.ColorTheme.PURPLE) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_forest), Color(0xFF5F9870),
                colorTheme == AppSettings.ColorTheme.FOREST,
            ) { settings.setColorTheme(AppSettings.ColorTheme.FOREST) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_amber), Color(0xFFC39134),
                colorTheme == AppSettings.ColorTheme.AMBER,
            ) { settings.setColorTheme(AppSettings.ColorTheme.AMBER) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_rose), Color(0xFFB96873),
                colorTheme == AppSettings.ColorTheme.ROSE,
            ) { settings.setColorTheme(AppSettings.ColorTheme.ROSE) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_teal), Color(0xFF89E6DD),
                colorTheme == AppSettings.ColorTheme.TEAL,
            ) { settings.setColorTheme(AppSettings.ColorTheme.TEAL) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_cyan), Color(0xFF82DBED),
                colorTheme == AppSettings.ColorTheme.CYAN,
            ) { settings.setColorTheme(AppSettings.ColorTheme.CYAN) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_sky), Color(0xFF7EC1F1),
                colorTheme == AppSettings.ColorTheme.SKY,
            ) { settings.setColorTheme(AppSettings.ColorTheme.SKY) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_indigo), Color(0xFF8D94E2),
                colorTheme == AppSettings.ColorTheme.INDIGO,
            ) { settings.setColorTheme(AppSettings.ColorTheme.INDIGO) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_lavender), Color(0xFFAD90DF),
                colorTheme == AppSettings.ColorTheme.LAVENDER,
            ) { settings.setColorTheme(AppSettings.ColorTheme.LAVENDER) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_magenta), Color(0xFFE689E6),
                colorTheme == AppSettings.ColorTheme.MAGENTA,
            ) { settings.setColorTheme(AppSettings.ColorTheme.MAGENTA) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_pink), Color(0xFFED82B8),
                colorTheme == AppSettings.ColorTheme.PINK,
            ) { settings.setColorTheme(AppSettings.ColorTheme.PINK) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_coral), Color(0xFFF18E7E),
                colorTheme == AppSettings.ColorTheme.CORAL,
            ) { settings.setColorTheme(AppSettings.ColorTheme.CORAL) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_crimson), Color(0xFFEA8696),
                colorTheme == AppSettings.ColorTheme.CRIMSON,
            ) { settings.setColorTheme(AppSettings.ColorTheme.CRIMSON) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_gold), Color(0xFFF1D27E),
                colorTheme == AppSettings.ColorTheme.GOLD,
            ) { settings.setColorTheme(AppSettings.ColorTheme.GOLD) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_lime), Color(0xFFC4E689),
                colorTheme == AppSettings.ColorTheme.LIME,
            ) { settings.setColorTheme(AppSettings.ColorTheme.LIME) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_mint), Color(0xFF90DFB8),
                colorTheme == AppSettings.ColorTheme.MINT,
            ) { settings.setColorTheme(AppSettings.ColorTheme.MINT) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_brown), Color(0xFFD3B49C),
                colorTheme == AppSettings.ColorTheme.BROWN,
            ) { settings.setColorTheme(AppSettings.ColorTheme.BROWN) }
            ColorThemeOption(
                stringResource(R.string.settings_color_theme_slate), Color(0xFFABB5C4),
                colorTheme == AppSettings.ColorTheme.SLATE,
            ) { settings.setColorTheme(AppSettings.ColorTheme.SLATE) }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.settings_ui_size_title), style = MaterialTheme.typography.titleMedium)
            ThemeOption(stringResource(R.string.settings_ui_size_small), uiScale == AppSettings.UiScale.SMALL) {
                settings.setUiScale(AppSettings.UiScale.SMALL)
            }
            ThemeOption(stringResource(R.string.settings_ui_size_compact), uiScale == AppSettings.UiScale.COMPACT) {
                settings.setUiScale(AppSettings.UiScale.COMPACT)
            }
            ThemeOption(stringResource(R.string.settings_ui_size_recommended), uiScale == AppSettings.UiScale.RECOMMENDED) {
                settings.setUiScale(AppSettings.UiScale.RECOMMENDED)
            }
            ThemeOption(stringResource(R.string.settings_ui_size_large), uiScale == AppSettings.UiScale.LARGE) {
                settings.setUiScale(AppSettings.UiScale.LARGE)
            }
            Text(
                stringResource(R.string.settings_ui_size_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_section_typing)) {
            ToggleRow(
                title = stringResource(R.string.settings_system_keyboard),
                subtitle = stringResource(R.string.settings_system_keyboard_desc),
                checked = systemKeyboard,
                onToggle = settings::setSystemKeyboard,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_section_content)) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { returnFocus.opening("categories"); onOpenCategories() },
                modifier = returnFocus.item("categories").fillMaxWidth().widthIn(max = 720.dp),
            ) {
                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.settings_manage_categories_button))
            }
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_section_language)) {
            Box(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                OutlinedButton(
                    onClick = { languageExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(languageLabel, Modifier.weight(1f))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = languageExpanded,
                    onDismissRequest = { languageExpanded = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings_language_system)) },
                        onClick = {
                            languageExpanded = false
                            changeLanguage(context, settings, "")
                        },
                    )
                    // Keep each language in its own endonym, as users expect.
                    OpenTvLanguages.forEach { (tag, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                languageExpanded = false
                                changeLanguage(context, settings, tag)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_language_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_section_guide)) {
            Text(
                stringResource(R.string.settings_playlist_mode_title),
                style = MaterialTheme.typography.titleMedium,
            )
            ThemeOption(
                stringResource(R.string.settings_playlist_mode_original),
                playlistMode == AppSettings.PlaylistMode.ORIGINAL,
            ) { settings.setPlaylistMode(AppSettings.PlaylistMode.ORIGINAL) }
            ThemeOption(
                stringResource(R.string.settings_playlist_mode_merged),
                playlistMode == AppSettings.PlaylistMode.MERGED,
            ) { settings.setPlaylistMode(AppSettings.PlaylistMode.MERGED) }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_playlist_mode_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.settings_channel_layout_title),
                style = MaterialTheme.typography.titleMedium,
            )
            ThemeOption(
                stringResource(R.string.settings_channel_layout_grid),
                channelLayout == AppSettings.ChannelLayout.GRID,
            ) { settings.setChannelLayout(AppSettings.ChannelLayout.GRID) }
            ThemeOption(
                stringResource(R.string.settings_channel_layout_list),
                channelLayout == AppSettings.ChannelLayout.LIST,
            ) { settings.setChannelLayout(AppSettings.ChannelLayout.LIST) }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_guide_rows_title),
                style = MaterialTheme.typography.titleMedium,
            )
            for (n in settings.guideRowChoices) {
                ThemeOption(
                    stringResource(R.string.settings_guide_rows_option, n),
                    guideRows == n,
                ) { settings.setGuideRows(n) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_preview_channel_title),
                style = MaterialTheme.typography.titleMedium,
            )
            ThemeOption(
                stringResource(R.string.settings_preview_channel_current),
                previewMode == AppSettings.GuidePreviewMode.CURRENT_CHANNEL,
            ) { settings.setGuidePreviewMode(AppSettings.GuidePreviewMode.CURRENT_CHANNEL) }
            ThemeOption(
                stringResource(R.string.settings_preview_channel_highlighted),
                previewMode == AppSettings.GuidePreviewMode.HIGHLIGHTED_CHANNEL,
            ) { settings.setGuidePreviewMode(AppSettings.GuidePreviewMode.HIGHLIGHTED_CHANNEL) }
            Text(
                stringResource(R.string.settings_preview_channel_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = stringResource(R.string.settings_live_preview_title),
                subtitle = stringResource(R.string.settings_live_preview_subtitle),
                checked = previewVideo,
                onToggle = settings::setGuidePreviewVideo,
            )
            ToggleRow(
                title = stringResource(R.string.settings_preview_sound_title),
                subtitle = stringResource(R.string.settings_preview_sound_subtitle),
                checked = previewSound,
                onToggle = settings::setGuidePreviewSound,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_guide_history_title),
                style = MaterialTheme.typography.titleMedium,
            )
            AppSettings.GuideHistory.entries.forEach { option ->
                ThemeOption(
                    stringResource(
                        when (option) {
                            AppSettings.GuideHistory.ONE_DAY -> R.string.settings_guide_history_one
                            AppSettings.GuideHistory.THREE_DAYS -> R.string.settings_guide_history_three
                            AppSettings.GuideHistory.SEVEN_DAYS -> R.string.settings_guide_history_seven
                        },
                    ),
                    guideHistory == option,
                ) { settings.setGuideHistory(option) }
            }
            Text(
                stringResource(R.string.settings_guide_history_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        SettingsSection(stringResource(R.string.settings_section_playback)) {
            ToggleRow(
                title = stringResource(R.string.settings_subtitles_title),
                subtitle = stringResource(R.string.settings_subtitles_subtitle),
                checked = captions,
                onToggle = settings::setSubtitlesEnabled,
            )
            ToggleRow(
                title = stringResource(R.string.settings_resume_title),
                subtitle = stringResource(R.string.settings_resume_subtitle),
                checked = resumeLast,
                onToggle = settings::setResumeLastChannel,
            )
            ToggleRow(
                title = stringResource(R.string.settings_external_player_title),
                subtitle = stringResource(R.string.settings_external_player_subtitle),
                checked = externalDefault,
                onToggle = settings::setExternalPlayerDefault,
            )
            ToggleRow(
                title = stringResource(R.string.settings_invert_channel_keys_title),
                subtitle = stringResource(R.string.settings_invert_channel_keys_subtitle),
                checked = invertChannelKeys,
                onToggle = settings::setInvertChannelKeys,
            )
            Spacer(Modifier.height(8.dp))
            BufferPresetSection(settings)
            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = stringResource(R.string.settings_decoder_title),
                subtitle = stringResource(R.string.settings_decoder_subtitle),
                checked = decoder == DecoderPreference.SOFTWARE_FIRST,
                onToggle = { enabled ->
                    settings.setDecoderPreference(
                        if (enabled) DecoderPreference.SOFTWARE_FIRST else DecoderPreference.AUTO,
                    )
                },
            )
        }

        Spacer(Modifier.height(16.dp))

        TmdbKeySection(settings)

        Spacer(Modifier.height(16.dp))

        SleepTimerSection()
    }
}

/**
 * How much video the player keeps buffered.
 *
 * A radio list rather than a slider: the useful answers are a handful of shapes, not a
 * number, and a number would invite a setting nobody can reason about ("47 seconds" is
 * not a decision anybody makes).
 */
@Composable
private fun BufferPresetSection(settings: AppSettings) {
    val preset by settings.bufferPreset.collectAsState()

    Text(
        stringResource(R.string.settings_buffer_title),
        style = MaterialTheme.typography.titleMedium,
    )
    BufferPreset.entries.forEach { option ->
        val label = when (option) {
            BufferPreset.DEFAULT -> R.string.settings_buffer_default
            BufferPreset.SMALL -> R.string.settings_buffer_small
            BufferPreset.MEDIUM -> R.string.settings_buffer_medium
            BufferPreset.LARGE -> R.string.settings_buffer_large
            BufferPreset.EXTRA_LARGE -> R.string.settings_buffer_extra_large
        }
        Row(
            Modifier
                .fillMaxWidth()
                .selectable(
                    selected = preset == option,
                    role = Role.RadioButton,
                    onClick = { settings.setBufferPreset(option) },
                )
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = preset == option, onClick = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
        }
    }
    Text(
        stringResource(R.string.settings_buffer_note),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Optional TMDB back-fill. The user pastes their own free key; it is stored on-device in
 * [AppSettings] and used to fill posters/backdrops/synopsis/cast a provider left blank. Empty by
 * default, so the feature is off until opted into.
 */
@Composable
private fun TmdbKeySection(settings: AppSettings) {
    val context = LocalContext.current
    val savedKey by settings.tmdbApiKey.collectAsState()
    var field by remember(savedKey) { mutableStateOf(savedKey) }
    val savedMessage = stringResource(R.string.settings_tmdb_saved)

    SettingsSection(stringResource(R.string.settings_section_metadata)) {
        Text(
            stringResource(R.string.settings_tmdb_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        RemoteTextField(
            value = field,
            onValueChange = { field = it.trim() },
            singleLine = true,
            label = { Text(stringResource(R.string.settings_tmdb_key_label)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                settings.setTmdbApiKey(field)
                Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
            }) { Text(stringResource(R.string.settings_tmdb_save)) }
            if (savedKey.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.settings_tmdb_active),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * The UI languages IPTV ships translations for, each labelled with its own endonym. The tag is
 * both the stored language tag and the resource qualifier (values-<tag>), so adding a language is
 * just a new `values-xx/strings.xml` plus a line here.
 */
private val OpenTvLanguages: List<Pair<String, String>> = listOf(
    "en" to "English",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "it" to "Italiano",
    "pt" to "Português",
    "nl" to "Nederlands",
    "pl" to "Polski",
    "ru" to "Русский",
    "tr" to "Türkçe",
    "ar" to "العربية",
    "zh" to "中文",
    "ja" to "日本語",
    "ko" to "한국어",
    "hi" to "हिन्दी",
    "sv" to "Svenska",
    "da" to "Dansk",
    "fi" to "Suomi",
    "nb" to "Norsk",
    "cs" to "Čeština",
    "el" to "Ελληνικά",
    "ro" to "Română",
    "hu" to "Magyar",
    "uk" to "Українська",
    "id" to "Bahasa Indonesia",
    "th" to "ไทย",
    "vi" to "Tiếng Việt",
    "bg" to "Български",
    "sk" to "Slovenčina",
    "hr" to "Hrvatski",
    "fa" to "فارسی",
)

/** Persist the chosen language and recreate the activity so the whole UI reloads translated. */
private fun changeLanguage(context: Context, settings: AppSettings, tag: String) {
    if (settings.languageTag.value == tag) return
    settings.setLanguageTag(tag)
    context.findActivity()?.recreate()
}

@Composable
private fun SleepTimerSection() {
    val deadline by SleepTimer.deadline.collectAsState()
    val remaining = deadline?.let {
        val left = it - System.currentTimeMillis()
        if (left <= 0L) 0 else ((left + 59_999L) / 60_000L).toInt()
    }

    Text(
        stringResource(R.string.settings_sleep_timer),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(8.dp))
    Card {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                if (remaining == null) stringResource(R.string.settings_sleep_off_desc)
                else stringResource(R.string.settings_sleep_on_desc, remaining),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            SleepOption(stringResource(R.string.settings_sleep_off), selected = remaining == null) { SleepTimer.clear() }
            SleepTimer.presets.forEach { mins ->
                SleepOption(stringResource(R.string.settings_sleep_minutes, mins), selected = false) { SleepTimer.armMinutes(mins) }
            }
        }
    }
}

@Composable
private fun SleepOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(8.dp))
    Card {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

@Composable
private fun ThemeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ColorThemeOption(label: String, swatch: Color, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(swatch),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).widthIn(max = 640.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

/**
 * A [ToggleRow] with a refresh button in front of the switch: toggle the content type on/off, or
 * tap refresh to re-sync it now. Only the label column toggles on tap, so the refresh button and
 * switch stay independently focusable for d-pad users.
 */
@Composable
private fun ContentToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    onRefresh: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .clickable { onToggle(!checked) },
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onRefresh) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = stringResource(R.string.settings_content_refresh),
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
