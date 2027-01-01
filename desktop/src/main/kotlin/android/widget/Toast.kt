/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.widget

import android.content.Context
import app.opentv.desktop.DesktopMessages

class Toast private constructor(private val text: String, private val long: Boolean) {
    fun show() = DesktopMessages.show(text, if (long) 3_500 else 2_000)

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1

        fun makeText(context: Context, text: CharSequence, length: Int): Toast = Toast(text.toString(), length == LENGTH_LONG)
        fun makeText(context: Context, text: Int, length: Int): Toast = makeText(context, context.getString(text), length)
    }
}
