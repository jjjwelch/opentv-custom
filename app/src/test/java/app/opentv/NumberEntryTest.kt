/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv

import androidx.compose.ui.input.key.Key
import app.opentv.ui.appendDigit
import app.opentv.ui.keyToDigit
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NumberEntryTest {
    @Test
    fun `digits build up to four and no further`() {
        assertThat("12345".fold("") { entry, digit -> appendDigit(entry, digit) }).isEqualTo("1234")
    }

    @Test
    fun `both rows of number keys count and other keys do not`() {
        assertThat(keyToDigit(Key.Seven)).isEqualTo('7')
        assertThat(keyToDigit(Key.NumPad0)).isEqualTo('0')
        assertThat(keyToDigit(Key.DirectionUp)).isNull()
    }
}
