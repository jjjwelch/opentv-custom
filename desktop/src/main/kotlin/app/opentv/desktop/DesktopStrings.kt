/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.desktop

import app.opentv.R
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** The Android app's own texts and translations, read from its resource files. */
object DesktopStrings {
    private class Texts(val single: Map<String, String>, val plural: Map<String, Map<String, String>>)

    private val english = read("values")!!
    @Volatile private var translated: Texts? = null

    /** Blank follows the computer's language. */
    fun useLanguage(tag: String) {
        val locale = if (tag.isBlank()) SYSTEM else Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        translated = if (locale.language == "en") null else read("values-${locale.language}")
    }

    private val SYSTEM: Locale = Locale.getDefault()

    fun name(id: Int): String = R.names[id]

    fun get(id: Int): String {
        val name = name(id)
        return translated?.single?.get(name) ?: OWN[name] ?: english.single[name] ?: name
    }

    fun get(id: Int, vararg args: Any?): String = if (args.isEmpty()) get(id) else String.format(Locale.getDefault(), get(id), *args)

    fun plural(id: Int, count: Int, vararg args: Any?): String {
        val name = name(id)
        val forms = translated?.plural?.get(name) ?: english.plural.getValue(name)
        val form = (if (count == 1) forms["one"] else null) ?: forms.getValue("other")
        return if (args.isEmpty()) form else String.format(Locale.getDefault(), form, *args)
    }

    /** Where the Android app's words only make sense on a television. */
    private val OWN = mapOf(
        "exit_body" to "The app will close.",
        "pairing_type_on_tv" to "Type it here instead",
        "pairing_setup_desc" to english.single.getValue("pairing_setup_desc").replace("this television", "this computer"),
        "webmanager_desc" to english.single.getValue("webmanager_desc").replace("this TV", "this computer"),
        "webmanager_local_only" to english.single.getValue("webmanager_local_only").replace("this television", "this computer"),
    )

    private fun read(folder: String): Texts? {
        val stream = DesktopStrings::class.java.getResourceAsStream("/android/$folder/strings.xml") ?: return null
        val root = stream.use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it) }.documentElement
        fun elements(parent: Element, tag: String): List<Element> {
            val nodes = parent.getElementsByTagName(tag)
            return List(nodes.length) { nodes.item(it) as Element }
        }
        return Texts(
            elements(root, "string").associate { it.getAttribute("name") to plain(it.textContent) },
            elements(root, "plurals").associate { set ->
                set.getAttribute("name") to elements(set, "item").associate { it.getAttribute("quantity") to plain(it.textContent) }
            },
        )
    }

    /** Undoes the escaping Android's resource files use. */
    private fun plain(raw: String): String {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        val body = if (text.length >= 2 && text.startsWith('"') && text.endsWith('"')) text.substring(1, text.length - 1) else text
        val out = StringBuilder()
        var i = 0
        while (i < body.length) {
            val c = body[i]
            if (c != '\\' || i + 1 >= body.length) {
                out.append(c)
                i++
                continue
            }
            when (val next = body[i + 1]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'u' -> {
                    out.append(body.substring(i + 2, i + 6).toInt(16).toChar())
                    i += 4
                }
                else -> out.append(next)
            }
            i += 2
        }
        return out.toString()
    }
}
