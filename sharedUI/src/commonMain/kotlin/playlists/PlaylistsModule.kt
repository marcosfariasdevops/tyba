package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Playlists' Koin module (ADR 0002): the section's ViewModel, the smart playlist editor's and the save-to-playlist picker's. */
val playlistsModule: Module = module {
    viewModelOf(::PlaylistsViewModel)
    // why: the editor and the picker take what they open for, which their destination passes as a Koin parameter
    viewModel { params -> SmartPlaylistEditorViewModel(get(), get(), get(), params.get()) }
    viewModel { params -> SaveToPlaylistViewModel(get(), get(), params.get()) }
}
