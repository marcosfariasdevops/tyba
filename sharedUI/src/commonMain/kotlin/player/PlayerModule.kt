package io.gitlab.marcosfariasdev.tyba.sharedui.player

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The player's Koin module (ADR 0002): its ViewModel, which App holds while it runs, as the player is drawn outside the NavHost. */
val playerModule: Module = module {
    viewModelOf(::PlayerViewModel)
}
