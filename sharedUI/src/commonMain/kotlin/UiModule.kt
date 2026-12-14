package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
<<<<<<< HEAD
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
=======
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
>>>>>>> origin/milestone/10-kmp-conventions
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The UI's Koin module (ADR 0002): the player's UI state over the controller, the platform's `PlayerPlatform` and the downloads, and each feature's
 * module with its ViewModels (docs/ui.md).
 */
val uiModule: Module = module {
<<<<<<< HEAD
    includes(historyModule, subscriptionsModule)
=======
    includes(historyModule, devicesModule, watchModule)
>>>>>>> origin/milestone/10-kmp-conventions
    single { PlayerUi(get(), get(), get(), get()) }
}
