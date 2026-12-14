package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Watch together's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val watchModule: Module = module {
    // why: the watch session lives on Library until its split goes on, and a factory, so a graph started again over another Library (each test's) never keeps the last one's. The device sync it names the device with is devicesModule's
    factory { get<Library>().watchTogether }
    viewModelOf(::WatchTogetherViewModel)
}
