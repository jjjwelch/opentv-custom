/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import java.io.File
import java.io.PrintWriter
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** One second of playback. */
data class Sample(
    val streamFps: Double,
    val decodedFps: Double,
    val shownFps: Double,
    val longestGapMillis: Long,
    val dropped: Long,
    val cpuPercent: Double,
    val soundOffsetMillis: Double?,
    val bufferSeconds: Double?,
    val decoder: String,
)

/**
 * What happened, second by second, in a plain text file next to the program, with a summary at the
 * end. The run before is kept as IPTV-Test-log-previous.txt. Nothing is sent anywhere.
 */
class TestLog(folder: File?) {
    val file: File = pickFile(folder)
    private val out = PrintWriter(file.bufferedWriter(), true)
    private val samples = LinkedHashMap<String, MutableList<Sample>>()
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
    private var finished = false
    private var lastLine = ""
    private var repeats = 0

    init {
        out.println("IPTV desktop test log, ${ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)}")
        out.println("System      ${System.getProperty("os.name")} ${System.getProperty("os.version")}, ${System.getProperty("os.arch")}")
        out.println("Java        ${System.getProperty("java.version")}, ${Runtime.getRuntime().availableProcessors()} processor threads")
        out.println()
        // Windows can take a few seconds to answer, so this is asked on the side.
        thread(isDaemon = true) { hardware().forEach { note("hardware: $it") } }
        Runtime.getRuntime().addShutdownHook(Thread { finish() })
    }

    @Synchronized
    fun note(text: String) {
        if (finished || text.isBlank()) return
        // Addresses can carry a personal key after the question mark.
        val line = text.replace(Regex("""(https?://[^\s?'"]+)\?[^\s'"]*"""), "$1?…")
        if (line == lastLine) {
            repeats++
            return
        }
        if (repeats > 0) out.println("${LocalTime.now().format(clock)}  (the line above came $repeats more times)")
        repeats = 0
        lastLine = line
        out.println("${LocalTime.now().format(clock)}  $line")
    }

    @Synchronized
    fun sample(state: String, s: Sample) {
        if (finished) return
        samples.getOrPut(state) { ArrayList() } += s
        note(
            "%-26s shown %5.1f  decoded %5.1f  of %5.2f fps   gap %4d ms   dropped %d   cpu %4.0f%%   sound %s   buffer %s   %s".format(
                state, s.shownFps, s.decodedFps, s.streamFps, s.longestGapMillis, s.dropped, s.cpuPercent,
                s.soundOffsetMillis?.let { "%+.0f ms".format(it) } ?: "?", s.bufferSeconds?.let { "%.1f s".format(it) } ?: "?", s.decoder,
            ),
        )
    }

    @Synchronized
    fun finish() {
        if (finished) return
        out.println()
        out.println("SUMMARY (processor use is of one core; the first 3 seconds of each stretch are left out)")
        for ((state, all) in samples) {
            val list = all.drop(3).ifEmpty { all }
            val offsets = list.mapNotNull { it.soundOffsetMillis }.map { kotlin.math.abs(it) }
            out.println(
                "%-26s %5d s   shown %5.1f fps (worst second %.1f) of %.2f   worst gap %d ms   dropped %d   cpu %.0f%% (peak %.0f%%)   sound off by at most %s".format(
                    state, list.size, list.map { it.shownFps }.average(), list.minOf { it.shownFps }, list.last().streamFps,
                    list.maxOf { it.longestGapMillis }, list.sumOf { it.dropped }, list.map { it.cpuPercent }.average(),
                    list.maxOf { it.cpuPercent }, offsets.maxOrNull()?.let { "%.0f ms".format(it) } ?: "?",
                ),
            )
        }
        finished = true
        out.close()
    }

    private fun hardware(): List<String> = runCatching {
        val windows = System.getProperty("os.name").startsWith("Windows")
        val command = if (windows) {
            listOf(
                "powershell", "-NoProfile", "-Command",
                "(Get-CimInstance Win32_Processor).Name; Get-CimInstance Win32_VideoController | % { \$_.Name + ', driver ' + \$_.DriverVersion + ', ' + \$_.CurrentHorizontalResolution + 'x' + \$_.CurrentVerticalResolution + ' at ' + \$_.CurrentRefreshRate + ' Hz' }; " +
                    "'{0:N0} GB memory' -f ((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB)",
            )
        } else {
            listOf("sh", "-c", "grep -m1 'model name' /proc/cpuinfo | cut -d: -f2; lspci 2>/dev/null | grep -iE 'vga|3d|display' | cut -d: -f3; grep MemTotal /proc/meminfo; echo session: \$XDG_SESSION_TYPE")
        }
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val lines = process.inputStream.bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() }
        process.waitFor(5, TimeUnit.SECONDS)
        lines.take(8)
    }.getOrElse { listOf("could not be read (${it.message})") }

    private companion object {
        fun pickFile(folder: File?): File {
            val candidates = listOfNotNull(folder, programFolder(), File(System.getProperty("user.home")))
            for (candidate in candidates) {
                val file = File(candidate, "IPTV-Test-log.txt")
                val usable = runCatching {
                    candidate.mkdirs()
                    if (file.isFile) {
                        val previous = File(candidate, "IPTV-Test-log-previous.txt")
                        previous.delete()
                        file.renameTo(previous)
                    }
                    file.writeText("")
                }.isSuccess
                if (usable) return file
            }
            return File.createTempFile("IPTV-Test-log", ".txt")
        }
    }
}

/** The folder holding the program and channel.m3u, when this is the packaged app. */
fun programFolder(): File? {
    val folder = System.getProperty("jpackage.app-path")?.let(::File)?.parentFile ?: return null
    return if (folder.name == "bin") folder.parentFile else folder
}
