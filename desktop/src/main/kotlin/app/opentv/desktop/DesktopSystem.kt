/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import java.io.File
import java.io.PrintWriter
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Timer
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.timer

/** Where the app keeps its things: the usual place for each system, or IPTV_DATA if that is set. */
object DesktopDirs {
    val data: File = (
        System.getProperty("iptv.data") ?: System.getenv("IPTV_DATA")
        )?.let(::File) ?: when {
        Platform.isWindows() -> File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "IPTV")
        else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.local/share"), "iptv")
    }
    val cache: File = File(data, "cache")

    init {
        cache.mkdirs()
    }
}

/** The folder the program itself was unpacked to, where the person can lay files for it; null in development. */
val programFolder: File? by lazy {
    val folder = System.getProperty("jpackage.app-path")?.let(::File)?.parentFile
    if (folder?.name == "bin") folder.parentFile else folder
}

/**
 * Channel logos for a playlist made for the Android app, which names pictures in that app's own
 * folder on the television. Here they come from a "logos" folder beside the program or, failing
 * that, from the addresses in logo_downloads.txt (a name, a tab and an address on each line).
 */
object DesktopLogos {
    private const val ON_TELEVISION = "file:///sdcard/Android/data/app.opentv/files/"

    private val addresses: Map<String, String> by lazy {
        runCatching {
            File(programFolder, "logo_downloads.txt").readLines().filter { '\t' in it }
                .associate { it.substringBefore('\t').trim() to it.substringAfter('\t').trim() }
        }.getOrDefault(emptyMap())
    }
    private val found = ConcurrentHashMap<String, Any>()

    fun find(logo: String): Any {
        if (!logo.startsWith(ON_TELEVISION)) return logo
        return found.getOrPut(logo) {
            val name = logo.removePrefix(ON_TELEVISION)
            File(programFolder, "logos/$name").takeIf { programFolder != null && it.isFile } ?: addresses[name] ?: logo
        }
    }
}

/** log.txt in the data folder: this run's, with the run before it beside it. */
object DesktopLog {
    val file = File(DesktopDirs.data, "log.txt")
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val out: PrintWriter? = runCatching {
        if (file.exists()) file.copyTo(File(file.parentFile, "log-before.txt"), overwrite = true)
        PrintWriter(file.bufferedWriter(), true)
    }.getOrNull()
    private var lines = 0

    @Synchronized
    fun write(text: String, error: Throwable? = null): Int {
        // A stream that complains all evening must not fill the disk.
        if (lines++ > 20_000) return 0
        // Addresses can carry a login, so they stay out of the log.
        val line = "${LocalDateTime.now().format(time)} ${ADDRESS.replace(text, "$1…")}"
        out?.println(line)
        error?.let { e -> out?.println(ADDRESS.replace(e.stackTraceToString(), "$1…")) }
        return 0
    }

    private val ADDRESS = Regex("(https?://[^/\\s'\"]+/)[^\\s'\"]+")
}

/** Keeps the screen from going dark while something is playing. */
object DesktopAwake {
    private interface Kernel32 : Library {
        fun SetThreadExecutionState(flags: Int): Int
    }

    private val kernel: Kernel32? by lazy { runCatching { Native.load("kernel32", Kernel32::class.java) }.getOrNull() }
    private var linuxTimer: Timer? = null

    fun hold(owner: Any) {
        if (Platform.isWindows()) {
            // "From now on", "the system" and "the display".
            kernel?.SetThreadExecutionState(0x80000000.toInt() or 0x1 or 0x2)
        } else if (linuxTimer == null) {
            linuxTimer = timer("awake", daemon = true, period = 50_000) {
                runCatching { ProcessBuilder("xdg-screensaver", "reset").start() }
            }
        }
    }

    fun release(owner: Any) {
        if (Platform.isWindows()) kernel?.SetThreadExecutionState(0x80000000.toInt())
        linuxTimer?.cancel()
        linuxTimer = null
    }
}

/** What the computer is connected through, as far as the name of the connection tells. */
object DesktopConnectivity : ConnectivityManager {
    override val activeNetwork: Any?
        get() = runCatching {
            // Nothing is sent: this only asks which connection would be used.
            DatagramSocket().use { socket ->
                socket.connect(InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1)), 53)
                NetworkInterface.getByInetAddress(socket.localAddress)
            }
        }.getOrNull()

    override fun getNetworkCapabilities(network: Any?): NetworkCapabilities? {
        val via = network as? NetworkInterface ?: return null
        val name = "${via.name} ${via.displayName}".lowercase()
        return object : NetworkCapabilities {
            override fun hasCapability(capability: Int): Boolean = true
            override fun hasTransport(transport: Int): Boolean = when (transport) {
                NetworkCapabilities.TRANSPORT_VPN -> listOf("tun", "tap", "wireguard", "vpn", "wg0", "ppp").any { it in name }
                NetworkCapabilities.TRANSPORT_WIFI -> listOf("wl", "wi-fi", "wifi", "wireless").any { it in name }
                NetworkCapabilities.TRANSPORT_ETHERNET -> name.startsWith("e") && "wi" !in name
                else -> false
            }
        }
    }
}
