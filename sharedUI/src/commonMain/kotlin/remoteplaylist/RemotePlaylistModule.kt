package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The source playlist page's Koin module (ADR 0002): its ViewModel, made for the playlist its route names. */
val remotePlaylistModule: Module = module {
    viewModel { params -> RemotePlaylistViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), params.get()) }
}

/** The Koin parameters of the [RemotePlaylistViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
internal fun remotePlaylistParameters(route: RemotePlaylistRoute): ParametersDefinition = { parametersOf(route) }
