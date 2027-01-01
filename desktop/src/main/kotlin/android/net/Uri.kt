/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.net

import java.io.File
import java.net.URI

class Uri private constructor(private val text: String) {
    private val parsed: URI? = runCatching { URI(text) }.getOrNull()

    val scheme: String? get() = parsed?.scheme ?: text.substringBefore("://", "").ifEmpty { null }
    val host: String?
        get() = parsed?.host ?: text.substringAfter("://", "").substringBefore('/').substringAfterLast('@').substringBefore(':').ifEmpty { null }
    val path: String?
        get() = parsed?.path ?: text.substringAfter("://", "").substringAfter('/', "").substringBefore('?').let { "/$it" }
    val lastPathSegment: String? get() = path?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null }

    override fun toString(): String = text
    override fun equals(other: Any?): Boolean = other is Uri && other.text == text
    override fun hashCode(): Int = text.hashCode()

    companion object {
        fun parse(text: String): Uri = Uri(text)
        fun fromFile(file: File): Uri = Uri(file.toURI().toString())
    }
}
