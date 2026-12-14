package io.gitlab.marcosfariasdev.tyba.sharedui.history

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** History's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val historyModule: Module = module {
    // why: Library's pref until PrefStore (#943) takes its place
    single<HistoryPaused> { HistoryPaused { get<Library>().pref(HistoryPausedPref) } }
    viewModelOf(::HistoryViewModel)
}
