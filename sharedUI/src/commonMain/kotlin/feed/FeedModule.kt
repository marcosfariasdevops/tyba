package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.acceptArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.archiveOfferShown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The Feed's Koin module (ADR 0002): the ViewModels of its lists and of Upcoming, with the SavedStateHandle Koin hands each destination, and the seams over the settings, start-up and titles reload. */
val feedModule: Module = module {
    // why: factories, so a graph started again over other settings (each test's) never keeps the last one's
    factory<ArchiveOffer> {
        val prefs = get<PrefStore>()
        object : ArchiveOffer {
            override fun shown() = prefs.archiveOfferShown()

            override suspend fun accept() = prefs.acceptArchiveOffer()

            override suspend fun decline() = prefs.declineArchiveOffer()
        }
    }
    factory<FeedRefresher> {
        val startup = get<AppStartup>()
        FeedRefresher { startup.refreshAndReport(it) }
    }
    factory<TitlesOnScreen> {
        val titles = get<TitlesReload>()
        TitlesOnScreen { titles.onScreen(it) }
    }
    viewModel { FeedViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(Clock), get()) }
    viewModel { UpcomingViewModel(get(), get(), get(), get(), get(), get(), get(Clock), get()) }
}
