package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Browse's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands it. */
val browseModule: Module = module {
    viewModelOf(::BrowseViewModel)
}
