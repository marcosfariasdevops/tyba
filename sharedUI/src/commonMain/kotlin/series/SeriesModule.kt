package io.gitlab.marcosfariasdev.tyba.sharedui.series

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The series page's Koin module (ADR 0002): its ViewModel, made for the series its route names, with the SavedStateHandle Koin hands each destination. */
val seriesModule: Module = module {
    // why: a lambda, not viewModelOf, so the file check's dispatcher keeps its default (Dispatchers.Default); a test passes its own
    viewModel { params -> SeriesViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(BackgroundScope), params.get(), get()) }
}

/** The Koin parameters of the [SeriesViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
internal fun seriesParameters(route: SeriesRoute): ParametersDefinition = { parametersOf(route) }
