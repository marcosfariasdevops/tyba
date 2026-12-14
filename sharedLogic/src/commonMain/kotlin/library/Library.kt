package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RoomMediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.withNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.RoomSeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okio.Path
import org.koin.core.Koin

/**
 * The app's library while its domains move to their own repositories (#724). Koin builds it ([newLibrary]) over the core module's
 * infrastructure ([coreModule]); the parameters with defaults are the platform's state, which the platform module supplies.
 */
public class Library(
    internal val db: TybaDatabase,
    public val http: HttpClient,
    public val extensionHttp: HttpFetcher,
    /** [BackgroundScope]. */
    public val scope: CoroutineScope,
    /** [Clock]. */
    public val clock: () -> Long,
    public val chatConnector: ChatConnector,
    public val pacers: Pacers,
    storeWrites: Lazy<StoreWrites>,
    /** [CacheDir]. */
    public val cacheDir: Path,
    /** [BooksDir]. */
    public val booksDir: Path,
    /** [IoDispatcher]. */
    public val ioDispatcher: CoroutineDispatcher,
    /** [DefaultDispatcher]. */
    internal val defaultDispatcher: CoroutineDispatcher,
    /** The settings; the same [PrefStore] Koin hands out, while the screens still reach it through the library (#724). */
    public val prefs: PrefStore,
    /** The platform's state; the same [DeviceState] Koin hands out, while the screens still reach it through the library (#724). */
    public val device: DeviceState,
    networkPolicy: Lazy<NetworkPolicy>,
    /** The Koin graph that builds the repositories which no longer live here; [artwork], [tracking] and the others below return its instances. */
    private val graph: Koin,
    /** Where [sourceRelay] finds peers; null: device sync. */
    relayPeers: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers? = null,
    /** The platform's facts for device sync; read by [deviceSync]. */
    public val syncHost: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost(),
    /** The WireGuard client; null where a build has none (ADR 0009). */
    tunnel: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel? = null,
) {
    /** The WireGuard tunnel's state and route (ADR 0009); Koin hands the same instance to whoever asks for a [TunnelControl][io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl]. */
    public val tunnelControl: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl(this, tunnel) }

    /** Which sources go through a paired device now (ADR 0007); Koin hands the same instance to whoever asks for a [SourceRelay][io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay]. */
    public val sourceRelay: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay(this, relayPeers ?: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncRelayPeers { deviceSync })
    }

    /** Calls to the sources, their page cache and refresh stats; Koin hands the same instance to whoever asks for [SourceCalls]. */
    public val sourceCalls: SourceCalls by lazy { SourceCalls(extensions, sourceRelay, db.channelCache(), prefs, titles, clock) }

    /** The content gate, the lists it empties and the trusted link domains; Koin hands the same instance to whoever asks for [ContentGatekeeper]. */
    public val gatekeeper: ContentGatekeeper by lazy { ContentGatekeeper(db, prefs, lazy { feedReads }) }

    /** Browse and search: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val browse: BrowseRepository by lazy { graph.get<BrowseRepository>() }

    /** Extensions, their repos and trust: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val extensions: ExtensionRepository by lazy { graph.get<ExtensionRepository>() }

    // why: lazy, as before Koin built it, since the queue starts its loop on [scope] when it is made
    internal val storeWrites: StoreWrites by storeWrites

    /** Channels and their pages: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val channels: ChannelRepository by lazy { graph.get<ChannelRepository>() }

    // why: seriesRepository, bookmarkRepository, playlistRepository, queueRepository and mediaLinkRepository carry the suffix because the
    // plain names are taken by Library extension functions (bookmarks(), mediaLinks()) or, for series, shadow a test fixture; playlistRepository and
    // queueRepository keep it for consistency with the other repositories, though playlists() and queue() are now repository methods

    /** Series and their entries; Koin hands the same instance to whoever asks for a [SeriesRepository]. */
    public val seriesRepository: SeriesRepository by lazy {
        graph.get<SeriesRepository>()
    }

    /** The feed read of a followed series and the imported progress it settles; the feed refresh and [seriesRepository] share it. */
    internal val seriesFeed: SeriesFeed by lazy { graph.get<SeriesFeed>() }

    /** Bookmarks: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val bookmarkRepository: BookmarkRepository by lazy { graph.get<BookmarkRepository>() }

    /** Books opened from this device: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val localBooks: LocalBookRepository by lazy { graph.get<LocalBookRepository>() }

    /** Playlists: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val playlistRepository: PlaylistRepository by lazy { graph.get<PlaylistRepository>() }

    /** The play queue: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val queueRepository: QueueRepository by lazy { graph.get<QueueRepository>() }

    /** Media links; Koin hands the same instance to whoever asks for a [MediaLinkRepository]. */
    public val mediaLinkRepository: MediaLinkRepository by lazy {
        graph.get<MediaLinkRepository>()
    }

    /** Tracking statuses, scores and tags: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val tracking: TrackingRepository by lazy { graph.get<TrackingRepository>() }

    /** Sends the tracked works linked to AniList and MyAnimeList to those services (ADR 0005). */
    internal val trackerPush: TrackerPush by lazy { TrackerPush(db, prefs, http, clock, tracking) }

    /** The Updates tab: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val updates: UpdatesRepository by lazy { graph.get<UpdatesRepository>() }

    /** Backup and restore; Koin hands the same instance to whoever asks for a [BackupRepository]. */
    public val backup: BackupRepository by lazy {
        graph.get<BackupRepository>()
    }

    /** Resolving what an item plays: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val streams: StreamRepository by lazy { graph.get<StreamRepository>() }

    /** The feed, its refresh and the avatar sweep: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val feed: FeedRepository by lazy { graph.get<FeedRepository>() }

    /** The one write path for fetched feed items and the upload gaps it keeps: the instance Koin builds, for the refresh and the series still built here. */
    internal val feedWrites: FeedWrites by lazy { graph.get<FeedWrites>() }

    /** The feed's rows before the content gate: the instance Koin builds, for [gatekeeper]. */
    internal val feedReads: FeedReads by lazy { graph.get<FeedReads>() }

    /** The media links' match groups: their rebuilds, sharing history with an item's copies and keeping only the first copy as news. */
    internal val copies: Copies by lazy { graph.get<Copies>() }

    /** Subscriptions: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val subscriptions: SubscriptionRepository by lazy { graph.get<SubscriptionRepository>() }

    /** Reloading the subscriptions' text after a source's titles language changed (docs/library.md); Koin hands the same instance to whoever asks for a [TitlesReload]. */
    public val titles: TitlesReload by lazy { TitlesReload(this) }

    /** History and resume points: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val history: HistoryRepository by lazy { graph.get<HistoryRepository>() }

    /** Groups and categories: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val groups: GroupRepository by lazy { graph.get<GroupRepository>() }

    /** Custom covers, pinned thumbnails and stored thumbnail variants: the instance Koin builds, for the screens not yet on ViewModels (#716). */
    public val artwork: ArtworkRepository by lazy { graph.get<ArtworkRepository>() }

    /** DeArrow's titles and thumbnails, looked up once per video; Koin hands the same instance to whoever asks for a [BrandingCache]. */
    public val branding: BrandingCache by lazy { BrandingCache(this) }

    /** Signing in to AniList and MyAnimeList (ADR 0005); Koin hands the same instance to whoever asks for a [TrackerLogin][io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin]. */
    public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin(this) }

    // why: lazy, since Koin builds the policy over this library's sync host; the same [NetworkPolicy] Koin hands out, while the screens and the
    // repositories built here still reach it through the library (#724)
    public val networkPolicy: NetworkPolicy by networkPolicy

    /** Device sync (ADR 0007); Koin hands the same instance to whoever asks for a [SyncService][io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService]. */
    public val deviceSync: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService(this, onApplied = { copies.rematchAfterSync(it) })
    }

    /** This device's sync id and name; Koin hands the same instance to whoever asks for [ThisDevice]. */
    public val thisDevice: ThisDevice by lazy { ThisDevice(deviceSync) }

    /** Watch together sessions and their temporary links; Koin hands the same instance to whoever asks for a [WatchTogether][io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether]. */
    public val watchTogether: io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether(syncHost.deviceName, clock, ioDispatcher)
    }

    /** Start-up and its notices; Koin hands the same instance to whoever asks for an [AppStartup]. */
    public val startup: AppStartup by lazy {
        AppStartup(this, prefs, this.networkPolicy, history, extensions, groups, tracking, localBooks, feed, playlistRepository, backup, deviceSync, titles)
    }

    /** The per-work reader settings; Koin hands the same instance to whoever asks for a [WorkReaderSettings]. */
    public val workReader: WorkReaderSettings by lazy { WorkReaderSettings(db.settings(), prefs) }
}

/** The process's [Library] over [coreModule]'s definitions, with the platform's [syncHost] and [tunnel]; the stored proxy and resolver apply before it returns. */
public fun Koin.newLibrary(syncHost: SyncHost, tunnel: Tunnel?): Library = Library(
    db = get(),
    http = get(),
    extensionHttp = get(),
    scope = get(BackgroundScope),
    clock = get(Clock),
    chatConnector = get(),
    pacers = get(),
    storeWrites = inject(),
    cacheDir = get(CacheDir),
    booksDir = get(BooksDir),
    ioDispatcher = get(IoDispatcher),
    defaultDispatcher = get(DefaultDispatcher),
    prefs = get(),
    device = get(),
    networkPolicy = inject(),
    graph = this,
    syncHost = syncHost,
    tunnel = tunnel,
).withNetwork()
