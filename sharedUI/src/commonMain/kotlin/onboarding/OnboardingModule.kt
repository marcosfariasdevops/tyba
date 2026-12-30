package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The introduction's Koin module (ADR 0002): its ViewModel and those of its steps. */
val onboardingModule: Module = module {
    viewModelOf(::FirstRunViewModel)
    viewModelOf(::SourcesViewModel)
    // why: the background scope is a qualified definition, which viewModelOf cannot tell apart
    viewModel { OnDeviceViewModel(get(), get(), get(), get(), get(), get(BackgroundScope)) }
}
