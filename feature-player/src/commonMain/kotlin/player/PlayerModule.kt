package io.gitlab.marcosfariasdev.tyba.sharedui.player

import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The player's Koin module (ADR 0002): its ViewModel, which App holds while it runs, as the player is drawn outside NavDisplay, and its up next ([UpNextUseCase]). */
val playerModule: Module = module {
    factoryOf(::UpNextUseCase)
    viewModelOf(::PlayerViewModel)
}
