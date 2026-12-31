package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Queue's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val queueModule: Module = module {
    viewModelOf(::QueueViewModel)
}
