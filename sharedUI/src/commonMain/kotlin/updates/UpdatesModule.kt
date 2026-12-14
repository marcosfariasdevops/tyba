package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Updates' Koin module (ADR 0002): its ViewModel. */
val updatesModule: Module = module {
    viewModelOf(::UpdatesViewModel)
}
