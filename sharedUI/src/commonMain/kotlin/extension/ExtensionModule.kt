package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The extensions' Koin module (ADR 0002): Settings › Sources & extensions' ViewModel, with the SavedStateHandle Koin hands each destination. */
val extensionModule: Module = module {
    viewModelOf(::ExtensionsViewModel)
}
