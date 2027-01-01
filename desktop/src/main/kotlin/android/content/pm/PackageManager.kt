/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package android.content.pm

import android.content.Intent

object PackageManager {
    const val FEATURE_PICTURE_IN_PICTURE = "picture-in-picture"
    const val MATCH_DEFAULT_ONLY = 0

    fun hasSystemFeature(name: String): Boolean = false

    /** The desktop always has a file chooser, which is all this is asked about. */
    fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo> =
        listOf(ResolveInfo(ActivityInfo("desktop", "FileChooser")))
}

class ResolveInfo(val activityInfo: ActivityInfo?)

class ActivityInfo(val packageName: String?, val name: String?)
