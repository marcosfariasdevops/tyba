package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Watch together's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination; the session itself is sharedLogic's `watchModule`. */
val watchModule: Module = module {
    viewModelOf(::WatchTogetherViewModel)
}
