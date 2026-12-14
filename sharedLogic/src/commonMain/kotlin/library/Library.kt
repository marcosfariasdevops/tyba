package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path

public class Library(
    internal val db: TybaDatabase,
    public val http: HttpClient = appHttpClient {
        expectSuccess = true
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    },
    public val extensionHttp: HttpFetcher = KtorFetcher(),
    public val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    public val clock: () -> Long = { System.currentTimeMillis() },
    public val chatConnector: ChatConnector = KtorChatConnector(),
    public val pacers: Pacers = Pacers(),
    /** Where [sourceRelay] finds peers; null: device sync. */
    relayPeers: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers? = null,
    /** Files the app can rebuild (images, converted subtitles, transcripts); the platform's cache dir, not the temp dir (docs/network.md). */
    public val cacheDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-cache",
    /** The app's own copies of books opened from this device (docs/reader.md); never a downloads location. */
    public val booksDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books",
    /** The platform's facts for device sync; read by [deviceSync]. */
    public val syncHost: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost = io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost(),
    /** The WireGuard client; null where a build has none (ADR 0009). */
    tunnel: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel? = null,
    public val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    internal val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** Platform WebView engine adapter (ADR 0003); null when the platform provides none. */
    @Volatile public var webView: WebViewBackend? = null,
    /** The platform's secret store, which seals secret settings at rest (ADR 0023); null: they stay plain text. */
    secretVault: io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault? = null,
) {
    internal val secrets: SecretSettings = SecretSettings(db.settings(), secretVault)

    /** The WireGuard tunnel's state and route (ADR 0009). */
    public val tunnelControl: io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl(this, tunnel) }

    /** Which sources go through a paired device now (ADR 0007). */
    public val sourceRelay: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay(this, relayPeers ?: io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncRelayPeers { deviceSync })
    }

    /** Browse and search; Koin hands the same instance to whoever asks for a [BrowseRepository]. */
    public val browse: BrowseRepository by lazy { RoomBrowseRepository(this) }

    /** Extensions, their repos and trust; Koin hands the same instance to whoever asks for an [ExtensionRepository]. */
    public val extensions: ExtensionRepository by lazy { RoomExtensionRepository(this) }

    /** Channels and their pages; Koin hands the same instance to whoever asks for a [ChannelRepository]. */
    public val channels: ChannelRepository by lazy { RoomChannelRepository(this) }

    // why: seriesRepository, bookmarkRepository, playlistRepository, queueRepository and mediaLinkRepository carry the suffix because the
    // plain names are taken by Library extension functions (bookmarks(), mediaLinks()) or, for series, shadow a test fixture; playlistRepository and
    // queueRepository keep it for consistency with the other repositories, though playlists() and queue() are now repository methods

    /** Series and their entries; Koin hands the same instance to whoever asks for a [SeriesRepository]. */
    public val seriesRepository: SeriesRepository by lazy { RoomSeriesRepository(this) }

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
    internal val trackerPush: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush(this) }

    /** The Updates tab; Koin hands the same instance to whoever asks for an [UpdatesRepository]. */
    public val updates: UpdatesRepository by lazy { RoomUpdatesRepository(this) }

    /** Backup and restore; Koin hands the same instance to whoever asks for a [BackupRepository]. */
    public val backup: BackupRepository by lazy { RoomBackupRepository(this) }

    /** Resolving what an item plays; Koin hands the same instance to whoever asks for a [StreamRepository]. */
    public val streams: StreamRepository by lazy { RoomStreamRepository(this) }

    /** The feed, its refresh and the avatar sweep; Koin hands the same instance to whoever asks for a [FeedRepository]. */
    public val feed: FeedRepository by lazy { RoomFeedRepository(this) }

    /** Subscriptions; Koin hands the same instance to whoever asks for a [SubscriptionRepository]. */
    public val subscriptions: SubscriptionRepository by lazy { RoomSubscriptionRepository(this) }

    /** History and resume points; Koin hands the same instance to whoever asks for a [HistoryRepository]. */
    public val history: HistoryRepository by lazy { RoomHistoryRepository(this) }

    /** Groups and categories; Koin hands the same instance to whoever asks for a [GroupRepository]. */
    public val groups: GroupRepository by lazy { RoomGroupRepository(this) }
    public val branding: BrandingCache by lazy { BrandingCache(this) }

    /** Signing in to AniList and MyAnimeList (ADR 0005). */
    public val trackerLogin: io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin by lazy { io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin(this) }

    // why: one shared lookup for every card ("source/itemId" -> status), so a list runs two queries, not two per card
    internal val itemStatuses: StateFlow<Map<String, ItemStatus>> by lazy {
        // why: only the columns a card reads, and the map is compared before it is emitted, so a playback or download progress tick that does not change what is drawn emits nothing
        val history = db.history().observeStatus().map { rows ->
            rows.associate { "${it.source}/${it.itemId}" to Progress.of(it.type, it.positionMillis, it.durationMillis, it.finished).let { p -> ItemStatus(p.finished, p.fraction?.drawn()) } }
        }.distinctUntilChanged()
        val done = db.downloads().observeDoneKeys().map { rows -> rows.map { "${it.source}/${it.itemId}" }.toSet() }.distinctUntilChanged()
        combine(history, done) { byKey, doneKeys ->
            (byKey.keys + doneKeys).associateWith { (byKey[it] ?: ItemStatus.NONE).copy(downloaded = it in doneKeys) }
        }.distinctUntilChanged().stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    }

    // why: a screen reads many prefs in its first frame; one in-memory copy of the rows, kept current by the table's own flow, lets it do so without a query per pref (null until the first read)
    internal val prefRows: StateFlow<Map<String, String>?> by lazy {
        secrets.observeAll().stateIn(scope, SharingStarted.Eagerly, null)
    }

    // why: extension store writes, run one at a time in call order; a single-thread dispatcher did not order them, since each write suspends inside Room and lets the next one start
    internal val storeWrites: Channel<suspend () -> Unit> by lazy {
        Channel<suspend () -> Unit>(Channel.UNLIMITED).also { ch ->
            scope.launch(ioDispatcher) {
                for (write in ch) {
                    try {
                        write()
                    } catch (e: CancellationException) {
                        // why: a cancelled scope must end the loop, not log each queued write as a failure
                        throw e
                    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                        CrashReports.error("extension-store", e)
                    }
                }
            }.invokeOnCompletion { ch.close() }
        }
    }

    // why: one queue for the app's lifetime, so the gap between one source's reloads holds whichever screen asked (docs/library.md)
    internal val titlesQueue: TitlesQueue by lazy { TitlesQueue(scope, clock, pacers::blockedFor) { reloadTitles(it) } }
    internal val titlesChanges: kotlinx.coroutines.flow.MutableSharedFlow<String> = newTitlesChanges()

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
        io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService(this, onApplied = { rematchAfterSync(it) })
    }

    /** Watch together sessions and their temporary links. */
    public val watchTogether: io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether by lazy {
        io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether(syncHost.deviceName, clock, ioDispatcher)
    }

    internal val started: java.util.concurrent.atomic.AtomicBoolean = java.util.concurrent.atomic.AtomicBoolean()
    internal val startupChannel: Channel<StartupNotice> = Channel(Channel.UNLIMITED)
}
