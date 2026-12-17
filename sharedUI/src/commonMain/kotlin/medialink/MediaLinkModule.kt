package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The media link page's Koin module (ADR 0002): its ViewModel, made for the link its route names, with the SavedStateHandle Koin hands each destination, and the pickers'. */
val mediaLinkModule: Module = module {
    viewModel { params -> MediaLinkViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), params.get(), get()) }
    viewModelOf(::MediaLinkPickerViewModel)
}

/** The Koin parameters of the [MediaLinkViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
internal fun mediaLinkParameters(route: MediaLinkRoute): ParametersDefinition = { parametersOf(route) }
