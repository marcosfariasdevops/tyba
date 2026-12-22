package io.gitlab.marcosfariasdev.tyba.sharedui.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The book reader's Koin module (ADR 0002): its ViewModel, made for the book it opens. */
val bookModule: Module = module {
    // why: the reader takes the book it opens for, a Koin parameter from its destination, and the IO dispatcher and the background scope, which are qualified
    viewModel { params -> BookReaderViewModel(params.get(), get(), get(), get(), get(), get(), get(), get(), get(), get(IoDispatcher), get(BackgroundScope), get(), get()) }
}

/** The Koin parameters of the [BookReaderViewModel] of [item]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
fun bookReaderParameters(item: PlayItem): ParametersDefinition = { parametersOf(item) }
