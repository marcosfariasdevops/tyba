package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Bookmarks' Koin module (ADR 0002): its ViewModel over the BookmarkRepository, with the SavedStateHandle Koin hands each destination. */
val bookmarksModule: Module = module {
    viewModelOf(::BookmarksViewModel)
}
