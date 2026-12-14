package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import org.koin.core.module.Module
import org.koin.dsl.module

/** The UI's Koin module (ADR 0002): the player's UI state over the controller, the platform's `PlayerPlatform` and the downloads. */
val uiModule: Module = module {
    single { PlayerUi(get(), get(), get(), get()) }
}
