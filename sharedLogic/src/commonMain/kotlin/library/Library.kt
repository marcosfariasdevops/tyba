package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.RoomChannelRepository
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RoomFeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RoomGroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.RoomPlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.RoomSubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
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
    /** Koin's [ChannelRepository] ([newLibrary]); null: a library built by hand (tests) builds its own. */
    koinChannels: Lazy<ChannelRepository>? = null,
    /** Koin's [SubscriptionRepository] ([newLibrary]); null: a library built by hand (tests) builds its own. */
    koinSubscriptions: Lazy<SubscriptionRepository>? = null,
    /** Koin's [FeedRepository] ([newLibrary]); null: a library built by hand (tests) builds its own. */
    koinFeed: Lazy<FeedRepository>? = null,
    /** Koin's [GroupRepository] ([newLibrary]); null: a library built by hand (tests) builds its own. */
    koinGroups: Lazy<GroupRepository>? = null,
    /** Koin's [PlaylistRepository] ([newLibrary]); null: a library built by hand (tests) builds its own. */
    koinPlaylists: Lazy<PlaylistRepository>? = null,
    /** Where [sourceRelay] finds peers; null: device sync. */
    relayPeers: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers? = null,
    /** The platform's facts for device sync; read by [deviceSync]. */
    public val syncHost: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost(),
    /** The WireGuard client; null where a build has none (ADR 0009). */
    tunnel: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel? = null,
) {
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

    // why: the graph builds the feed cluster's repositories (repositoryModule) and the library hands out those instances; a library built by
    // hand (tests) has no graph, so it builds them over the same parts, with one refresh state between its feed and groups
    private val ownRefreshState by lazy { RefreshState() }

    /** Channels and their pages: Koin's [ChannelRepository]. */
    public val channels: ChannelRepository by koinChannels ?: lazy { RoomChannelRepository(db, sourceCalls, feedWrites, gatekeeper, prefs, pacers, clock) }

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

    /** Playlists: Koin's [PlaylistRepository]. */
    public val playlistRepository: PlaylistRepository by koinPlaylists ?: lazy { RoomPlaylistRepository(db, gatekeeper, channels, feedWrites, sourceCalls, clock) }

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

    /** The feed, its refresh and the avatar sweep: Koin's [FeedRepository]. */
    public val feed: FeedRepository by koinFeed ?: lazy {
        RoomFeedRepository(db, Refresh(this, ownRefreshState), feedReads, gatekeeper, channels, extensions, prefs, pacers, networkPolicy, sourceCalls, scope, clock)
    }

    // why: stateless, so the copy the graph builds for its repositories and this one, for the refresh and the series and the gate still built here, write and read alike
    /** The one write path for fetched feed items and the upload gaps it keeps. */
    internal val feedWrites: FeedWrites by lazy { FeedWrites(db, prefs, copies, clock) }

    /** The feed's rows before the content gate; [gatekeeper] reads them. */
    internal val feedReads: FeedReads by lazy { FeedReads(db, groups, channels, prefs) }

    /** The media links' match groups: their rebuilds, sharing history with an item's copies and keeping only the first copy as news. */
    internal val copies: Copies by lazy { Copies(this) }

    /** Subscriptions: Koin's [SubscriptionRepository]. */
    public val subscriptions: SubscriptionRepository by koinSubscriptions ?: lazy {
        RoomSubscriptionRepository(db, groups, channels, feed, updates, sourceCalls, feedWrites, copies, clock)
    }

    /** Reloading the subscriptions' text after a source's titles language changed (docs/library.md). */
    public val titles: TitlesReload by lazy { TitlesReload(this) }

    /** History and resume points; Koin hands the same instance to whoever asks for a [HistoryRepository]. */
    public val history: HistoryRepository by lazy { RoomHistoryRepository(this) }

    /** Groups and categories: Koin's [GroupRepository]. */
    public val groups: GroupRepository by koinGroups ?: lazy { RoomGroupRepository(db, prefs, sourceCalls, networkPolicy, ownRefreshState, scope, clock) }

    /** Custom covers, pinned thumbnails and stored thumbnail variants; Koin hands the same instance to whoever asks for an [ArtworkRepository]. */
    public val artwork: ArtworkRepository by lazy { RoomArtworkRepository(this) }
    public val branding: BrandingCache by lazy { BrandingCache(this) }

    /** Signing in to AniList and MyAnimeList (ADR 0005). */
    public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin(this) }

    // why: lazy, since Koin builds the policy over this library's sync host; the same [NetworkPolicy] Koin hands out, while the screens and the
    // repositories built here still reach it through the library (#724)
    public val networkPolicy: NetworkPolicy by networkPolicy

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
    device = get(),
    networkPolicy = inject(),
    koinChannels = inject(),
    koinSubscriptions = inject(),
    koinFeed = inject(),
    koinGroups = inject(),
    koinPlaylists = inject(),
    syncHost = syncHost,
    tunnel = tunnel,
).withNetwork()
