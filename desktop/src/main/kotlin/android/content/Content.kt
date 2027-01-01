/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
/*
 * Small desktop stand-ins for the Android classes the shared screens mention, so that the very same
 * source files build for both. Each does the desktop equivalent, or nothing where there isn't one.
 */
package android.content

import android.content.pm.PackageManager
import android.net.Uri
import app.opentv.desktop.DesktopDirs
import app.opentv.desktop.DesktopStrings
import java.io.File
import java.io.InputStream

abstract class Context {
    abstract val applicationContext: Context
    val packageName: String get() = "app.opentv"
    val packageManager: PackageManager = PackageManager
    val contentResolver: ContentResolver = ContentResolver()
    val cacheDir: File get() = DesktopDirs.cache
    val filesDir: File get() = DesktopDirs.data

    fun getString(id: Int): String = DesktopStrings.get(id)
    fun getString(id: Int, vararg args: Any?): String = DesktopStrings.get(id, *args)
    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = SharedPreferences.open(name)
    fun getSystemService(name: String): Any? = when (name) {
        CLIPBOARD_SERVICE -> ClipboardManager
        CONNECTIVITY_SERVICE -> app.opentv.desktop.DesktopConnectivity
        else -> null
    }

    fun startActivity(intent: Intent) {
        val address = intent.data?.toString() ?: throw ActivityNotFoundException()
        java.awt.Desktop.getDesktop().browse(java.net.URI(address))
    }

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
        const val CONNECTIVITY_SERVICE = "connectivity"
    }
}

open class ContextWrapper(val baseContext: Context) : Context() {
    override val applicationContext: Context get() = baseContext.applicationContext
}

class ActivityNotFoundException : RuntimeException()

class Intent(val action: String? = null, var data: Uri? = null) {
    var type: String? = null
    var flags: Int = 0

    fun addFlags(more: Int): Intent = apply { flags = flags or more }
    fun addCategory(category: String): Intent = this
    fun putExtra(name: String, value: Any?): Intent = this

    companion object {
        const val ACTION_VIEW = "view"
        const val ACTION_OPEN_DOCUMENT = "open-document"
        const val ACTION_GET_CONTENT = "get-content"
        const val CATEGORY_OPENABLE = "openable"
        const val EXTRA_MIME_TYPES = "mime-types"
        const val FLAG_ACTIVITY_NEW_TASK = 1
        const val FLAG_GRANT_READ_URI_PERMISSION = 2
    }
}

class ContentResolver {
    fun takePersistableUriPermission(uri: Uri, flags: Int) = Unit
    fun getType(uri: Uri): String? = null
    fun openInputStream(uri: Uri): InputStream? = uri.path?.let { File(it).inputStream() }

    /** Only ever asked for a file's name. */
    fun query(uri: Uri, columns: Array<String>, where: String?, args: Array<String>?, order: String?): Cursor? =
        uri.lastPathSegment?.let(::Cursor)
}

class Cursor(private val value: String) : java.io.Closeable {
    fun moveToFirst(): Boolean = true
    fun getString(column: Int): String? = value
    override fun close() = Unit
}

object ClipboardManager {
    val primaryClip: ClipData?
        get() = runCatching {
            java.awt.Toolkit.getDefaultToolkit().systemClipboard
                .getData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
        }.getOrNull()?.let(::ClipData)
}

class ClipData(private val text: String) {
    val itemCount: Int get() = 1
    fun getItemAt(index: Int): Item? = Item(text)

    class Item(private val text: String) {
        fun coerceToText(context: Context): CharSequence? = text
    }
}
