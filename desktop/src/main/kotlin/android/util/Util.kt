/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.util

import app.opentv.desktop.DesktopLog
import org.xmlpull.v1.XmlPullParser

object Log {
    fun d(tag: String, text: String): Int = 0
    fun i(tag: String, text: String): Int = DesktopLog.write("$tag: $text")
    fun w(tag: String, text: String, error: Throwable? = null): Int = DesktopLog.write("$tag: $text", error)
    fun e(tag: String, text: String, error: Throwable? = null): Int = DesktopLog.write("$tag: $text", error)
}

object Xml {
    fun newPullParser(): XmlPullParser = org.kxml2.io.KXmlParser()
}
