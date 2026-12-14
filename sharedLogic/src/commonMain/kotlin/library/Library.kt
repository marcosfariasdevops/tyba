package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RoomMediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.RoomSeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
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
    /** Where [sourceRelay] finds peers; null: device sync. */
    relayPeers: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers? = null,
    /** The platform's facts for device sync; read by [deviceSync]. */
    public val syncHost: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost(),
    /** The WireGuard client; null where a build has none (ADR 0009). */
    tunnel: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel? = null,
    /** Platform WebView engine adapter (ADR 0003); null when the platform provides none. */
    @Volatile public var webView: WebViewBackend? = null,
) {
    // why: newLibrary sets it, so the repositories Koin builds from their own dependencies (#724) are the ones this library hands out; a library a
    // test builds by hand has no graph and builds them over its own members
    @Volatile internal var graph: Koin? = null

    /** The WireGuard tunnel's state and route (ADR 0009). */
    public val tunnelControl: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl(this, tunnel) }

    /** Which sources go through a paired device now (ADR 0007). */
    public val sourceRelay: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay(this, relayPeers ?: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncRelayPeers { deviceSync })
    }

    /** Calls to the sources, their page cache and refresh stats; Koin hands the same instance to whoever asks for [SourceCalls]. */
    public val sourceCalls: SourceCalls by lazy { SourceCalls(extensions, sourceRelay, db.channelCache(), prefs, titles, clock) }

    /** The content gate, the lists it empties and the trusted link domains; Koin hands the same instance to whoever asks for [ContentGatekeeper]. */
    public val gatekeeper: ContentGatekeeper by lazy { ContentGatekeeper(db, prefs, lazy { feedReads }) }

    /** Browse and search; Koin hands the same instance to whoever asks for a [BrowseRepository]. */
    public val browse: BrowseRepository by lazy { RoomBrowseRepository(this) }

    /** Extensions, their repos and trust; Koin hands the same instance to whoever asks for an [ExtensionRepository]. */
    public val extensions: ExtensionRepository by lazy { RoomExtensionRepository(this) }

    // why: lazy, as before Koin built it, since the queue starts its loop on [scope] when it is made
    internal val storeWrites: StoreWrites by storeWrites

    /** Channels and their pages; Koin hands the same instance to whoever asks for a [ChannelRepository]. */
    public val channels: ChannelRepository by lazy { RoomChannelRepository(this) }

    // why: seriesRepository, bookmarkRepository, playlistRepository, queueRepository and mediaLinkRepository carry the suffix because the
    // plain names are taken by Library extension functions (bookmarks(), mediaLinks()) or, for series, shadow a test fixture; playlistRepository and
    // queueRepository keep it for consistency with the other repositories, though playlists() and queue() are now repository methods

    /** Series and their entries; Koin hands the same instance to whoever asks for a [SeriesRepository]. */
    public val seriesRepository: SeriesRepository by lazy {
        graph?.get<SeriesRepository>() ?: RoomSeriesRepository(db, clock, sourceCalls, prefs, workLanguages, seriesFeed, feedWrites, localBooks, groups, streams)
    }

    /** The feed read of a followed series and the imported progress it settles; the feed refresh and [seriesRepository] share it. */
    internal val seriesFeed: SeriesFeed by lazy { graph?.get<SeriesFeed>() ?: SeriesFeed(db, clock, sourceCalls, workLanguages, thisDevice, copies, tracking) }

    /** A work's reading languages, for [seriesRepository] and [seriesFeed] when this library builds them. */
    private val workLanguages: WorkLanguages by lazy { WorkLanguages(prefs, sourceCalls) }

    /** Bookmarks; Koin hands the same instance to whoever asks for a [BookmarkRepository]. */
    public val bookmarkRepository: BookmarkRepository by lazy { RoomBookmarkRepository(this) }

    /** Books opened from this device; Koin hands the same instance to whoever asks for a [LocalBookRepository]. */
    public val localBooks: LocalBookRepository by lazy { RoomLocalBookRepository(this) }

    /** Playlists; Koin hands the same instance to whoever asks for a [PlaylistRepository]. */
    public val playlistRepository: PlaylistRepository by lazy { RoomPlaylistRepository(this) }

    /** The play queue; Koin hands the same instance to whoever asks for a [QueueRepository]. */
    public val queueRepository: QueueRepository by lazy { RoomQueueRepository(this) }

    /** Media links; Koin hands the same instance to whoever asks for a [MediaLinkRepository]. */
    public val mediaLinkRepository: MediaLinkRepository by lazy {
        graph?.get<MediaLinkRepository>() ?: RoomMediaLinkRepository(db, clock, copies, channels, seriesRepository, subscriptions, sourceCalls, prefs, defaultDispatcher)
    }

    /** Tracking statuses, scores and tags; Koin hands the same instance to whoever asks for a [TrackingRepository]. */
    public val tracking: TrackingRepository by lazy { RoomTrackingRepository(this) }

    /** Sends the tracked works linked to AniList and MyAnimeList to those services (ADR 0005). */
    internal val trackerPush: TrackerPush by lazy { TrackerPush(this) }

    /** The Updates tab; Koin hands the same instance to whoever asks for an [UpdatesRepository]. */
    public val updates: UpdatesRepository by lazy { RoomUpdatesRepository(this) }

    /** Backup and restore; Koin hands the same instance to whoever asks for a [BackupRepository]. */
    public val backup: BackupRepository by lazy {
        graph?.get<BackupRepository>() ?: RoomBackupRepository(db, clock, prefs, sourceCalls, playlistRepository, subscriptions, defaultDispatcher, lazyOf(this))
    }

    /** Resolving what an item plays; Koin hands the same instance to whoever asks for a [StreamRepository]. */
    public val streams: StreamRepository by lazy { RoomStreamRepository(this) }

    /** The feed, its refresh and the avatar sweep; Koin hands the same instance to whoever asks for a [FeedRepository]. */
    public val feed: FeedRepository by lazy { RoomFeedRepository(this) }

    /** The one write path for fetched feed items and the upload gaps it keeps; the refresh and the channel, series, subscription and playlist repositories share it. */
    internal val feedWrites: FeedWrites by lazy { FeedWrites(this) }

    /** The feed's rows before the content gate; [feed] and [gatekeeper] share it. */
    internal val feedReads: FeedReads by lazy { FeedReads(this) }

    /** The media links' match groups: their rebuilds, sharing history with an item's copies and keeping only the first copy as news. */
    internal val copies: Copies by lazy { graph?.get<Copies>() ?: Copies(db, prefs, tracking) }

    /** Subscriptions; Koin hands the same instance to whoever asks for a [SubscriptionRepository]. */
    public val subscriptions: SubscriptionRepository by lazy { RoomSubscriptionRepository(this) }

    /** Reloading the subscriptions' text after a source's titles language changed (docs/library.md). */
    public val titles: TitlesReload by lazy { TitlesReload(this) }

    /** History and resume points; Koin hands the same instance to whoever asks for a [HistoryRepository]. */
    public val history: HistoryRepository by lazy { RoomHistoryRepository(this) }

    /** Groups and categories; Koin hands the same instance to whoever asks for a [GroupRepository]. */
    public val groups: GroupRepository by lazy { RoomGroupRepository(this) }

    /** Custom covers, pinned thumbnails and stored thumbnail variants; Koin hands the same instance to whoever asks for an [ArtworkRepository]. */
    public val artwork: ArtworkRepository by lazy { RoomArtworkRepository(this) }
    public val branding: BrandingCache by lazy { BrandingCache(this) }

    /** Signing in to AniList and MyAnimeList (ADR 0005). */
    public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin(this) }

    /** True while a chapter is open in the reader, so the screen stays on under the keep-awake setting (docs/reader.md). */
    public val reading: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // why: the platform sets it (Android's ConnectivityManager, the desktop's network portal); unknown counts as unmetered
    public val metered: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // why: Android sets it from the battery; the desktop counts as plugged in
    public val onBattery: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** The platform posts these; set once at start. See [NewUploadsPref]. */
    @Volatile public var onNewUploads: (suspend (List<FeedItem>) -> Unit)? = null

    /** Device sync (ADR 0007). */
    public val deviceSync: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService(this, onApplied = { copies.rematchAfterSync(it) })
    }

    /** This device's sync id and name; Koin hands the same instance to whoever asks for [ThisDevice]. */
    public val thisDevice: ThisDevice by lazy { ThisDevice(deviceSync) }

    /** Watch together sessions and their temporary links. */
    public val watchTogether: io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether(syncHost.deviceName, clock, ioDispatcher)
    }

    internal val started: java.util.concurrent.atomic.AtomicBoolean = java.util.concurrent.atomic.AtomicBoolean()
    internal val startupChannel: Channel<StartupNotice> = Channel(Channel.UNLIMITED)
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
    syncHost = syncHost,
    tunnel = tunnel,
).withNetwork().also { it.graph = this }
