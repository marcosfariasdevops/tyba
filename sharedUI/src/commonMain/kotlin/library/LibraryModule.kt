package io.gitlab.marcosfariasdev.tyba.sharedui.library

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Library's Koin module (ADR 0002): the ViewModel of its two panes, with the SavedStateHandle Koin hands each destination. */
val libraryModule: Module = module {
    viewModelOf(::LibraryViewModel)
}
