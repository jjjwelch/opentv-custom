/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.graphics

object Color {
    const val TRANSPARENT = 0
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = -1
}

class Bitmap private constructor(val width: Int, val height: Int, val pixels: IntArray) {
    enum class Config { ARGB_8888 }

    fun setPixels(source: IntArray, offset: Int, stride: Int, x: Int, y: Int, width: Int, height: Int) {
        for (row in 0 until height) System.arraycopy(source, offset + row * stride, pixels, (y + row) * this.width + x, width)
    }

    companion object {
        fun createBitmap(width: Int, height: Int, config: Config): Bitmap = Bitmap(width, height, IntArray(width * height))
        fun createBitmap(pixels: IntArray, width: Int, height: Int, config: Config): Bitmap = Bitmap(width, height, pixels.copyOf())
    }
}
