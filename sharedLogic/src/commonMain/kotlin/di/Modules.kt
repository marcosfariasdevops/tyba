package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.RoomChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RoomGroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.RoomPlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.RoomSubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The data layer's repositories, one per domain, each the single source of truth for its tables (ADR 0002). The feed cluster (channels,
 * subscriptions, feed, groups, playlists) is built here from its own dependencies and `Library` hands out these instances; the other
 * domains still live on the platform's `Library` while the split from it goes on, so a repository taken from Koin and one reached through
 * `Library` are the same.
 */
public val repositoryModule: Module = module {
    single<HistoryRepository> { get<Library>().history }
    single<BrowseRepository> { get<Library>().browse }
    single<ExtensionRepository> { get<Library>().extensions }
    single<SeriesRepository> { get<Library>().seriesRepository }
    single<BookmarkRepository> { get<Library>().bookmarkRepository }
    single<LocalBookRepository> { get<Library>().localBooks }
    single<QueueRepository> { get<Library>().queueRepository }
    single<MediaLinkRepository> { get<Library>().mediaLinkRepository }
    single<TrackingRepository> { get<Library>().tracking }
    single<UpdatesRepository> { get<Library>().updates }
    single<BackupRepository> { get<Library>().backup }
    single<StreamRepository> { get<Library>().streams }
    single<ArtworkRepository> { get<Library>().artwork }
    single<SourceCalls> { get<Library>().sourceCalls }
    single<ContentGatekeeper> { get<Library>().gatekeeper }
    single<ThisDevice> { get<Library>().thisDevice }
    single<Copies> { get<Library>().copies }
    single { RefreshState() }
    // why: Refresh still takes Library (device sync, updates, media links and series are other slices) and newLibrary takes the five repositories
    // below lazily, so the graph builds Library and these without either waiting on the other
    single { Refresh(get(), get()) }
    single { FeedWrites(get(), get(), get(), get(Clock)) }
    single { FeedReads(get(), get(), get(), get()) }
    single<ChannelRepository> { RoomChannelRepository(get(), get(), get(), get(), get(), get(), get(Clock)) }
    single<GroupRepository> { RoomGroupRepository(get(), get(), get(), get(), get(), get(BackgroundScope), get(Clock)) }
    single<FeedRepository> { RoomFeedRepository(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(BackgroundScope), get(Clock)) }
    single<SubscriptionRepository> { RoomSubscriptionRepository(get(), get(), get(), get(), get(), get(), get(), get(), get(Clock)) }
    single<PlaylistRepository> { RoomPlaylistRepository(get(), get(), get(), get(), get(), get(Clock)) }
}

/** The download queue over the platform's `DownloadHost`. Not started here: the entry point starts it once its platform hooks are in place. */
public val downloadModule: Module = module {
    single { DownloadManager(get(), get()) }
}

/** The player controller over the platform's `PlayerEngine`, on [AppScope]. */
public val playerModule: Module = module {
    single { PlayerController(get(), get(), get(AppScope)) }
}

/**
 * The Koin modules of the graph below the UI (ADR 0002): [coreModule], the app's infrastructure, then one per domain. `Library`
 * (built over [coreModule] with `newLibrary`), the `PlayerEngine`, the `DownloadHost`, [AppScope] and the paths [coreModule] names
 * come from the entry point's platform module.
 */
public val sharedLogicModules: List<Module> = listOf(coreModule, repositoryModule, downloadModule, playerModule)
