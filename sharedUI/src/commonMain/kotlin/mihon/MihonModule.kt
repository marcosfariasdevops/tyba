package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The Mihon import dialog's Koin module (ADR 0002): its ViewModel. */
val mihonModule: Module = module {
    viewModelOf(::MihonImportViewModel)
}
