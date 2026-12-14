package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.acceptArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.archiveOfferShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The Feed's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination, and the seams over what Library still holds. */
val feedModule: Module = module {
    // why: factories, so a graph started again over another Library (each test's) never keeps the last one's
    factory<ArchiveOffer> {
        val library = get<Library>()
        object : ArchiveOffer {
            override fun shown() = library.prefs.archiveOfferShown()

            override suspend fun accept() = library.prefs.acceptArchiveOffer()

            override suspend fun decline() = library.prefs.declineArchiveOffer()
        }
    }
    factory<FeedRefresher> {
        val library = get<Library>()
        FeedRefresher { library.startup.refreshAndReport(it) }
    }
    factory<TitlesOnScreen> {
        val library = get<Library>()
        TitlesOnScreen { library.titles.onScreen(it) }
    }
    viewModelOf(::FeedViewModel)
}
