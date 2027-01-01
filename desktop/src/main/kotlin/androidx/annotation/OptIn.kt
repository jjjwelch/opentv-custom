/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.annotation

import kotlin.reflect.KClass

@Retention(AnnotationRetention.BINARY)
annotation class OptIn(vararg val markerClass: KClass<out Annotation>)
