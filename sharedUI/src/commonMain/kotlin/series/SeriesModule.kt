package io.gitlab.marcosfariasdev.tyba.sharedui.series

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The series page's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val seriesModule: Module = module {
    viewModelOf(::SeriesViewModel)
}
