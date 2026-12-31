package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.RoomArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AccountLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.TrackerLists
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.LocalTranslationClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MediaHttpClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RoomExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredExtensionUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedChecks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedShares
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FirstFetches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.Refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedShares
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RssFeeds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RoomGroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.DefaultExtensionHealthRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealthRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RoomHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.RoomInboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.AniSkip
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.SponsorBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.lockModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RoomMediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerParts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.RoomPlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.RoomQueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicArchives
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.telegramModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.RoomToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackersModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.RoomTrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAssistant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ChatTranslationEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.StoredAiAssistant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.StoredTranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.StoredTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.StoredTranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationSender
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.MeasuredDeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.StoredDeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.StoredDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ReleaseDates
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.RoomUpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.StoredSavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.StoredVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.ListedEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.RoomWorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.RoomWorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import okio.Path
import org.koin.core.module.Module
import org.koin.core.scope.Scope
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The data layer's repositories, one per domain, each the single source of truth for its tables (ADR 0002), built from their own
 * dependencies.
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's repositories to the next
public val repositoryModule: Module get() = module {
    single<TranslationEngine> { ChatTranslationEngine(get(MediaHttpClient), get(LocalTranslationClient), get()) }
    // why: a platform whose module has no translator is one that cannot translate on the device
    single { DeviceTranslation(inject(), getOrNull(), get(BackgroundScope)) }
    single { StoredDeviceLanguages(inject(), getOrNull(), get(), get(), get(BackgroundScope), get(IoDispatcher)) } bind DeviceLanguages::class
    single<DeviceSpeed> { MeasuredDeviceSpeed(get(), get(), get(BackgroundScope)) }
    single { TranslationSender(get(), get(), get(), get(), get(Clock)) }
    single<TranslationProviders> { StoredTranslationProviders(get(), get(), get(), get(), get<StoredDeviceLanguages>().standing(), get(Clock)) }
    single<TranslationHistories> { StoredTranslationHistories(get(), get()) }
    single<TranslationUsage> { StoredTranslationUsage(get(), get(), get(Clock)) }
    single<AiAssistant> { StoredAiAssistant(get(), get()) }
    single<DeviceModels> { StoredDeviceModels(get(MediaHttpClient), get(), modelsFolder("translation-models"), get(BackgroundScope), get(IoDispatcher)) }
    single<VoiceModels> { StoredVoiceModels(get(MediaHttpClient), get(), modelsFolder("voice-models"), get(BackgroundScope), get(IoDispatcher)) }
    // why: a platform whose module has no recognizer, recorder or microphone is one without voice typing
    single { VoiceTyping(get(), getOrNull(), getOrNull(), getOrNull(), get(), get(), get(BackgroundScope), get(IoDispatcher)) }
    single { SavedTranslations(get(), get(Clock)) }
    single { SubtitleTranslator(get(), get(), get(), get(), get(), get(Clock)) }
    single { MetadataTranslator(get(), get(), get(), get(), get(), get(), get(), get(), get(BackgroundScope), get(Clock)) }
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
            defaultDispatcher = get(DefaultDispatcher),
            listed = get(),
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
    single<ExtensionUsageRepository> { StoredExtensionUsage(get(), get(), get(), get(Clock)) }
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
            webViewProxies = get(),
            usage = get<ExtensionUsageRepository>(),
            backgroundScope = get(BackgroundScope),
        )
    }
    single<BookmarkRepository> { RoomBookmarkRepository(get(), get(), get(), get(Clock)) }
    single<LocalBookRepository> {
        RoomLocalBookRepository(
            tracked = get(),
            streams = get(),
            sourceCalls = get(),
            relay = get(),
            http = get(MediaHttpClient),
            booksDir = get(BooksDir),
            cacheDir = get(CacheDir),
            ioDispatcher = get(IoDispatcher),
            clock = get(Clock),
        )
    }
    single<QueueRepository> { RoomQueueRepository(get(), get()) }
    single<TrackingRepository> { RoomTrackingRepository(get(), get(), get(), get(), get(), get(Clock), get(DefaultDispatcher)) }
    single<WorkSourceRepository> { RoomWorkSourceRepository(get(), get(), get(Clock)) }
    single<WorkRepository> { RoomWorkRepository(get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    single<SavedViewRepository> { StoredSavedViewRepository(get(), get(), get(Clock)) }
    single<StreamRepository> {
        RoomStreamRepository(
            feedDao = get(),
            extensionDao = get(),
            downloads = get(),
            prefs = get(),
            sourceCalls = get(),
            history = get(),
            channels = get(),
            extensions = get(),
            segmentProviders = listOf(get<SponsorBlock>(), get<AniSkip>()),
            votes = get(),
            http = get(),
            torrents = get(),
            ioDispatcher = get(IoDispatcher),
            cacheDir = get(CacheDir),
            clock = get(Clock),
        )
    }
    single<ArtworkRepository> { RoomArtworkRepository(get(), get(), get(), get<TybaDatabase>().workSources(), get(Clock)) }
    single<SourceCalls> { SourceCalls(get(), get(), get(), get(), get(), get(), get(), get(Clock)) }
    single { BuiltInSourceRegistry(lazy { getAll<BuiltInSources>() }) }
    // why: lazy, since the feed's reads go through the channels, which read the gate
    single<ContentGatekeeper> { ContentGatekeeper(get(), get(), inject(), get()) }
    single { WorkLanguages(get(), get()) }
    single { Copies(get(), get(), get()) }
    single { ListedEntries() }
    single { InboxRecorder(get()) }
    single<InboxRepository> { RoomInboxRepository(get(), get(), get(), get(BackgroundScope), get(DefaultDispatcher), get(Clock)) }
    single { SeriesFeed(get(), get(Clock), get(), get(), get(), get(), get()) }
    single { ComicArchives(get(CacheDir), get(IoDispatcher), get(Clock)) }
    single { FirstFetches(get(BackgroundScope)) }
    single<SeriesRepository> { RoomSeriesRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single<MediaLinkRepository> { RoomMediaLinkRepository(get(), get(Clock), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    single<ToLinkRepository> { RoomToLinkRepository(get(), get(Clock), get(), get(), get(), get(DefaultDispatcher)) }
    single<BackupRepository> { RoomBackupRepository(get(), get(Clock), get(), get(), get(), get(), get(DefaultDispatcher), get(), get(), get(), get(), get(), get()) }
    single<TrackerLists> { AccountLists(get(), get(), get(DefaultDispatcher)) }
    single<ForeignImports> { RoomForeignImports(get(), get(Clock), get(), get(), get(), get(DefaultDispatcher)) }
    single { RefreshState() }
    single {
        Refresh(
            db = get(),
            prefs = get(),
            device = get(),
            pacers = get(),
            sourceCalls = get(),
            gatekeeper = get(),
            networkPolicy = get(),
            deviceSync = get(),
            copies = get(),
            feedWrites = get(),
            rssFeeds = get(),
            inbox = get(),
            groups = get(),
            seriesFeed = get(),
            firstFetches = get(),
            refreshState = get(),
            scope = get(BackgroundScope),
            clock = get(Clock),
            defaultDispatcher = get(DefaultDispatcher),
            feed = inject(),
            mediaLinks = inject(),
        )
    }
    single { FeedChecks(get(), get()) }
    single { RssFeeds(get(), get(), get(), get(), get(Clock)) }
    single { ReleaseDates(get()) }
    single { FeedWrites(get(), get(), get(), get(), get(), get(Clock)) }
    single { FeedReads(get(), get(), get(), get(), get(DefaultDispatcher)) }
    single<ChannelRepository> { RoomChannelRepository(get(), get(), get(), get(), get(), get(), get(Clock)) }
    single<GroupRepository> { RoomGroupRepository(get(), get(), get(), get(), get(), get(BackgroundScope), get(), get(Clock), get()) }
    single<ExtensionHealthRepository> { DefaultExtensionHealthRepository(get(), get(), get(), get(), get(), get(), get(Clock)) }
    single<FeedRepository> { RoomFeedRepository(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(BackgroundScope), get(Clock)) }
    single<FeedShares> { RoomFeedShares(get(), get()) }
    single<FeedHighlights> { RoomFeedHighlights(get(), get(), get(), get(), get(Clock), get(DefaultDispatcher)) }
    single<SubscriptionRepository> { RoomSubscriptionRepository(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(Clock)) }
    single<UpcomingRepository> { RoomUpcomingRepository(get(), get(), get(), get(), get(BackgroundScope), get(DefaultDispatcher), get(Clock)) }
    single<PlaylistRepository> { RoomPlaylistRepository(get(), get(), get(), get(), get(), get(Clock)) }
    single { LinkResolver(get(), get(), get(BackgroundScope), get(DefaultDispatcher)) }
}

/** The download queue over the platform's `DownloadHost`. Not started here: the entry point starts it once its platform hooks are in place. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val downloadModule: Module get() = module {
    single {
        DownloadManager(
            db = get(),
            prefs = get(),
            device = get(),
            gatekeeper = get(),
            sourceCalls = get(),
            sourceRelay = get(),
            streamRepository = get(),
            seriesRepository = get(),
            thisDevice = get(),
            workReader = get(),
            torrents = get(),
            clock = get(Clock),
            host = get(),
            scope = get(BackgroundScope),
            http = get(MediaHttpClient),
            network = get(),
        )
    }
}

/**
 * The Koin modules of the graph below the UI (ADR 0002): [coreModule], the app's infrastructure, then one per domain, the services' in
 * their feature packages and [startupModule] for the app's start-up. The `SyncHost`, the WireGuard `Tunnel` and the `TorrentEngine` where there is one, the
 * `PlayerEngine`, the `DownloadHost`, the `LockCheck`, [AppScope] and the paths [coreModule] names come from the entry point's platform module.
 */
// why: a getter, so each graph that takes the list gets fresh modules (see repositoryModule)
public val sharedLogicModules: List<Module> get() = listOf(
    coreModule,
    repositoryModule,
    syncModule,
    watchModule,
    networkModule,
    torrentModule,
    trackersModule,
    integrationsModule,
    titlesModule,
    readerModule,
    lockModule,
    telegramModule,
    startupModule,
    downloadModule,
    playerModule,
)

/** The folder [name] of models, beside the books. */
// why: never inside the books' folder, which prune() cleans, and not in the cache, which the system may empty
private fun Scope.modelsFolder(name: String): Path = get<Path>(BooksDir).let { books -> (books.parent ?: books) / name }

/** The player controller over the platform's `PlayerEngine`, on [AppScope]. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val playerModule: Module get() = module {
    single {
        PlayerParts(
            prefs = get(),
            device = get(),
            history = get(),
            streams = get(),
            queue = get(),
            series = get(),
            sourceRelay = get(),
            tunnelControl = get(),
            watchTogether = get(),
            contentGate = get<ContentGatekeeper>().contentGate(),
            subtitles = get(),
            http = get(MediaHttpClient),
            ioDispatcher = get(IoDispatcher),
            cacheDir = get(CacheDir),
            clock = get(Clock),
        )
    }
    single { PlayerController(get(), get(), get(AppScope)) }
}
