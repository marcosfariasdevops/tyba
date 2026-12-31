package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The comic reader's Koin module (ADR 0002): its ViewModel, one per opened chapter. */
val comicReaderModule: Module = module {
    // why: the ViewModel takes the background scope, a qualified definition, and the chapter its destination opens, which it passes as a Koin parameter
    viewModel { params -> ReaderViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(BackgroundScope), get(), get(), params.get()) }
}
