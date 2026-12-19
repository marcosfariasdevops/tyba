package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The tag page's Koin module (ADR 0002): its ViewModel, made for the tag its route names. */
val tagModule: Module = module {
    viewModel { params -> TagViewModel(get(), get(), get(), get(), get(), params.get()) }
}

/** The Koin parameters of the [TagViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
internal fun tagParameters(route: TagRoute): ParametersDefinition = { parametersOf(route) }
