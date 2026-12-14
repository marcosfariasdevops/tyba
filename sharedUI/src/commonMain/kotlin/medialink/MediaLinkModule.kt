package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The media link page's Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val mediaLinkModule: Module = module {
    viewModelOf(::MediaLinkViewModel)
}
