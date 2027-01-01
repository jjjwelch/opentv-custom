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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.ui.theme.OpenTvTheme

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
