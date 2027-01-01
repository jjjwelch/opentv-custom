/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants

data class Programme(val start: Long, val stop: Long, val title: String, val description: String)

data class Row(val name: String, val number: String, val programmes: List<Programme>, val playable: Boolean)

/** The one channel this test plays, read from channel.m3u. */
data class TestChannel(val name: String, val number: String, val tvgId: String, val url: String)

private const val GUIDE_URL = "https://raw.githubusercontent.com/jjjwelch/opentv-custom/epg/guide.xml.gz"

/** channel.m3u next to the program, or in the folder it was started from. */
fun findChannel(): TestChannel? {
    val exe = System.getProperty("jpackage.app-path")?.let(::File)
    val folders = listOfNotNull(exe?.parentFile, exe?.parentFile?.parentFile, File(".").absoluteFile)
    val file = folders.map { File(it, "channel.m3u") }.firstOrNull { it.isFile } ?: return null
    val lines = file.readLines().map { it.trim() }.filter { it.isNotEmpty() }
    val info = lines.firstOrNull { it.startsWith("#EXTINF") }.orEmpty()
    val url = lines.firstOrNull { !it.startsWith("#") } ?: return null
    fun attribute(name: String) = Regex("$name=\"([^\"]*)\"").find(info)?.groupValues?.get(1).orEmpty()
    return TestChannel(info.substringAfterLast(',').ifBlank { "Channel" }, attribute("tvg-chno"), attribute("tvg-id"), url)
}

private class FeedChannel(val id: String) {
    var name = id
    val programmes = ArrayList<Programme>()
}

/** Downloads the guide and picks out the test channel and its Pluto neighbors. */
fun loadGuide(channel: TestChannel, now: Long): List<Row> {
    val request = HttpRequest.newBuilder(URI(GUIDE_URL)).timeout(Duration.ofSeconds(60)).build()
    val response = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
        .send(request, HttpResponse.BodyHandlers.ofInputStream())
    check(response.statusCode() == 200) { "the guide answered ${response.statusCode()}" }
    val feed = LinkedHashMap<String, FeedChannel>()
    val from = now - 3_600_000L
    val until = now + 24 * 3_600_000L
    GZIPInputStream(response.body()).use { input ->
        val factory = XMLInputFactory.newFactory().apply {
            setProperty(XMLInputFactory.IS_COALESCING, true)
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
        }
        val xml = factory.createXMLStreamReader(input, "UTF-8")
        var current: FeedChannel? = null
        var start = 0L
        var stop = 0L
        var title = ""
        var description = ""
        while (xml.hasNext()) {
            when (xml.next()) {
                XMLStreamConstants.START_ELEMENT -> when (xml.localName) {
                    "channel" -> current = xml.getAttributeValue(null, "id").let { id -> feed.getOrPut(id) { FeedChannel(id) } }
                    "display-name" -> current?.name = xml.elementText
                    "programme" -> {
                        current = feed[xml.getAttributeValue(null, "channel")]
                        start = time(xml.getAttributeValue(null, "start"))
                        stop = time(xml.getAttributeValue(null, "stop"))
                        title = ""
                        description = ""
                    }
                    "title" -> title = xml.elementText
                    "desc" -> description = xml.elementText
                }
                XMLStreamConstants.END_ELEMENT -> if (xml.localName == "programme" && stop > from && start < until) {
                    current?.programmes?.add(Programme(start, stop, title, description))
                }
            }
        }
    }
    val own = feed.values.firstOrNull { it.id == channel.tvgId || it.id.length > 8 && it.id in channel.url }
    return feed.values
        .filter { it === own || "Pluto" in it.name }
        .map { f ->
            Row(
                name = if (f === own) channel.name else f.name,
                number = if (f === own) channel.number else "",
                programmes = f.programmes.sortedBy { it.start },
                playable = f === own,
            )
        }
        .ifEmpty { listOf(channelOnly(channel)) }
}

fun channelOnly(channel: TestChannel) = Row(channel.name, channel.number, emptyList(), playable = true)

private val xmltvTime = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")

private fun time(value: String?): Long =
    runCatching { OffsetDateTime.parse(value, xmltvTime).toInstant().toEpochMilli() }.getOrDefault(0L)
