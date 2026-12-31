package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.book.bookModule
import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.bookmarksModule
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browseModule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.coreUiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.downloadsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.extensionModule
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.feedModule
import io.gitlab.marcosfariasdev.tyba.sharedui.film.filmModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListOpening
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.itemDialogsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.mediaLinkModule
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.mihonModule
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.notificationModule
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.onboardingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerModule
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.SmartEditorStart
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueModule
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderOpen
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.comicReaderModule
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.remotePlaylistModule
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.settingsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.tagModule
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.telegramScreensModule
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.torrentsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.reflect.KClass

/**
 * The types the shared destinations pass to Koin when they make a ViewModel, for the platform modules' Koin checks: the entry's
 * SavedStateHandle, a pushed page's route, and what the smart playlist editor, the save-to-playlist picker, the comic reader, the channel list,
 * a media page and a tracker's Client ID page open with.
 */
// why: one list for the three verify() checks, so the routes stay internal to sharedUI
val uiParameterTypes: List<KClass<*>> = listOf(
    SavedStateHandle::class, ChannelRoute::class, SeriesRoute::class, FilmRoute::class, MediaLinkRoute::class, RemotePlaylistRoute::class, TagRoute::class, JointMediaRoute::class,
    TranslationHistoryRoute::class,
    SmartEditorStart::class, PlayItem::class, ReaderOpen::class, ChannelListOpening::class, FeedKind::class, TrackerService::class,
)

/**
 * The UI's Koin module (ADR 0002): the player's UI state over watch together, the controller, the platform's `PlayerPlatform` and the downloads,
 * the app shell's module, the shared use cases ([coreUiModule]), the item dialogs ([itemDialogsModule]) and each feature's
 * module with its ViewModels (docs/ui.md).
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance (PlayerUi) in the module's definition, and each test builds a graph
val uiModule: Module get() = module {
    includes(appModule, coreUiModule, itemDialogsModule, historyModule, devicesModule, watchModule, browseModule, extensionModule, bookmarksModule, downloadsModule, libraryModule, playlistsModule, queueModule, trackingModule, feedModule, filmModule, mediaLinkModule, mihonModule, onboardingModule, notificationModule, remotePlaylistModule, seriesModule, tagModule, telegramScreensModule, torrentsModule, settingsModule, subscriptionsModule, bookModule, comicReaderModule, playerModule)
    single { PlayerUi(get(), get(), get(), get()) }
}
