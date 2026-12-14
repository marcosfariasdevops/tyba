package io.gitlab.marcosfariasdev.tyba.sharedui.series

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The series page's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val seriesModule: Module = module {
    // why: a lambda, not viewModelOf, so the file check's dispatcher keeps its default (Dispatchers.Default); a test passes its own
    viewModel { SeriesViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
