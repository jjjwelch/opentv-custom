/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sun.management.OperatingSystemMXBean
import java.awt.Robot
import java.io.File
import java.lang.management.ManagementFactory
import javax.imageio.ImageIO
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Pixmap
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/** The newest frame, as something the window can draw. Written by mpv's thread, drawn by the window's. */
private class VideoFrames {
    var latest by mutableStateOf<Image?>(null)
        private set

    /** Frames that really reached the window; one replaced before it was drawn is not counted. */
    var shown = 0L
        private set
    private var lastDrawn: Image? = null

    fun drawn(image: Image) {
        if (image !== lastDrawn) shown++
        lastDrawn = image
    }

    private val recent = ArrayDeque<Image>()

    fun show(pixels: com.sun.jna.Pointer, width: Int, height: Int, stride: Int) {
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        val image = Image.makeFromPixmap(Pixmap.make(info, com.sun.jna.Pointer.nativeValue(pixels), stride))
        latest = image
        // Freed by hand, a few frames late so that one still being drawn is never pulled away.
        recent.addLast(image)
        if (recent.size > 4) recent.removeFirst().close()
    }
}

private val KEYS = """
    G or Enter   guide        Arrows   move           OK on a channel   watch it
    T   guide darkness        F or F11   full screen     M   mute
    + / -   volume            I   these figures       Esc   close the guide, or quit
""".trimIndent()

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    // --selftest <video> <folder>: play a file, photograph the window with and without the guide, leave.
    val selfTest = args.indexOf("--selftest").takeIf { it >= 0 }?.let { args[it + 1] to File(args[it + 2]) }
    val channel = selfTest?.let { (file, _) -> TestChannel("Game Shows Pluto TV", "238", "PlutoTVGameShows.us", file) } ?: findChannel()

    val log = TestLog(selfTest?.second)

    application {
        val windowState = rememberWindowState(size = DpSize(1280.dp, 760.dp))
        val frames = remember { VideoFrames() }
        val guide = remember { GuideState() }
        var guideOpen by remember { mutableStateOf(false) }
        var statsOpen by remember { mutableStateOf(true) }
        var status by remember { mutableStateOf("") }
        var notice by remember { mutableStateOf("") }
        var figures by remember { mutableStateOf("") }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val player = remember {
            runCatching {
                MpvPlayer(if (selfTest != null) mapOf("ao" to "null", "loop-file" to "inf") else emptyMap(), frames::show, { status = it; log.note(it) }, log::note)
            }.onFailure {
                log.note(it.stackTraceToString())
                status = if (it is UnsatisfiedLinkError) "libmpv is missing. On Linux: sudo apt install libmpv2 (or libmpv1)" else "mpv: ${it.message}"
            }.getOrNull()
        }
        DisposableEffect(Unit) { onDispose { player?.close() } }

        fun quit() {
            player?.close()
            log.finish()
            exitApplication()
        }

        fun toggleFullScreen() {
            windowState.placement =
                if (windowState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
        }

        fun pick(row: Row) {
            if (row.playable) guideOpen = false
            else notice = "This test only plays ${channel?.name}. The others are here to show the guide."
        }

        fun volume(by: Int) {
            val level = ((player?.get("volume")?.toDoubleOrNull() ?: 100.0) + by).coerceIn(0.0, 100.0)
            player?.set("volume", level.toString())
            notice = "Volume ${level.toInt()}"
        }

        fun onKey(event: KeyEvent): Boolean {
            if (event.type != KeyEventType.KeyDown) return false
            when (event.key) {
                Key.G -> { guideOpen = !guideOpen; if (guideOpen) guide.open() }
                Key.Enter, Key.NumPadEnter, Key.Spacebar ->
                    if (guideOpen) guide.rows.getOrNull(guide.cursor)?.let(::pick) else { guideOpen = true; guide.open() }
                Key.DirectionUp -> if (guideOpen) guide.vertical(-1) else volume(5)
                Key.DirectionDown -> if (guideOpen) guide.vertical(1) else volume(-5)
                Key.DirectionLeft -> if (guideOpen) guide.sideways(false)
                Key.DirectionRight -> if (guideOpen) guide.sideways(true)
                Key.T -> guide.tint = when (guide.tint) { 0.62f -> 0.76f; 0.76f -> 0.88f; else -> 0.62f }
                Key.F, Key.F11 -> toggleFullScreen()
                Key.I -> statsOpen = !statsOpen
                Key.M -> { val muted = player?.get("mute") == "yes"; player?.set("mute", if (muted) "no" else "yes"); notice = if (muted) "Sound on" else "Muted" }
                Key.Equals, Key.Plus, Key.NumPadAdd -> volume(5)
                Key.Minus, Key.NumPadSubtract -> volume(-5)
                Key.Escape, Key.Back -> when {
                    guideOpen -> guideOpen = false
                    windowState.placement == WindowPlacement.Fullscreen -> toggleFullScreen()
                    else -> quit()
                }
                else -> return false
            }
            return true
        }

        Window(onCloseRequest = ::quit, state = windowState, title = "IPTV desktop test", onPreviewKeyEvent = ::onKey) {
            Box(
                Modifier.fillMaxSize().background(Color.Black)
                    .onSizeChanged { player?.setTargetSize(it.width, it.height) }
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        val turn = event.changes.first().scrollDelta.y
                        if (guideOpen && turn != 0f) guide.vertical(if (turn > 0) 1 else -1)
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val image = frames.latest ?: return@Canvas
                    frames.drawn(image)
                    val scale = minOf(size.width / image.width, size.height / image.height)
                    val width = image.width * scale
                    val height = image.height * scale
                    val target = Rect.makeXYWH((size.width - width) / 2, (size.height - height) / 2, width, height)
                    drawIntoCanvas {
                        it.nativeCanvas.drawImageRect(
                            image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), target, SamplingMode.LINEAR, null, true,
                        )
                    }
                }
                if (guideOpen) GuideOverlay(guide, now, statsOpen, ::pick)
                val message = notice.ifEmpty {
                    if (channel == null) "channel.m3u was not found next to the program." else status
                }
                if (message.isNotEmpty()) {
                    Text(
                        message, color = Color.White, fontSize = 18.sp,
                        modifier = Modifier.align(Alignment.Center).background(Color(0xD0060812), RoundedCornerShape(12.dp)).padding(18.dp),
                    )
                }
                if (statsOpen) {
                    Column(
                        Modifier.align(if (guideOpen) Alignment.TopEnd else Alignment.BottomStart).padding(14.dp)
                            .background(Color(0xC0060812), RoundedCornerShape(10.dp)).padding(12.dp),
                    ) {
                        Text(figures, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        if (!guideOpen) {
                            Text(KEYS, color = Color(0xFFD6D7E0), fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                notice = "Writing a log to ${log.file}"
                if (channel == null) return@LaunchedEffect log.note("channel.m3u was not found")
                log.note("channel: ${channel.name}")
                player?.play(channel.url)
                guide.show(listOf(channelOnly(channel)))
                runCatching { withContext(Dispatchers.IO) { loadGuide(channel, System.currentTimeMillis()) } }
                    .onSuccess { guide.show(it); log.note("guide: ${it.size} channels, ${it.sumOf { row -> row.programmes.size }} programs") }
                    .onFailure { log.note("guide: $it"); notice = "The guide could not be loaded: ${it.message}" }
            }
            LaunchedEffect(notice) { if (notice.isNotEmpty()) { delay(3000); notice = "" } }
            LaunchedEffect(Unit) {
                val system = ManagementFactory.getOperatingSystemMXBean() as OperatingSystemMXBean
                var lastFrames = 0L
                var lastShown = 0L
                var lastDropped = 0L
                var described = ""
                var lastCpu = system.processCpuTime
                var lastAt = System.nanoTime()
                while (true) {
                    delay(1000)
                    now = System.currentTimeMillis()
                    val p = player ?: continue
                    val at = System.nanoTime()
                    val cpu = system.processCpuTime
                    val drawn = p.framesRendered()
                    val seconds = (at - lastAt) / 1e9
                    val dropped = (p.get("frame-drop-count")?.toLongOrNull() ?: 0) + (p.get("decoder-frame-drop-count")?.toLongOrNull() ?: 0)
                    val shown = frames.shown
                    val gap = p.takeLongestGapMillis()
                    val decoder = p.get("hwdec-current")?.takeIf { it != "no" } ?: "processor only"
                    val cpuPercent = (cpu - lastCpu) / 1e7 / seconds
                    // avsync is how far the sound is from the picture, in seconds.
                    val sound = p.get("avsync")?.toDoubleOrNull()?.times(1000)
                    val fps = p.get("container-fps")?.toDoubleOrNull() ?: p.get("estimated-vf-fps")?.toDoubleOrNull() ?: 0.0
                    val description = "stream: ${p.get("width")}x${p.get("height")} ${p.get("video-codec")}, sound ${p.get("audio-codec-name")} through ${p.get("current-ao")}; " +
                        "window ${window.width}x${window.height} at ${window.graphicsConfiguration.defaultTransform.scaleX}x on ${window.renderApi}; mpv ${p.get("mpv-version")}"
                    if (drawn > 0) {
                        // Logged again whenever the channel switches quality or the window changes size.
                        if (description != described) log.note(description)
                        described = description
                        val place = if (windowState.placement == WindowPlacement.Fullscreen) "full screen" else "window"
                        log.sample(
                            "$place, guide ${if (guideOpen) "open" else "closed"}",
                            Sample(
                                fps, (drawn - lastFrames) / seconds, (shown - lastShown) / seconds, gap, (dropped - lastDropped).coerceAtLeast(0),
                                cpuPercent, sound, p.get("demuxer-cache-duration")?.toDoubleOrNull(), decoder,
                            ),
                        )
                    }
                    figures = """
                        Picture    ${p.get("width") ?: "?"}x${p.get("height") ?: "?"}  ${p.get("video-format") ?: ""}, shown at ${frames.latest?.width ?: 0}x${frames.latest?.height ?: 0}
                        Frames     ${"%.1f".format((shown - lastShown) / seconds)} a second of ${"%.1f".format(fps)}, $dropped dropped
                        Decoding   $decoder
                        Sound      ${sound?.let { "%+.0f ms".format(it) } ?: "?"}, longest gap $gap ms
                        Processor  ${"%.0f".format(cpuPercent)}% of one core, of ${system.availableProcessors}
                        Window     ${window.renderApi}, mpv ${p.get("mpv-version")?.removePrefix("mpv ") ?: ""}
                    """.trimIndent()
                    lastFrames = drawn
                    lastShown = shown
                    lastDropped = dropped
                    lastCpu = cpu
                    lastAt = at
                }
            }
            if (selfTest != null) LaunchedEffect(Unit) {
                val folder = selfTest.second.apply { mkdirs() }
                fun photograph(name: String) {
                    val image = Robot().createScreenCapture(java.awt.Rectangle(window.locationOnScreen, window.size))
                    ImageIO.write(image, "png", File(folder, "$name.png"))
                    File(folder, "$name.txt").writeText(figures + "\nstatus: $status $notice\nrows: ${guide.rows.size}\n")
                }
                window.isAlwaysOnTop = true
                delay(12_000)
                photograph("video")
                guideOpen = true
                guide.open()
                repeat(2) { guide.vertical(1); delay(200) }
                guide.sideways(true)
                delay(8_000)
                photograph("guide")
                toggleFullScreen()
                delay(7_000)
                photograph("fullscreen")
                val fine = (player?.framesRendered() ?: 0) > 100
                player?.close()
                log.finish()
                exitProcess(if (fine) 0 else 3)
            }
        }
    }
}
