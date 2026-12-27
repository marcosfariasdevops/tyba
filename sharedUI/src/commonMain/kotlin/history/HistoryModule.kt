package io.gitlab.marcosfariasdev.tyba.sharedui.history

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** History's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val historyModule: Module = module {
    // why: a factory, so a graph started again over another PrefStore (each test's) never keeps the last one's
    factory<HistoryPaused> { HistoryPaused { get<PrefStore>().pref(HistoryPausedPref) } }
    viewModel { HistoryViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
}
