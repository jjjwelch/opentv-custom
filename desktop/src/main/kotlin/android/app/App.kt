/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.app

import android.content.Context
import android.view.Window

/** The whole running program. */
object DesktopApplication : Application()

open class Application : Context() {
    override val applicationContext: Context get() = this
}

/** The main window. */
open class Activity(private val close: () -> Unit, private val restart: () -> Unit) : Context() {
    override val applicationContext: Context get() = DesktopApplication
    val window = Window()

    fun finish() = close()

    /** Draws everything again, for a change of language. */
    fun recreate() = restart()
}
