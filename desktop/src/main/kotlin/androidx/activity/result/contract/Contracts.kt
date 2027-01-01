/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.activity.result.contract

open class ActivityResultContract<I>

class ActivityResultContracts {
    class OpenDocument : ActivityResultContract<Array<String>>()
    class GetContent : ActivityResultContract<String>()
}
