package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.book.bookModule
import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.bookmarksModule
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browseModule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.coreUiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.downloadsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.extensionModule
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.feedModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.itemDialogsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.mediaLinkModule
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.mihonModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerModule
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueModule
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.comicReaderModule
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.remotePlaylistModule
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.settingsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.tagModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.updatesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The UI's Koin module (ADR 0002): the player's UI state over watch together, the controller, the platform's `PlayerPlatform` and the downloads,
 * the app shell's module, the shared use cases ([coreUiModule]), the item dialogs ([itemDialogsModule]) and each feature's
 * module with its ViewModels (docs/ui.md).
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance (PlayerUi) in the module's definition, and each test builds a graph
val uiModule: Module get() = module {
    includes(appModule, coreUiModule, itemDialogsModule, historyModule, devicesModule, watchModule, browseModule, extensionModule, bookmarksModule, downloadsModule, libraryModule, playlistsModule, queueModule, trackingModule, feedModule, updatesModule, mediaLinkModule, mihonModule, remotePlaylistModule, seriesModule, tagModule, settingsModule, subscriptionsModule, bookModule, comicReaderModule, playerModule)
    single { PlayerUi(get(), get(), get(), get()) }
}
