package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The introduction's Koin module (ADR 0002): its ViewModel and those of its steps. */
val onboardingModule: Module = module {
    viewModelOf(::FirstRunViewModel)
    viewModelOf(::SourcesViewModel)
    viewModelOf(::OnDeviceViewModel)
}
