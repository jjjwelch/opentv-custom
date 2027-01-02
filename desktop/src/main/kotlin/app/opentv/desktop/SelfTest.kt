/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import android.app.DesktopApplication
import androidx.navigation.NavHostController
import app.opentv.Routes
import app.opentv.core.AppSettings
import app.opentv.core.ServiceLocator
import app.opentv.data.model.Source
import app.opentv.data.model.SourceKind
import com.sun.net.httpserver.HttpServer
import java.awt.Color
import java.awt.Font
import java.awt.Robot
import java.awt.Window
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Runs the real app on made-up channels served from this computer, walks through its pages with
 * real key presses and photographs each. Used by the build to check both systems.
 */
class SelfTest(private val video: File, private val shots: File) {
    private val names = listOf(
        "News One", "City Weather", "Classic Movies", "Game Shows", "Cartoon Corner", "Sports Desk", "Nature World", "Kitchen TV",
        "Music Box", "Drama House", "Comedy Hour", "History Lane", "Science Lab", "Travel Time", "Western Trail", "Kids Club",
    )
    private val programmes = listOf("Morning Report", "The Long Road", "Quiz Night", "Wild Coast", "Home Cooking", "Late Movie", "Side by Side", "The Archive")

    suspend fun run(window: Window, nav: NavHostController) {
        val failed = mutableListOf<String>()
        try {
            shots.mkdirs()
            window.isAlwaysOnTop = true
            val address = serve()
            val app = ServiceLocator.get(DesktopApplication)
            delay(4_000)
            photograph(window, "00-first-run")

            withContext(Dispatchers.IO) {
                app.sourceRepository.save(Source(name = "Test", kind = SourceKind.M3U, url = "$address/list.m3u", epgUrl = "$address/guide.xml"))
                app.sourceRepository.enabled().forEach { source ->
                    val result = app.catalogRepository.sync(source, System.currentTimeMillis())
                    println("channels: $result")
                }
                println("guide: ${app.epgRepository.syncAll(System.currentTimeMillis())}")
            }
            nav.navigate(Routes.HOME) { popUpTo(Routes.ADD_SOURCE) { inclusive = true } }
            delay(6_000)
            photograph(window, "01-guide")
            press(KeyEvent.VK_RIGHT)
            press(KeyEvent.VK_ENTER)
            delay(7_000)
            photograph(window, "02-player")
            val controller = app.livePlaybackSession.controller
            println("after choosing a program: route ${nav.currentDestination?.route}, state ${controller.state.value}, position ${controller.player.currentPosition}")
            if (nav.currentDestination?.route != Routes.PLAYER) failed += "a program did not open the player"
            if (controller.player.frames.latest == null) failed += "no picture"
            // Three lines of captions as they come inside an American channel's picture.
            val captions = File(shots, "captions.scc").apply { writeText("Scenarist_SCC V1.0\n\n00:00:01:00\t$CAPTIONS\n\n00:01:00:00\t942c 942c\n") }
            controller.player.tell("sub-add", captions.path)
            for ((name, override) in listOf("placed" to "scale", "centered" to "strip")) {
                controller.player.tell("set", "sub-ass-override", override)
                controller.player.tell("seek", "3", "absolute")
                delay(1_500)
                // Several, since a fault in handing frames over shows only now and then.
                repeat(4) { n ->
                    photograph(window, "02-captions-$name-$n")
                    delay(230)
                }
            }
            controller.player.tell("sub-remove")
            captions.delete()
            press(KeyEvent.VK_ENTER)
            delay(1_500)
            photograph(window, "03-player-controls")
            repeat(3) { if (nav.currentDestination?.route != Routes.HOME) { press(KeyEvent.VK_ESCAPE); delay(1_500) } }
            if (nav.currentDestination?.route != Routes.HOME) failed += "Esc did not go back to the guide"
            photograph(window, "04-back-in-guide")
            val loudness = withContext(Dispatchers.IO) { controller.player.figure("volume") }
            println("sound in the guide: $loudness")
            if (loudness?.toDoubleOrNull() != 100.0) failed += "the guide is silent"

            for (style in AppSettings.MenuStyle.entries) {
                app.settings.setMenuStyle(style)
                val name = style.name.lowercase()
                delay(2_500)
                photograph(window, "10-$name-guide")
                press(KeyEvent.VK_DOWN)
                press(KeyEvent.VK_DOWN)
                delay(700)
                press(KeyEvent.VK_F2)
                delay(1_500)
                photograph(window, "11-$name-categories")
                press(KeyEvent.VK_ESCAPE)
                press(KeyEvent.VK_F3)
                delay(1_500)
                press(KeyEvent.VK_C)
                press(KeyEvent.VK_L)
                delay(1_500)
                photograph(window, "12-$name-search")
                press(KeyEvent.VK_F5)
                delay(1_500)
                press(KeyEvent.VK_DOWN)
                photograph(window, "13-$name-settings")
                nav.navigate(Routes.APP_SETTINGS)
                delay(1_500)
                press(KeyEvent.VK_DOWN)
                photograph(window, "14-$name-display")
                press(KeyEvent.VK_F1)
                delay(1_500)
                if (nav.currentDestination?.route != Routes.HOME) failed += "F1 did not open the guide in $name"
            }
            app.settings.setMenuStyle(AppSettings.MenuStyle.FROSTED)
            for (route in listOf(
                Routes.PROVIDERS, Routes.EPG_SETTINGS, Routes.CHANNELS, Routes.CATEGORIES, Routes.WEB_MANAGER,
                Routes.REMOTE_BUTTONS, Routes.PARENTAL, Routes.DIAGNOSTICS, Routes.OPTIMISE, Routes.ABOUT, Routes.ADD_SOURCE,
            )) {
                nav.navigate(route)
                delay(1_800)
                photograph(window, "20-${route.substringBefore('/')}")
                press(KeyEvent.VK_ESCAPE)
                delay(900)
                if (nav.currentDestination?.route != Routes.HOME) {
                    failed += "Esc did not leave $route"
                    nav.popBackStack(Routes.HOME, inclusive = false)
                }
            }
            java.awt.Toolkit.getDefaultToolkit().systemClipboard
                .setContents(java.awt.datatransfer.StringSelection("$address/a%2Fb.ts?t=1%2B2+3"), null)
            press(KeyEvent.VK_U)
            delay(1_500)
            photograph(window, "29-test-box")
            press(KeyEvent.VK_ENTER)
            delay(5_000)
            photograph(window, "29-test-stream")
            if (nav.currentDestination?.route != Routes.VOD_PLAYER) failed += "U did not play an address"
            if ("/a%2Fb.ts?t=1%2B2+3" !in asked) failed += "the address was changed on the way: ${asked.filter { "a%2Fb" in it || "a/b" in it }}"
            press(KeyEvent.VK_ESCAPE)
            delay(1_500)
            if (nav.currentDestination?.route != Routes.HOME) {
                press(KeyEvent.VK_ESCAPE)
                delay(1_500)
            }
            if (nav.currentDestination?.route != Routes.HOME) failed += "Esc did not leave the tested stream"
            press(KeyEvent.VK_G)
            delay(2_500)
            if (nav.currentDestination?.route != Routes.PLAYER) failed += "G did not leave the guide"
            press(KeyEvent.VK_G)
            delay(2_000)
            if (nav.currentDestination?.route != Routes.HOME) failed += "G did not open the guide"
            photograph(window, "30-guide-by-key")
            press(KeyEvent.VK_F)
            delay(3_000)
            photograph(window, "31-fullscreen")
            val screen = window.graphicsConfiguration.bounds
            println("full screen: window ${window.bounds}, screen $screen")
            if (window.width < screen.width || window.height < screen.height) failed += "full screen does not fill the screen"
        } catch (e: Throwable) {
            e.printStackTrace()
            failed += e.toString()
        }
        println("RESULT ${if (failed.isEmpty()) "fine" else failed.joinToString("; ")}")
        DesktopLog.file.takeIf { it.isFile }?.copyTo(File(shots, "log.txt"), overwrite = true)
        // halt: a fault while closing must not hide what was found.
        Runtime.getRuntime().halt(if (failed.isEmpty()) 0 else 3)
    }

    private companion object {
        const val CAPTIONS = "9420 9420 94ae 94ae 1370 1370 4920 ea75 6d70 e564 20f1 75e9 e36b ec79 2c20 6d61 7962 e520 6779 7073 7920 94d0 94d0 3e3e 204a d5c4 c745 ba20 79ef 7520 67ef f4f4 6120 7061 7920 68e9 6d20 9470 9470 70ec 61e9 6ef4 e9e6 e62c 2067 f261 7920 eaef 6720 6279 2070 7967 6d79 942f 942f"
    }

    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val robot = Robot()

    private suspend fun press(code: Int) {
        robot.keyPress(code)
        delay(60)
        robot.keyRelease(code)
        delay(250)
    }

    private fun photograph(window: Window, name: String) {
        val area = java.awt.Rectangle(window.locationOnScreen, window.size)
        ImageIO.write(robot.createScreenCapture(area), "png", File(shots, "$name.png"))
    }

    private fun serve(): String {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        val address = "http://127.0.0.1:${server.address.port}"
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            asked += exchange.requestURI.toString()
            val body = when {
                path == "/list.m3u" -> playlist(address).toByteArray()
                path == "/guide.xml" -> guide().toByteArray()
                path.startsWith("/logo") -> logo(path.filter(Char::isDigit).toInt())
                else -> video.readBytes()
            }
            exchange.sendResponseHeaders(200, body.size.toLong())
            runCatching { exchange.responseBody.use { it.write(body) } }
        }
        server.start()
        return address
    }

    private fun playlist(address: String) = buildString {
        appendLine("#EXTM3U")
        names.forEachIndexed { i, name ->
            val group = listOf("News", "Movies", "Kids", "Entertainment")[i % 4]
            appendLine("#EXTINF:-1 tvg-id=\"test$i\" tvg-chno=\"${200 + i}\" tvg-logo=\"$address/logo$i.png\" group-title=\"$group\",$name")
            appendLine("$address/video$i.ts")
        }
    }

    private fun guide() = buildString {
        val time = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val hour = 3_600_000L
        val start = System.currentTimeMillis() / hour * hour - 2 * hour
        append("<?xml version=\"1.0\"?><tv>")
        names.forEachIndexed { i, name -> append("<channel id=\"test$i\"><display-name>$name</display-name></channel>") }
        names.indices.filter { it != 5 }.forEach { i ->
            var at = start - i % 3 * hour / 4
            for (n in 0 until 20) {
                val length = listOf(hour / 2, hour, hour * 3 / 2)[(i + n) % 3]
                append("<programme channel=\"test$i\" start=\"${time.format(Date(at))}\" stop=\"${time.format(Date(at + length))}\">")
                append("<title>${programmes[(i * 3 + n) % programmes.size]}</title><desc>A made-up program, here to check that the guide shows what it should.</desc></programme>")
                at += length
            }
        }
        append("</tv>")
    }

    private fun logo(number: Int): ByteArray {
        val image = BufferedImage(200, 120, BufferedImage.TYPE_INT_ARGB)
        image.createGraphics().apply {
            color = Color.getHSBColor(number / 16f, 0.6f, 0.9f)
            fillRoundRect(0, 0, 200, 120, 30, 30)
            color = Color.WHITE
            font = Font(Font.SANS_SERIF, Font.BOLD, 64)
            drawString(names[number].split(' ').joinToString("") { it.take(1) }, 50, 84)
            dispose()
        }
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }
}
