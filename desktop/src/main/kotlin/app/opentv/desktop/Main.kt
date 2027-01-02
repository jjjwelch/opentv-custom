/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import android.app.DesktopApplication
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.rememberNavController
import app.opentv.MainActivity
import app.opentv.OpenTvRoot
import app.opentv.Routes
import app.opentv.core.AppReopen
import app.opentv.core.AppSettings
import app.opentv.core.PlayRequests
import app.opentv.core.RemoteAction
import app.opentv.core.RemoteCommands
import app.opentv.core.ServiceLocator
import app.opentv.core.TypedText
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import app.opentv.data.repo.CatalogRepository
import app.opentv.data.repo.SourceRepository
import app.opentv.data.work.OptimiseWorker
import app.opentv.data.work.SyncWorker
import app.opentv.player.LivePlaybackSession
import app.opentv.reminders.ReminderScheduler
import app.opentv.ui.theme.FrostedBackdrop
import app.opentv.ui.theme.OpenTvTheme
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath

/** The television screen the Android app is laid out for. The window shows this much, at any size. */
private const val SCREEN_WIDTH_DP = 960f
private const val SCREEN_HEIGHT_DP = 540f

fun main(args: Array<String>) {
    // --selftest <folder>: fill the app with made-up channels, photograph its screens, leave.
    val selfTest = args.indexOf("--selftest").takeIf { it >= 0 }?.let { SelfTest(java.io.File(args[it + 1]), java.io.File(args[it + 2])) }
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        DesktopLog.write("Crash on ${thread.name}", error)
        if (selfTest != null) error.printStackTrace()
    }
    DesktopLog.write("IPTV ${app.opentv.BuildConfig.VERSION_NAME} on ${System.getProperty("os.name")} ${System.getProperty("os.version")}")
    DesktopStrings.useLanguage(AppSettings.savedLanguageTag(DesktopApplication))
    SingletonImageLoader.setSafe { context ->
        // Some picture hosts turn away programs that don't say who they are.
        val pictures = ServiceLocator.get(DesktopApplication).httpClient.newBuilder().addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "IPTV-Desktop/1.0 (https://github.com/jjjwelch/opentv-custom)").build())
        }.build()
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { pictures })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                DiskCache.Builder().directory(DesktopDirs.cache.resolve("image_cache").toOkioPath()).maxSizeBytes(256L * 1024 * 1024).build()
            }
            .build()
    }
    // The guide keeps the channel's sound on here, unless the person has switched that off.
    DesktopApplication.getSharedPreferences("opentv_settings", Context.MODE_PRIVATE).let {
        if (!it.contains("guide_preview_sound")) it.edit().putBoolean("guide_preview_sound", true).apply()
    }
    DesktopKeys.install()
    if (selfTest == null) runCatching { useOwnPlaylist() }.onFailure { DesktopLog.write("Playlist beside the program", it) }
    startBackgroundWork()

    val prefs = DesktopApplication.getSharedPreferences("desktop", Context.MODE_PRIVATE)
    application(exitProcessOnExit = false) {
        val windowState = rememberWindowState(
            placement = if (prefs.getBoolean("fullscreen", false)) WindowPlacement.Fullscreen else WindowPlacement.Floating,
            position = WindowPosition.PlatformDefault,
            size = DpSize(prefs.getInt("width", 1280).dp, prefs.getInt("height", 752).dp),
        )
        // What the system made of the size asked for, which is a few dots off on some. Only a size the
        // person chose is kept, or the window would shrink a little every time.
        val settled = remember { arrayOfNulls<DpSize>(1) }
        var restarts by remember { mutableIntStateOf(0) }

        fun quit() {
            runCatching {
                val editor = prefs.edit().putBoolean("fullscreen", windowState.placement == WindowPlacement.Fullscreen)
                if (windowState.placement == WindowPlacement.Floating && settled[0] != null && windowState.size != settled[0]) {
                    editor.putInt("width", windowState.size.width.value.toInt()).putInt("height", windowState.size.height.value.toInt())
                }
                editor.apply()
                ServiceLocator.get(DesktopApplication).livePlaybackSession.controller.release()
            }
            exitApplication()
        }

        val activity = remember {
            MainActivity(close = ::quit, restart = {
                AppReopen.rebuilding = true
                DesktopStrings.useLanguage(AppSettings.savedLanguageTag(DesktopApplication))
                restarts++
            })
        }
        DisposableEffect(Unit) {
            DesktopKeys.onFullScreen = {
                windowState.placement =
                    if (windowState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
            }
            onDispose { }
        }

        Window(onCloseRequest = ::quit, state = windowState, title = "IPTV", icon = appIcon, onKeyEvent = ::onUnusedKey) {
            LaunchedEffect(Unit) {
                window.minimumSize = java.awt.Dimension(640, 400)
                DesktopLog.write("window drawn with ${window.renderApi}")
                delay(1_500)
                if (windowState.placement == WindowPlacement.Floating) settled[0] = windowState.size
            }
            CompositionLocalProvider(LocalContext provides activity, LocalLifecycleOwner provides AlwaysShowing) {
                key(restarts) { Screen(selfTest?.let { test -> { nav -> LaunchedEffect(Unit) { test.run(window, nav) } } }) }
            }
        }
    }
    exitProcess(0)
}

/**
 * Keeps the app "on screen" whatever window is in front: on a television losing the screen means
 * the app was left, and stops the video, but on a computer it is often just beside something else.
 */
private object AlwaysShowing : LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
}

private val appIcon by lazy {
    val bytes = DesktopStrings::class.java.getResourceAsStream("/icon.png")!!.use { it.readBytes() }
    BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

/** The same wrapping the Android app's activity puts around its screens. */
@Composable
private fun Screen(extra: (@Composable (androidx.navigation.NavHostController) -> Unit)?) {
    val settings = remember { ServiceLocator.get(DesktopApplication).settings }
    val themeMode by settings.themeMode.collectAsState()
    val colorTheme by settings.colorTheme.collectAsState()
    val menuStyle by settings.menuStyle.collectAsState()
    val uiScale by settings.uiScale.collectAsState()
    val navController = rememberNavController()
    DisposableEffect(navController) {
        // Opens the guide from anywhere; in the guide, goes back to watching.
        DesktopKeys.onGuide = {
            if (navController.currentDestination?.route == Routes.HOME && settings.lastChannelId != 0L) {
                ServiceLocator.get(DesktopApplication).livePlaybackSession.prepareHandoff(LivePlaybackSession.Surface.PLAYER)
                PlayRequests.request(settings.lastChannelId)
            } else {
                RemoteCommands.actions.tryEmit(RemoteAction.GUIDE)
            }
        }
        onDispose { DesktopKeys.onGuide = {} }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fit = minOf(constraints.maxWidth / SCREEN_WIDTH_DP, constraints.maxHeight / SCREEN_HEIGHT_DP).coerceAtLeast(0.1f)
        CompositionLocalProvider(LocalDensity provides Density(fit * uiScale.factor, uiScale.factor)) {
            OpenTvTheme(darkTheme = themeMode != AppSettings.ThemeMode.LIGHT, colorTheme = colorTheme, menuStyle = menuStyle) {
                // The sci-fi style brings its own lettering; the rest use Android's.
                val typography = MaterialTheme.typography.let { if (menuStyle == AppSettings.MenuStyle.SCIFI) it else it.inRoboto() }
                MaterialTheme(typography = typography) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(
                            Modifier.fillMaxSize().onKeyEvent { event ->
                                // Nobody on the page wanted it: back one page.
                                if (event.key != Key.Escape) return@onKeyEvent false
                                if (event.type == KeyEventType.KeyUp) DesktopBack.press()
                                true
                            },
                        ) {
                            DesktopFocus.Register()
                            // Under everything the pages themselves add.
                            androidx.activity.compose.BackHandler { if (navController.previousBackStackEntry != null) navController.popBackStack() }
                            FrostedBackdrop()
                            OpenTvRoot(navController)
                            StreamTest.Box(navController)
                            DesktopMessages.Show()
                            extra?.invoke(navController)
                        }
                    }
                }
            }
        }
    }
}

private var escapeUnused = false

/** Keys nothing on the page used. */
private fun onUnusedKey(event: KeyEvent): Boolean {
    if (event.key == Key.Escape) {
        if (event.type == KeyEventType.KeyDown) escapeUnused = true
        else if (escapeUnused) {
            escapeUnused = false
            DesktopBack.press()
        }
        return true
    }
    if (event.type != KeyEventType.KeyDown) return false
    val direction = when (event.key) {
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        Key.DirectionLeft -> FocusDirection.Left
        Key.DirectionRight -> FocusDirection.Right
        else -> null
    }
    if (direction != null) {
        DesktopFocus.current?.moveFocus(direction)
        return true
    }
    // On a page with the on-screen keyboard, the real one types too.
    if (!TypedText.boxOpen && TypedText.keys.subscriptionCount.value > 0) {
        if (event.key == Key.Backspace) return TypedText.keys.tryEmit(TypedText.BACKSPACE)
        val typed = event.utf16CodePoint.toChar()
        if (typed.isLetterOrDigit() || typed == ' ' || typed in ".,'&+-") return TypedText.keys.tryEmit(typed.uppercase())
    }
    // Letters reach a text box separately from the key itself.
    if (TypedText.boxOpen) return false
    when (event.key) {
        Key.Equals, Key.Plus, Key.NumPadAdd -> DesktopVolume.change(5)
        Key.Minus, Key.NumPadSubtract -> DesktopVolume.change(-5)
        Key.M -> DesktopVolume.toggleMute()
        else -> return false
    }
    return true
}

/** Roboto (Apache License 2.0), the lettering of Android itself, so that everything fits as it does there. */
private val Roboto = FontFamily(
    Font("fonts/Roboto-Regular.ttf", FontWeight.Normal),
    Font("fonts/Roboto-Medium.ttf", FontWeight.Medium),
    Font("fonts/Roboto-Bold.ttf", FontWeight.Bold),
)

private fun Typography.inRoboto(): Typography {
    fun TextStyle.r() = copy(fontFamily = Roboto)
    return Typography(
        displayLarge.r(), displayMedium.r(), displaySmall.r(), headlineLarge.r(), headlineMedium.r(), headlineSmall.r(),
        titleLarge.r(), titleMedium.r(), titleSmall.r(), bodyLarge.r(), bodyMedium.r(), bodySmall.r(),
        labelLarge.r(), labelMedium.r(), labelSmall.r(),
    )
}

/**
 * A playlist lying beside the program is loaded the first time, so there is nothing to set up. If
 * the folder is moved later, the playlist is found again in its new place.
 */
private fun useOwnPlaylist() = runBlocking(Dispatchers.IO) {
    val playlist = programFolder?.listFiles().orEmpty()
        .filter { it.isFile && it.extension.lowercase() in setOf("m3u", "m3u8") }
        .minByOrNull { it.name } ?: return@runBlocking
    val address = playlist.toURI().toString().replaceFirst(Regex("^file:/+"), "file:///")
    val sources = ServiceLocator.get(DesktopApplication).sourceRepository
    val known = sources.observeAll().first()
    if (known.isEmpty()) {
        sources.save(Source(name = "My channels", kind = SourceKind.M3U, url = address))
        SyncWorker.refreshNow(DesktopApplication)
    } else {
        known.filter { it.url != address && SourceRepository.localFile(it.url)?.let { file -> file.name == playlist.name && !file.exists() } == true }
            .forEach { sources.save(it.copy(url = address)) }
    }
}

/** What the Android app does each time it starts. */
private fun startBackgroundWork() {
    val app = DesktopApplication
    val graph = ServiceLocator.get(app)
    SyncWorker.schedule(app)
    OptimiseWorker.syncNightly(app)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    scope.launch {
        runCatching {
            val now = System.currentTimeMillis()
            graph.reminderRepository.deleteEndedBefore(now)
            graph.reminderRepository.upcoming(now).forEach { ReminderScheduler.set(app, it.id, it.startUtcMillis) }
        }
    }
    scope.launch {
        runCatching {
            val prefs = app.getSharedPreferences("opentv", Context.MODE_PRIVATE)
            if (prefs.getInt("normalizer_version", 0) < CatalogRepository.NORMALIZER_VERSION) {
                graph.catalogRepository.renormalizeAll()
                prefs.edit().putInt("normalizer_version", CatalogRepository.NORMALIZER_VERSION).apply()
            }
            graph.epgRepository.syncAll(System.currentTimeMillis(), force = false)
        }.onFailure { DesktopLog.write("Guide refresh at start", it) }
    }
}
