package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.RoomArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.RoomLocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.RoomBookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.RoomBrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.RoomChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RoomExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RoomGroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RoomHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RoomMediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.RoomPlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.RoomQueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.readerModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.RoomSeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.startupModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.RoomStreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.RoomSubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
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
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's repositories to the next
public val repositoryModule: Module get() = module {
    single<HistoryRepository> {
        RoomHistoryRepository(
            db = get(),
            prefs = get(),
            thisDevice = get(),
            deviceSync = get(),
            tracking = get(),
            mediaLinks = inject(),
            gatekeeper = get(),
            sourceCalls = get(),
            scope = get(BackgroundScope),
            clock = get(Clock),
        )
    }
    single<BrowseRepository> {
        RoomBrowseRepository(
            settings = get(),
            extensionDao = get(),
            prefs = get(),
            sourceCalls = get(),
            channels = get(),
            mediaLinks = get(),
            extensions = get(),
            titles = get(),
            clock = get(Clock),
        )
    }
    single<ExtensionRepository> {
        RoomExtensionRepository(
            db = get(),
            http = get(),
            extensionHttp = get(),
            prefs = get(),
            device = get(),
            networkPolicy = get(),
            sourceRelay = get(),
            storeWrites = get(),
            pacers = get(),
            chatConnector = get(),
            cacheDir = get(CacheDir),
            clock = get(Clock),
        )
    }
    single<BookmarkRepository> { RoomBookmarkRepository(get(), get(), get(), get(Clock)) }
    single<LocalBookRepository> {
        // why: SourceRelay has no definition of its own until #946 lands; this is the one SourceCalls routes through, to replace with get() then
        RoomLocalBookRepository(get(), get(), get(), get<SourceCalls>().relay, get(), get(BooksDir), get(CacheDir), get(IoDispatcher), get(Clock))
    }
    single<QueueRepository> { RoomQueueRepository(get(), get()) }
    single<TrackingRepository> { RoomTrackingRepository(get(), get(), get(), get(), get(Clock)) }
    single<UpdatesRepository> { RoomUpdatesRepository(get(), get(), get(), get(), get(Clock)) }
    single<StreamRepository> {
        RoomStreamRepository(
            feedDao = get(),
            extensionDao = get(),
            mediaLinkDao = get(),
            downloads = get(),
            prefs = get(),
            sourceCalls = get(),
            history = get(),
            tracking = get(),
            channels = get(),
            extensions = get(),
            http = get(),
            ioDispatcher = get(IoDispatcher),
            cacheDir = get(CacheDir),
            clock = get(Clock),
        )
    }
    single<ArtworkRepository> { RoomArtworkRepository(get(), get(), get(), get(Clock)) }
    single<SourceCalls> { get<Library>().sourceCalls }
    single<ContentGatekeeper> { get<Library>().gatekeeper }
    single<ThisDevice> { get<Library>().thisDevice }
    single { WorkLanguages(get(), get()) }
    single { Copies(get(), get(), get()) }
    single { SeriesFeed(get(), get(Clock), get(), get(), get(), get(), get()) }
    single<SeriesRepository> { RoomSeriesRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(), get()) }
    single<MediaLinkRepository> { RoomMediaLinkRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    single<BackupRepository> { RoomBackupRepository(get(), get(Clock), get(), get(), get(), get(), get(DefaultDispatcher), inject()) }
    single { RefreshState() }
    // why: Refresh still takes Library (device sync and the other domains still on it), and Library takes the repositories below from
    // the graph lazily, so neither waits on the other when the graph builds them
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
 * The Koin modules of the graph below the UI (ADR 0002): [coreModule], the app's infrastructure, then one per domain, the services' in
 * their feature packages and [startupModule] for the app's start-up. `Library` (built over [coreModule] with `newLibrary`), the
 * `PlayerEngine`, the `DownloadHost`, [AppScope] and the paths [coreModule] names come from the entry point's platform module.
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
