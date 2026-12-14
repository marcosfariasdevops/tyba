package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The app shell's Koin module (ADR 0002): its ViewModel and the parts handoff runs over. */
val appModule: Module = module {
    // why: the clock is a qualified definition, which viewModelOf cannot pick
    factory { HandoffParts(get(), get(), get(), get(Clock)) }
    viewModel { AppViewModel(get(), get(), get(), get()) }
}
