package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * The Koin module of the dialogs an item's menu, card or post opens as destinations of their own (ADR 0002): the thumbnail chooser, the
 * channel list and the save-to-playlist picker, each with its ViewModel, and how the chooser loads a variant's image.
 */
val itemDialogsModule: Module = module {
    factory { httpThumbnailFetcher(get()) }
    viewModelOf(::ThumbnailVariantsViewModel)
    viewModelOf(::ChannelListViewModel)
    viewModelOf(::SaveToPlaylistViewModel)
}
