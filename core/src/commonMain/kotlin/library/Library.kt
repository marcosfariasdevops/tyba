package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.network.appHttpClient
import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.core.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.Pacers
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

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
    relayPeers: io.gitlab.marcosfariasdev.tyba.core.sync.RelayPeers? = null,
    /** Files the app can rebuild (images, converted subtitles, transcripts); the platform's cache dir, not the temp dir (ADR 0062). */
    public val cacheDir: java.io.File = java.io.File(System.getProperty("java.io.tmpdir"), "tyba-cache"),
) {
    /** Which sources go through a paired device now (ADR 0037). */
    public val sourceRelay: io.gitlab.marcosfariasdev.tyba.core.sync.SourceRelay by lazy {
        io.gitlab.marcosfariasdev.tyba.core.sync.SourceRelay(this, relayPeers ?: io.gitlab.marcosfariasdev.tyba.core.sync.SyncRelayPeers { deviceSync })
    }
    public val subscriptions: Subscriptions by lazy { Subscriptions(this) }
    public val branding: BrandingCache by lazy { BrandingCache(this) }
    public val playlistThumbs: PlaylistThumbnailCache by lazy { PlaylistThumbnailCache() }
    // why: one shared lookup for every card ("source/itemId" -> status), so a list runs two queries, not two per card
    internal val itemStatuses: StateFlow<Map<String, ItemStatus>> by lazy {
        combine(db.history().observe(), db.downloads().observe()) { history, downloads ->
            val done = downloads.filter { it.status == DownloadStatus.DONE }.map { "${it.source}/${it.itemId}" }.toSet()
            val byKey = history.associate { "${it.source}/${it.itemId}" to ItemStatus(it.finished, watchProgress(it.finished, it.positionMillis, it.durationMillis)) }
            (byKey.keys + done).associateWith { (byKey[it] ?: ItemStatus.NONE).copy(downloaded = it in done) }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    }
    // why: a screen reads many prefs in its first frame; one in-memory copy of the rows, kept current by the table's own flow, lets it do so without a query per pref (null until the first read)
    internal val prefRows: StateFlow<Map<String, String>?> by lazy {
        db.settings().observeAll().map { rows -> rows.associate { it.key to it.value } }.stateIn(scope, SharingStarted.Eagerly, null)
    }
    internal val categorizing: Mutex = Mutex()
    // why: extension store writes, run one at a time in call order; a single-thread dispatcher did not order them, since each write suspends inside Room and lets the next one start
    internal val storeWrites: Channel<suspend () -> Unit> by lazy {
        Channel<suspend () -> Unit>(Channel.UNLIMITED).also { ch ->
            scope.launch(Dispatchers.IO) { for (write in ch) runCatching { write() } }.invokeOnCompletion { ch.close() }
        }
    }
    internal val refreshing: Refresh by lazy { Refresh(this) }
    /** Whether a refresh round runs and its progress, for every screen. */
    public val updates: StateFlow<UpdatesState> get() = refreshing.state
    @Volatile internal var avatarJob: Job? = null
    internal val onScreenAvatars: Mutex = Mutex()
    internal val avatarsAsked: MutableSet<SubKey> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    // why: the platform sets it (Android's ConnectivityManager, the desktop's network portal); unknown counts as unmetered
    public val metered: MutableStateFlow<Boolean> = MutableStateFlow(false)
    /** The platform posts these; set once at start. See [NewUploadsPref]. */
    @Volatile public var onNewUploads: (suspend (List<FeedItem>) -> Unit)? = null
    /** How this platform finds other devices and what they call this one; set before [deviceSync] is first used. */
    @Volatile public var syncDiscovery: io.gitlab.marcosfariasdev.tyba.core.sync.Discovery = io.gitlab.marcosfariasdev.tyba.core.sync.NoDiscovery
    @Volatile public var platformDeviceName: String = "tyba"
    /** This device's system as its peers show it, "Android 16 · Google Pixel 8"; the platform sets it. */
    @Volatile public var platformDescription: String? = null
    /** This build's version as its peers show it; the platform sets it. */
    @Volatile public var appVersion: String? = null
    /** Device sync (ADR 0028). */
    public val deviceSync: io.gitlab.marcosfariasdev.tyba.core.sync.SyncService by lazy {
        io.gitlab.marcosfariasdev.tyba.core.sync.SyncService(this, syncDiscovery, platformDeviceName, onApplied = { rematchAfterSync(it) })
    }
    // why: the platform sets it (Android: only on an unmetered network, ADR 0037); while false the device offers no relay and refuses tunnels
    public val relayAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)
    // why: Android turns this off a while after the app leaves the screen, since Doze would cut the connections anyway
    public val deviceSyncAllowed: MutableStateFlow<Boolean> = MutableStateFlow(true)
    internal val started: java.util.concurrent.atomic.AtomicBoolean = java.util.concurrent.atomic.AtomicBoolean()
    internal val startupChannel: Channel<StartupNotice> = Channel(Channel.UNLIMITED)
}
