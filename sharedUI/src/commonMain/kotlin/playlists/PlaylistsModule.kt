package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Playlists' Koin module (ADR 0002): the section's ViewModel and the smart playlist editor's. */
val playlistsModule: Module = module {
    viewModelOf(::PlaylistsViewModel)
    // why: the editor takes what it opens for, which its destination passes as a Koin parameter
    viewModel { params -> SmartPlaylistEditorViewModel(get(), get(), get(), params.get()) }
}
