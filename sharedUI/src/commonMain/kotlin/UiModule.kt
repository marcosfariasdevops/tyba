package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.bookmarksModule
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.downloadsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The UI's Koin module (ADR 0002): the player's UI state over the controller, the platform's `PlayerPlatform` and the downloads, and each feature's
 * module with its ViewModels (docs/ui.md).
 */
val uiModule: Module = module {
    includes(historyModule, devicesModule, watchModule)
    includes(bookmarksModule)
    includes(downloadsModule)
    includes(libraryModule)
    includes(playlistsModule)
    includes(queueModule)
    includes(trackingModule)
    single { PlayerUi(get(), get(), get(), get()) }
}
