package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.RoomArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.RoomLocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.RoomBookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RoomMediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.RoomQueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.readerModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.RoomSeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.startupModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackersModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.RoomTrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.RoomUpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The data layer's repositories, one per domain, each the single source of truth for its tables (ADR 0002). Koin builds the ones that
 * left `Library` from their own dependencies, and `Library` returns those instances; the others still live on the platform's `Library`
 * while the split from it goes on, so a repository taken from Koin and one reached through `Library` are the same.
 */
public val repositoryModule: Module = module {
    single<HistoryRepository> { get<Library>().history }
    single<GroupRepository> { get<Library>().groups }
    single<SubscriptionRepository> { get<Library>().subscriptions }
    single<FeedRepository> { get<Library>().feed }
    single<BrowseRepository> { get<Library>().browse }
    single<ExtensionRepository> { get<Library>().extensions }
    single<ChannelRepository> { get<Library>().channels }
    single<BookmarkRepository> { RoomBookmarkRepository(get(), get(), get(), get(Clock)) }
    single<LocalBookRepository> {
        // why: SourceRelay has no definition of its own until #946 lands; this is the one SourceCalls routes through, to replace with get() then
        RoomLocalBookRepository(get(), get(), get(), get<SourceCalls>().relay, get(), get(BooksDir), get(CacheDir), get(IoDispatcher), get(Clock))
    }
    single<PlaylistRepository> { get<Library>().playlistRepository }
    single<QueueRepository> { RoomQueueRepository(get(), get()) }
    single<TrackingRepository> { RoomTrackingRepository(get(), get(), get(), get(), get(Clock)) }
    single<UpdatesRepository> { RoomUpdatesRepository(get(), get(), get(), get(), get(Clock)) }
    single<StreamRepository> { get<Library>().streams }
    single<ArtworkRepository> { RoomArtworkRepository(get(), get(), get(), get(Clock)) }
    single<SourceCalls> { get<Library>().sourceCalls }
    single<ContentGatekeeper> { get<Library>().gatekeeper }
    single<ThisDevice> { get<Library>().thisDevice }
    // why: FeedWrites stays on Library until the feed's slice of #724 builds it
    single<FeedWrites> { get<Library>().feedWrites }
    single { WorkLanguages(get(), get()) }
    single { Copies(get(), get(), get()) }
    single { SeriesFeed(get(), get(Clock), get(), get(), get(), get(), get()) }
    single<SeriesRepository> { RoomSeriesRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(), get()) }
    single<MediaLinkRepository> { RoomMediaLinkRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    single<BackupRepository> { RoomBackupRepository(get(), get(Clock), get(), get(), get(), get(), get(DefaultDispatcher), inject()) }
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
 * The Koin modules of the graph below the UI (ADR 0002): [coreModule], the app's infrastructure, then one per domain, the services' in their
 * feature packages and [startupModule] for the app's start-up. `Library`
 * (built over [coreModule] with `newLibrary`), the `PlayerEngine`, the `DownloadHost`, [AppScope] and the paths [coreModule] names
 * come from the entry point's platform module.
 */
public val sharedLogicModules: List<Module> = listOf(
    coreModule,
    repositoryModule,
    syncModule,
    watchModule,
    networkModule,
    trackersModule,
    integrationsModule,
    titlesModule,
    readerModule,
    startupModule,
    downloadModule,
    playerModule,
)
