package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Torrents' Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val torrentsModule: Module = module {
    viewModelOf(::TorrentsViewModel)
}
