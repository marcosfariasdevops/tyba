package io.gitlab.marcosfariasdev.tyba.sharedui.film

import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The film page's Koin module (ADR 0002): its ViewModel, made for the film its route names, with the SavedStateHandle Koin hands each destination. */
val filmModule: Module = module {
    viewModel { params -> FilmViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), params.get(), get()) }
}

/** The Koin parameters of the [FilmViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
internal fun filmParameters(route: FilmRoute): ParametersDefinition = { parametersOf(route) }
