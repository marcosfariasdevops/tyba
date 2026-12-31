package io.gitlab.marcosfariasdev.tyba.sharedui.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Library's Koin module (ADR 0002): the ViewModel of its two panes and the one of a type of media's page, with the SavedStateHandle Koin hands each destination, and what they read of the items kept. */
val libraryModule: Module = module {
    single { KeptMediaUseCase(get(), get(), get(), get(), get(DefaultDispatcher)) }
    viewModelOf(::LibraryViewModel)
    viewModelOf(::SuggestionsViewModel)
    viewModelOf(::ToLinkViewModel)
    viewModel { TelegramPageViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    // why: the page takes the type of media it is of, which Library passes as a Koin parameter
    viewModel { params -> MediaPageViewModel(params.get(), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
}
