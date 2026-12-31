package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Tracking's Koin module (ADR 0002): its ViewModels, with the SavedStateHandle Koin hands each destination. */
val trackingModule: Module = module {
    viewModelOf(::TrackingViewModel)
    viewModelOf(::MyListsViewModel)
    viewModelOf(::SavedWorksViewModel)
}
