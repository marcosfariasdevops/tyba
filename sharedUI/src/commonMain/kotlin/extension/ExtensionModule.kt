package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The extensions' Koin module (ADR 0002): Settings › Sources & extensions' ViewModel, with the SavedStateHandle Koin hands each destination. */
val extensionModule: Module = module {
    viewModelOf(::ExtensionsViewModel)
    viewModel { ExtensionHealthViewModel(get(), get(), get(), get(Clock)) }
}
