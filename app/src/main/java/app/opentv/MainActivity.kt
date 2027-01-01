/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.data.parser.displayTitle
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
import app.opentv.ui.theme.OpenTvTheme
import app.opentv.ui.vod.VodPlayerScreen
import app.opentv.update.UpdateGate
import app.opentv.BuildConfig

class MainActivity : ComponentActivity() {

    // Apply the chosen UI language before any view or resource is resolved. A language change in
    // settings calls recreate(), which re-runs this with the new tag.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.opentv.core.LocaleUtils.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handlePlayIntent(intent)

        setContent {
            val settings = remember { ServiceLocator.get(this).settings }
            val themeMode by settings.themeMode.collectAsState()
            val colorTheme by settings.colorTheme.collectAsState()
            val menuStyle by settings.menuStyle.collectAsState()
            val uiScale by settings.uiScale.collectAsState()
            val baseDensity = LocalDensity.current
            val darkTheme = when (themeMode) {
                AppSettings.ThemeMode.DARK -> true
                AppSettings.ThemeMode.LIGHT -> false
                // A living-room screen defaults to dark.
                AppSettings.ThemeMode.SYSTEM -> true
            }
            OpenTvTheme(darkTheme = darkTheme, colorTheme = colorTheme, menuStyle = menuStyle) {
                CompositionLocalProvider(
                    LocalDensity provides Density(
                        density = baseDensity.density * uiScale.factor,
                        fontScale = baseDensity.fontScale * uiScale.factor,
                    ),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            app.opentv.ui.theme.FrostedBackdrop()
                            OpenTvRoot()
                        }
                    }
                }
            }
        }
    }

    // singleTask: a reminder tapped while the app is already running arrives here, not a fresh
    // onCreate. Either way the requested channel is handed to the nav graph via [PlayRequests].
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePlayIntent(intent)
    }

    private fun handlePlayIntent(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_PLAY_CHANNEL, 0L) ?: 0L
        if (id != 0L) {
            app.opentv.core.PlayRequests.request(id)
            wasLeft = false // a chosen channel wins over the last one watched
        }
        // opentv://search?q=… — a voice-search bridge handing over a spoken query.
        if (intent?.action == Intent.ACTION_VIEW) {
            app.opentv.core.DeepLinks.searchQuery(intent.dataString)
                ?.let {
                    app.opentv.core.SearchRequests.request(it)
                    wasLeft = false
                }
        }
    }

    // ---- Picture-in-picture ------------------------------------------------------------------

    /**
     * Leaving the app (Home, another app, the screen going off) stops the picture and the sound:
     * nothing keeps playing behind the launcher. The player's own pop-out button still works.
     */
    override fun onStop() {
        super.onStop()
        app.opentv.core.AppReopen.rebuilding = isChangingConfigurations
        if (!isInPictureInPictureMode) {
            wasLeft = true
            runCatching { ServiceLocator.get(this).livePlaybackSession.stop() }
        }
    }

    /** The app was left (and its video stopped) and has not been opened again yet. */
    private var wasLeft = false

    /** IPTV itself opened another app, e.g. an external player. */
    private var openedOtherApp = false

    // Runs after onNewIntent, so a tapped reminder or a voice search has already had its say.
    override fun onResume() {
        super.onResume()
        if (wasLeft) app.opentv.core.AppReopen.reopened.tryEmit(openedOtherApp)
        wasLeft = false
        openedOtherApp = false
    }

    // Every way of opening another app from this one, voice search included, ends up here.
    @Deprecated("Overridden only to notice IPTV opening another app")
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        openedOtherApp = true
        super.startActivityForResult(intent, requestCode, options)
    }

    /**
     * The remote's shortcut buttons (Guide and the colored ones, or whatever Settings → Remote
     * buttons gives the jobs) work from any screen, including the full-screen player.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val commands = app.opentv.core.RemoteCommands
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            commands.lastKey.value = event.keyCode to event.scanCode
        }
        // Learning: the Remote buttons screen takes the next button here, before any screen can
        // swallow it. Buttons needed to move around (d-pad, OK, Back) still work as usual.
        if (commands.learning && event.keyCode !in app.opentv.core.RemoteButtons.reserved) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                commands.captured.tryEmit(event.keyCode)
            }
            return true
        }
        if (!commands.learning) {
            val action = app.opentv.core.RemoteButtons.get(this).actionFor(event.keyCode)
            if (action != null) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    app.opentv.core.RemoteCommands.actions.tryEmit(action)
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun supportsPip(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)


    /** Explicit request from the player's PiP button — no eligibility guard, the user asked. */
    fun enterPipNow() {
        if (!supportsPip()) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build(),
            )
        }
    }

    fun pipSupported(): Boolean = supportsPip()

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        app.opentv.core.PipState.setInPip(isInPictureInPictureMode)
    }

    companion object {
        /** A reminder notification carries the channel to tune to in this extra. */
        const val EXTRA_PLAY_CHANNEL = "opentv.play_channel"
    }
}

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

@Composable
private fun OpenTvRoot() {
    val navController = rememberNavController()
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

