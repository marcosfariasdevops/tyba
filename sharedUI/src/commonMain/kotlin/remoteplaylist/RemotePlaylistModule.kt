package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The source playlist page's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val remotePlaylistModule: Module = module {
    viewModelOf(::RemotePlaylistViewModel)
}
