/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.opentv.core.ServiceLocator
import app.opentv.ui.MainScreen
import app.opentv.ui.SourcesViewModel
import app.opentv.ui.channels.ChannelManagerScreen
import app.opentv.ui.channels.SearchScreen
import app.opentv.ui.onboarding.AddSourceScreen
import app.opentv.ui.player.PlayerScreen
import app.opentv.ui.settings.AboutScreen
import app.opentv.ui.settings.AppSettingsScreen
import app.opentv.ui.settings.CategorySettingsScreen
import app.opentv.ui.settings.DiagnosticsScreen
import app.opentv.ui.settings.EpgSettingsScreen
import app.opentv.ui.settings.ParentalControlsScreen
import app.opentv.ui.settings.ProvidersScreen
import app.opentv.ui.settings.SettingsHubScreen
import app.opentv.ui.settings.WebManagerScreen
import app.opentv.ui.vod.VodPlayerScreen
import app.opentv.update.UpdateGate
import app.opentv.BuildConfig

/** How long Navigation takes to fade one screen into the next. */
private const val SCREEN_FADE_MILLIS = 700L

object Routes {
    const val HOME = "home"
    const val ADD_SOURCE = "add-source"
    const val PLAYER = "player/{channelId}"
    // The optional text is what a deep link (opentv://search?q=…) asked to search for.
    const val SEARCH = "search?q={q}"
    const val EPG_SETTINGS = "epg-settings"
    const val APP_SETTINGS = "app-settings"
    const val REMOTE_BUTTONS = "remote-buttons"
    const val SETTINGS_HUB = "settings"
    const val PROVIDERS = "providers"
    const val CHANNELS = "channels"
    const val CATEGORIES = "categories"
    const val WEB_MANAGER = "web-manager"
    const val PARENTAL = "parental"
    const val ABOUT = "about"
    const val DIAGNOSTICS = "diagnostics"
    const val OPTIMISE = "optimise"
    const val EDIT_SOURCE = "edit-source/{sourceId}"

    // Catch-up plays carry the stream inline: a past programme is a one-off URL, not a stored id
    // the player can look up the way a channel is.
    const val VOD_PLAYER = "vod?key={key}&url={url}&title={title}&ua={ua}"

    /** Besides the guide and the provider pages, the screens the clear overlay style draws over the live picture. */
    val overVideo = setOf(
        SEARCH, SETTINGS_HUB, PROVIDERS, EPG_SETTINGS, CHANNELS, CATEGORIES, WEB_MANAGER,
        APP_SETTINGS, REMOTE_BUTTONS, PARENTAL, DIAGNOSTICS, OPTIMISE, ABOUT,
    )

    fun player(channelId: Long) = "player/$channelId"
    fun search(query: String = "") = "search?q=${java.net.URLEncoder.encode(query, "UTF-8")}"
    fun editSource(sourceId: Long) = "edit-source/$sourceId"
    fun vodPlayer(key: String, url: String, title: String, ua: String): String {
        fun e(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
        return "vod?key=${e(key)}&url=${e(url)}&title=${e(title)}&ua=${e(ua)}"
    }
}

/** The app's screens and how they lead to one another. Shared with the desktop app. */
@Composable
fun OpenTvRoot(navController: NavHostController = rememberNavController()) {
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val sourcesViewModel: SourcesViewModel = viewModel()
    val sourcesUi by sourcesViewModel.ui.collectAsState()

    // Until the saved sources have loaded from the database, we cannot tell a first run from a
    // returning user — and guessing "first run" drops a returning user on the setup screen and
    // asks for their provider again. NavHost locks in its start destination on first
    // composition, so wait for that first load before building it.
    if (!sourcesUi.loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // First run goes straight to setup — an empty channel list with no explanation is the
    // worst possible first impression.
    val start = if (sourcesUi.sources.isEmpty()) Routes.ADD_SOURCE else Routes.HOME

    // Boot to last channel: if enabled and we have one, jump straight into the player on launch.
    // Runs once; backing out returns to the guide and doesn't re-trigger.
    //
    // The player's "Turn off" button leaves a one-shot bookmark behind: the television was
    // switched off on a channel, so switching it on again should find that channel — the way
    // a set-top box does, rather than dropping the viewer on the guide.
    val bootContext = androidx.compose.ui.platform.LocalContext.current
    val bootSettings = remember { ServiceLocator.get(bootContext).settings }
    val rebuilding = remember {
        app.opentv.core.AppReopen.rebuilding.also { app.opentv.core.AppReopen.rebuilding = false }
    }
    // Black over the guide while the last channel opens, so the guide doesn't flash up first.
    var openingLast by remember {
        mutableStateOf(
            !rebuilding && start == Routes.HOME && bootSettings.lastChannelId != 0L &&
                app.opentv.core.PlayRequests.channelId.value == null &&
                app.opentv.core.SearchRequests.query.value == null &&
                (bootSettings.resumeLastChannel.value || bootSettings.resumeOnNextLaunch),
        )
    }
    /** Puts the last watched channel on full screen, with the guide behind it for Back. */
    suspend fun openLastChannel() {
        try {
            val graph = ServiceLocator.get(bootContext)
            val id = bootSettings.lastChannelId
            // Removed from the playlist since: the guide is the right place to be.
            if (id == 0L || graph.catalogRepository.channel(id) == null) return
            graph.livePlaybackSession.prepareHandoff(app.opentv.player.LivePlaybackSession.Surface.PLAYER)
            navController.navigate(Routes.player(id)) { popUpTo(Routes.HOME) }
            kotlinx.coroutines.delay(SCREEN_FADE_MILLIS)
        } finally {
            openingLast = false
        }
    }
    LaunchedEffect(start) {
        if (openingLast) openLastChannel()
        // The bookmark is for this one launch; the standing preference is the user's own.
        if (start == Routes.HOME && bootSettings.resumeOnNextLaunch) bootSettings.resumeOnNextLaunch = false
    }
    // Opened again after Home, another app or the TV sleeping: the app was still in memory, on
    // whatever screen it was left on, with its video stopped.
    LaunchedEffect(start) {
        app.opentv.core.AppReopen.reopened.collect { openedOtherApp ->
            if (start != Routes.HOME) return@collect
            when (navController.currentBackStackEntry?.destination?.route) {
                Routes.PLAYER -> openLastChannel() // start the stopped stream again
                // Someone part-way through typing a provider in, or a recording, is left alone.
                Routes.ADD_SOURCE, Routes.EDIT_SOURCE, Routes.VOD_PLAYER -> Unit
                else -> if (!openedOtherApp && bootSettings.resumeLastChannel.value && bootSettings.lastChannelId != 0L) {
                    openingLast = true
                    openLastChannel()
                }
            }
        }
    }

    // A tapped reminder notification asks for a specific channel. Consume it so it fires once and
    // never re-triggers on a later launch.
    val playRequest by app.opentv.core.PlayRequests.channelId.collectAsState()
    LaunchedEffect(playRequest) {
        val id = playRequest
        if (id != null && id != 0L) {
            app.opentv.core.PlayRequests.consume()
            navController.navigate(Routes.player(id))
        }
    }

    // A search deep link: open Search with the text typed in. Replaces a Search screen that is
    // already open (a second voice query) instead of stacking another on top. Skipped during
    // first-run setup — there is nothing to search until a provider has been added.
    val searchRequest by app.opentv.core.SearchRequests.query.collectAsState()
    LaunchedEffect(searchRequest) {
        val text = searchRequest ?: return@LaunchedEffect
        app.opentv.core.SearchRequests.consume()
        if (start != Routes.HOME) return@LaunchedEffect
        runCatching {
            navController.navigate(Routes.search(text)) {
                popUpTo(Routes.SEARCH) { inclusive = true }
            }
        }
    }

    // The remote's shortcut buttons, heard by the activity (see dispatchKeyEvent).
    val graph = remember { ServiceLocator.get(bootContext) }
    LaunchedEffect(start) {
        app.opentv.core.RemoteCommands.actions.collect { action ->
            // During first-run setup there is no guide to go to yet.
            if (start != Routes.HOME) return@collect
            val route = navController.currentBackStackEntry?.destination?.route
            fun goToGuide() {
                if (route == Routes.HOME) return
                graph.livePlaybackSession.prepareHandoff(app.opentv.player.LivePlaybackSession.Surface.GUIDE)
                if (!navController.popBackStack(Routes.HOME, inclusive = false)) navController.navigate(Routes.HOME)
            }
            when (action) {
                app.opentv.core.RemoteAction.GUIDE -> goToGuide()
                app.opentv.core.RemoteAction.CATEGORIES -> {
                    goToGuide()
                    app.opentv.core.RemoteCommands.openCategories.value = true
                }
                app.opentv.core.RemoteAction.SEARCH -> {
                    graph.livePlaybackSession.prepareHandoff(app.opentv.player.LivePlaybackSession.Surface.SETTINGS)
                    navController.navigate(Routes.search()) {
                        popUpTo(Routes.SEARCH) { inclusive = true }
                    }
                }
                app.opentv.core.RemoteAction.REFRESH -> sourcesViewModel.refreshAll()
                app.opentv.core.RemoteAction.SETTINGS -> if (route != Routes.SETTINGS_HUB) {
                    graph.livePlaybackSession.prepareHandoff(app.opentv.player.LivePlaybackSession.Surface.SETTINGS)
                    navController.navigate(Routes.SETTINGS_HUB) { launchSingleTop = true }
                }
            }
        }
    }

    val route = currentBackStackEntry?.destination?.route
    // False all through first-run setup, when there is no channel to show yet.
    var guideSeen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(route) { if (route == Routes.HOME) guideSeen = true }
    val guideVideo by graph.settings.guidePreviewVideo.collectAsState()
    Box(Modifier.fillMaxSize()) {
      val overVideo = when (route) {
          Routes.HOME -> guideVideo
          // Not during first-run setup, when there is nothing to play yet.
          Routes.ADD_SOURCE, Routes.EDIT_SOURCE -> guideSeen
          else -> route in Routes.overVideo
      }
      if (app.opentv.ui.theme.isClearOverlay && overVideo) {
          app.opentv.ui.LiveVideoBackdrop()
      }
      CompositionLocalProvider(
          app.opentv.ui.LocalWatchChannel provides { id -> navController.navigate(Routes.player(id)) },
      ) {
        NavHost(navController = navController, startDestination = start) {
            composable(Routes.ADD_SOURCE) {
                AddSourceScreen(
                    viewModel = sourcesViewModel,
                    onFinished = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ADD_SOURCE) { inclusive = true }
                        }
                    },
                    showVideo = guideSeen,
                )
            }

            composable(Routes.EDIT_SOURCE) { entry ->
                val sourceId = entry.arguments?.getString("sourceId")?.toLongOrNull() ?: return@composable
                AddSourceScreen(
                    viewModel = sourcesViewModel,
                    editingSourceId = sourceId,
                    onFinished = { navController.popBackStack() },
                    showVideo = guideSeen,
                )
            }

            composable(
                Routes.HOME,
            ) {
                MainScreen(
                    isCurrentDestination = currentBackStackEntry?.destination?.route == Routes.HOME,
                    hasSources = sourcesUi.sources.isNotEmpty(),
                    isSyncing = sourcesUi.syncing,
                    onPlayChannel = { channel -> navController.navigate(Routes.player(channel.id)) },
                    onAddSource = { navController.navigate(Routes.ADD_SOURCE) },
                    onRefresh = sourcesViewModel::refreshAll,
                    onOpenSearch = { navController.navigate(Routes.search()) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS_HUB) },
                    onPlayCatchup = { key, url, title, ua ->
                        // Catch-up is a seekable archive stream — plays through the VOD player.
                        navController.navigate(Routes.vodPlayer(key, url, title, ua.orEmpty()))
                    },
                )
            }

            composable(Routes.SEARCH) { entry ->
                val initialQuery = entry.arguments?.getString("q")
                    ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                    .orEmpty()
                SearchScreen(
                    initialQuery = initialQuery,
                    onPlayChannel = { channel -> navController.navigate(Routes.player(channel.id)) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.SETTINGS_HUB) {
                SettingsHubScreen(
                    onOpenProviders = { navController.navigate(Routes.PROVIDERS) },
                    onOpenGuide = { navController.navigate(Routes.EPG_SETTINGS) },
                    onOpenChannels = { navController.navigate(Routes.CHANNELS) },
                    onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
                    onOpenWebManager = { navController.navigate(Routes.WEB_MANAGER) },
                    onOpenDisplay = { navController.navigate(Routes.APP_SETTINGS) },
                    onOpenRemote = { navController.navigate(Routes.REMOTE_BUTTONS) },
                    onOpenParental = { navController.navigate(Routes.PARENTAL) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onBack = { navController.popBackStack() },
                )
            }


            composable(Routes.CHANNELS) {
                ChannelManagerScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.CATEGORIES) {
                CategorySettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.WEB_MANAGER) {
                WebManagerScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.PARENTAL) {
                ParentalControlsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.PROVIDERS) {
                ProvidersScreen(
                    viewModel = sourcesViewModel,
                    onAddSource = { navController.navigate(Routes.ADD_SOURCE) },
                    onEditSource = { src -> navController.navigate(Routes.editSource(src.id)) },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.DIAGNOSTICS) {
                DiagnosticsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenOptimise = { navController.navigate(Routes.OPTIMISE) },
                )
            }
            composable(Routes.OPTIMISE) {
                app.opentv.ui.settings.OptimiseScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.EPG_SETTINGS) {
                EpgSettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.REMOTE_BUTTONS) {
                app.opentv.ui.settings.RemoteButtonsScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.APP_SETTINGS) {
                AppSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCategories = { navController.navigate(Routes.CATEGORIES) },
                )
            }

            composable(Routes.PLAYER) { entry ->
                val channelId = entry.arguments?.getString("channelId")?.toLongOrNull()
                PlayerScreen(
                    channelId = channelId,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(Routes.VOD_PLAYER) { entry ->
                fun arg(name: String) = entry.arguments?.getString(name)
                    ?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
                VodPlayerScreen(
                    mediaKey = arg("key"),
                    streamUrl = arg("url"),
                    title = arg("title"),
                    userAgent = arg("ua").ifEmpty { "OpenTV/0.1 (Android)" },
                    onPlayNext = { key, url, nextTitle ->
                        navController.navigate(
                            Routes.vodPlayer(key, url, nextTitle, arg("ua").ifEmpty { "OpenTV/0.1 (Android)" }),
                        ) {
                            popUpTo(Routes.VOD_PLAYER) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }

      }
        if (openingLast) Box(Modifier.fillMaxSize().background(Color.Black))
        // Sits above the whole nav graph so a found update can prompt from any screen. The Play
        // build is updated by Play itself, so it never looks for one.
        if (!BuildConfig.PLAY_STORE) UpdateGate()
    }
}

