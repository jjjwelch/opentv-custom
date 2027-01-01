/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.content

import app.opentv.desktop.DesktopDirs
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/** Settings kept in a plain text file of their own, in the app's data folder. */
class SharedPreferences private constructor(private val file: File) {
    private val values = Properties()

    init {
        if (file.isFile) runCatching { file.reader().use(values::load) }
    }

    @Synchronized fun contains(key: String): Boolean = values.getProperty(key) != null
    @Synchronized fun getString(key: String, default: String?): String? = values.getProperty(key) ?: default
    fun getInt(key: String, default: Int): Int = getString(key, null)?.toIntOrNull() ?: default
    fun getLong(key: String, default: Long): Long = getString(key, null)?.toLongOrNull() ?: default
    fun getFloat(key: String, default: Float): Float = getString(key, null)?.toFloatOrNull() ?: default
    fun getBoolean(key: String, default: Boolean): Boolean = getString(key, null)?.toBooleanStrictOrNull() ?: default
    fun getStringSet(key: String, default: Set<String>?): Set<String>? =
        getString(key, null)?.let { text -> if (text.isEmpty()) emptySet() else text.split(SEPARATOR).toSet() } ?: default

    fun edit(): Editor = Editor()

    inner class Editor {
        private val changes = LinkedHashMap<String, String?>()
        private var clearFirst = false

        fun putString(key: String, value: String?): Editor = apply { changes[key] = value }
        fun putInt(key: String, value: Int): Editor = putString(key, value.toString())
        fun putLong(key: String, value: Long): Editor = putString(key, value.toString())
        fun putFloat(key: String, value: Float): Editor = putString(key, value.toString())
        fun putBoolean(key: String, value: Boolean): Editor = putString(key, value.toString())
        fun putStringSet(key: String, value: Set<String>?): Editor = putString(key, value?.joinToString(SEPARATOR))
        fun remove(key: String): Editor = apply { changes[key] = null }
        fun clear(): Editor = apply { clearFirst = true }

        fun apply() {
            commit()
        }

        fun commit(): Boolean = synchronized(this@SharedPreferences) {
            if (clearFirst) values.clear()
            for ((key, value) in changes) if (value == null) values.remove(key) else values.setProperty(key, value)
            save()
        }
    }

    /** Written beside the old file and swapped in, so a crash can't leave half a file. */
    private fun save(): Boolean = runCatching {
        file.parentFile.mkdirs()
        val fresh = File(file.parentFile, file.name + ".new")
        fresh.writer().use { values.store(it, null) }
        Files.move(fresh.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }.isSuccess

    companion object {
        private const val SEPARATOR = "\u0001"
        private val opened = ConcurrentHashMap<String, SharedPreferences>()

        fun open(name: String): SharedPreferences =
            opened.getOrPut(name) { SharedPreferences(File(DesktopDirs.data, "settings/$name.properties")) }
    }
}
