/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package androidx.lifecycle.viewmodel.compose

import android.app.Application
import android.app.DesktopApplication
import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import kotlin.reflect.KClass

/** Builds the shared view models, which are all given the application. */
@PublishedApi
internal object ApplicationViewModels : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T =
        modelClass.java.getConstructor(Application::class.java).newInstance(DesktopApplication) as T
}

@Composable
inline fun <reified T : ViewModel> viewModel(): T = viewModel(modelClass = T::class, factory = ApplicationViewModels)
