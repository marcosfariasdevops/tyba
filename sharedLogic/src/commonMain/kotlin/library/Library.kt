package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.withNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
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
    /** Where [sourceRelay] finds peers; null: device sync. */
    relayPeers: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers? = null,
    /** The platform's facts for device sync; read by [deviceSync]. */
    public val syncHost: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost(),
    /** The WireGuard client; null where a build has none (ADR 0009). */
    tunnel: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel? = null,
    /** Platform WebView engine adapter (ADR 0003); null when the platform provides none. */
    @Volatile public var webView: WebViewBackend? = null,
    /** The platform's secret store, which seals secret settings at rest (ADR 0023); null: they stay plain text. */
    secretVault: io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault? = null,
) {
    internal val secrets: SecretSettings = SecretSettings(db.settings(), secretVault)

    /** The WireGuard tunnel's state and route (ADR 0009); Koin hands the same instance to whoever asks for a [TunnelControl][io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl]. */
    public val tunnelControl: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl(this, tunnel) }

    /** Which sources go through a paired device now (ADR 0007); Koin hands the same instance to whoever asks for a [SourceRelay][io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay]. */
    public val sourceRelay: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay(this, relayPeers ?: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncRelayPeers { deviceSync })
    }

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
    public val seriesRepository: SeriesRepository by lazy { RoomSeriesRepository(this) }

    /** The feed read of a followed series and the imported progress it settles; the feed refresh and [seriesRepository] share it. */
    internal val seriesFeed: SeriesFeed by lazy { SeriesFeed(this) }

    /** Bookmarks; Koin hands the same instance to whoever asks for a [BookmarkRepository]. */
    public val bookmarkRepository: BookmarkRepository by lazy { RoomBookmarkRepository(this) }

    /** Books opened from this device; Koin hands the same instance to whoever asks for a [LocalBookRepository]. */
    public val localBooks: LocalBookRepository by lazy { RoomLocalBookRepository(this) }

    /** Playlists; Koin hands the same instance to whoever asks for a [PlaylistRepository]. */
    public val playlistRepository: PlaylistRepository by lazy { RoomPlaylistRepository(this) }

    /** The play queue; Koin hands the same instance to whoever asks for a [QueueRepository]. */
    public val queueRepository: QueueRepository by lazy { RoomQueueRepository(this) }

    /** Media links; Koin hands the same instance to whoever asks for a [MediaLinkRepository]. */
    public val mediaLinkRepository: MediaLinkRepository by lazy { RoomMediaLinkRepository(this) }

    /** Tracking statuses, scores and tags; Koin hands the same instance to whoever asks for a [TrackingRepository]. */
    public val tracking: TrackingRepository by lazy { RoomTrackingRepository(this) }

    /** Sends the tracked works linked to AniList and MyAnimeList to those services (ADR 0005). */
    internal val trackerPush: TrackerPush by lazy { TrackerPush(this) }

    /** The Updates tab; Koin hands the same instance to whoever asks for an [UpdatesRepository]. */
    public val updates: UpdatesRepository by lazy { RoomUpdatesRepository(this) }

    /** Backup and restore; Koin hands the same instance to whoever asks for a [BackupRepository]. */
    public val backup: BackupRepository by lazy { RoomBackupRepository(this) }

    /** Resolving what an item plays; Koin hands the same instance to whoever asks for a [StreamRepository]. */
    public val streams: StreamRepository by lazy { RoomStreamRepository(this) }

    /** The feed, its refresh and the avatar sweep; Koin hands the same instance to whoever asks for a [FeedRepository]. */
    public val feed: FeedRepository by lazy { RoomFeedRepository(this) }

    /** The one write path for fetched feed items and the upload gaps it keeps; the refresh and the channel, series, subscription and playlist repositories share it. */
    internal val feedWrites: FeedWrites by lazy { FeedWrites(this) }

    /** The feed's rows before the content gate; [feed] and [hiddenBy] share it. */
    internal val feedReads: FeedReads by lazy { FeedReads(this) }

    /** The media links' match groups: their rebuilds, sharing history with an item's copies and keeping only the first copy as news. */
    internal val copies: Copies by lazy { Copies(this) }

    /** Subscriptions; Koin hands the same instance to whoever asks for a [SubscriptionRepository]. */
    public val subscriptions: SubscriptionRepository by lazy { RoomSubscriptionRepository(this) }

    /** Reloading the subscriptions' text after a source's titles language changed (docs/library.md); Koin hands the same instance to whoever asks for a [TitlesReload]. */
    public val titles: TitlesReload by lazy { TitlesReload(this) }

    /** History and resume points; Koin hands the same instance to whoever asks for a [HistoryRepository]. */
    public val history: HistoryRepository by lazy { RoomHistoryRepository(this) }

    /** Groups and categories; Koin hands the same instance to whoever asks for a [GroupRepository]. */
    public val groups: GroupRepository by lazy { RoomGroupRepository(this) }

    /** Custom covers, pinned thumbnails and stored thumbnail variants; Koin hands the same instance to whoever asks for an [ArtworkRepository]. */
    public val artwork: ArtworkRepository by lazy { RoomArtworkRepository(this) }

    /** DeArrow's titles and thumbnails, looked up once per video; Koin hands the same instance to whoever asks for a [BrandingCache]. */
    public val branding: BrandingCache by lazy { BrandingCache(this) }

    /** Signing in to AniList and MyAnimeList (ADR 0005); Koin hands the same instance to whoever asks for a [TrackerLogin][io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin]. */
    public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin(this) }

    // why: a screen reads many prefs in its first frame; one in-memory copy of the rows, kept current by the table's own flow, lets it do so without a query per pref (null until the first read)
    internal val prefRows: StateFlow<Map<String, String>?> by lazy {
        secrets.observeAll().stateIn(scope, SharingStarted.Eagerly, null)
    }

    /** True while a chapter is open in the reader, so the screen stays on under the keep-awake setting (docs/reader.md). */
    public val reading: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // why: the platform sets it (Android's ConnectivityManager, the desktop's network portal); unknown counts as unmetered
    public val metered: MutableStateFlow<Boolean> = MutableStateFlow(false)

    // why: Android sets it from the battery; the desktop counts as plugged in
    public val onBattery: MutableStateFlow<Boolean> = MutableStateFlow(false)

    /** The platform posts these; set once at start. See [NewUploadsPref]. */
    @Volatile public var onNewUploads: (suspend (List<FeedItem>) -> Unit)? = null

    /** Device sync (ADR 0007); Koin hands the same instance to whoever asks for a [SyncService][io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService]. */
    public val deviceSync: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService(this, onApplied = { copies.rematchAfterSync(it) })
    }

    /** Watch together sessions and their temporary links; Koin hands the same instance to whoever asks for a [WatchTogether][io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether]. */
    public val watchTogether: io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether(syncHost.deviceName, clock, ioDispatcher)
    }

    /** Start-up and its notices; Koin hands the same instance to whoever asks for an [AppStartup]. */
    public val startup: AppStartup by lazy {
        AppStartup(this, history, extensions, groups, tracking, localBooks, feed, playlistRepository, backup, deviceSync, titles)
    }

    /** The per-work reader settings; Koin hands the same instance to whoever asks for a [WorkReaderSettings]. */
    public val workReader: WorkReaderSettings by lazy { WorkReaderSettings(db.settings(), this) }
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
    syncHost = syncHost,
    tunnel = tunnel,
).withNetwork()
