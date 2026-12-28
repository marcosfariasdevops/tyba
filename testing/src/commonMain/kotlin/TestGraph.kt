package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.LocalTranslationClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MediaHttpClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.repositoryModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.lockModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.readerModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.startupModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.telegramModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackersModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import okio.FileSystem
import okio.Path
import org.koin.core.Koin
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.random.Random
import kotlin.time.Clock as TimeClock

/**
 * The sharedLogic Koin graph over an in-memory database and the test's parts, with each part looked up by type when first read. It holds
 * the modules of `sharedLogicModules` but `downloadModule` and `playerModule`, whose download queue and player controller need a platform
 * host (see `DownloadManager(graph, host)` and `PlayerController(graph, engine, scope)`). A test passes only the parts it pins
 * (`testGraph(clock = ...)`) and reads the repositories and services it checks; the graph is never closed, since it holds only singles over
 * these parts, which the test that made it owns and closes.
 */
public class TestGraph(public val koin: Koin) {
    /** A part of the graph that this class does not name. */
    public inline fun <reified T : Any> get(qualifier: Qualifier? = null): T = koin.get<T>(qualifier)

    /** The database. */
    public val db: TybaDatabase by lazy { koin.get() }
    public val http: HttpClient by lazy { koin.get() }
    public val extensionHttp: HttpFetcher by lazy { koin.get() }

    /** [BackgroundScope]. */
    public val scope: CoroutineScope by lazy { koin.get(BackgroundScope) }

    /** Ends the work on [scope] and waits for it; a test that closes [db] calls this first. */
    // why: closing the DB under a running repository flow crashes SQLite natively (SIGSEGV) and fails later work with "Connection pool is closed", which the next runTest of the same JVM reports as its own failure
    public suspend fun stop() {
        scope.coroutineContext[Job]?.cancelAndJoin()
    }

    /** [Clock]. */
    public val clock: () -> Long by lazy { koin.get(Clock) }
    public val chatConnector: ChatConnector by lazy { koin.get() }
    public val pacers: Pacers by lazy { koin.get() }

    /** [CacheDir]. */
    public val cacheDir: Path by lazy { koin.get(CacheDir) }

    /** [BooksDir]. */
    public val booksDir: Path by lazy { koin.get(BooksDir) }

    /** [IoDispatcher]. */
    public val ioDispatcher: CoroutineDispatcher by lazy { koin.get(IoDispatcher) }
    public val prefs: PrefStore by lazy { koin.get() }
    public val device: DeviceState by lazy { koin.get() }
    public val syncHost: SyncHost by lazy { koin.get() }
    public val syncSockets: SyncSockets by lazy { koin.get() }
    public val network: AppNetwork by lazy { koin.get() }
    public val loopbackProxies: LoopbackProxies by lazy { koin.get() }
    public val networkPolicy: NetworkPolicy by lazy { koin.get() }
    public val networkPreferences: NetworkPreferences by lazy { koin.get() }
    public val tunnelControl: TunnelControl by lazy { koin.get() }
    public val sourceRelay: SourceRelay by lazy { koin.get() }
    public val sourceCalls: SourceCalls by lazy { koin.get() }
    public val gatekeeper: ContentGatekeeper by lazy { koin.get() }
    public val browse: BrowseRepository by lazy { koin.get() }
    public val extensions: ExtensionRepository by lazy { koin.get() }
    public val channels: ChannelRepository by lazy { koin.get() }
    public val seriesRepository: SeriesRepository by lazy { koin.get() }
    public val bookmarkRepository: BookmarkRepository by lazy { koin.get() }
    public val localBooks: LocalBookRepository by lazy { koin.get() }
    public val playlistRepository: PlaylistRepository by lazy { koin.get() }
    public val queueRepository: QueueRepository by lazy { koin.get() }
    public val mediaLinkRepository: MediaLinkRepository by lazy { koin.get() }
    public val tracking: TrackingRepository by lazy { koin.get() }
    public val backup: BackupRepository by lazy { koin.get() }
    public val streams: StreamRepository by lazy { koin.get() }
    public val feed: FeedRepository by lazy { koin.get() }
    public val subscriptions: SubscriptionRepository by lazy { koin.get() }
    public val titles: TitlesReload by lazy { koin.get() }
    public val history: HistoryRepository by lazy { koin.get() }
    public val inbox: InboxRepository by lazy { koin.get() }
    public val groups: GroupRepository by lazy { koin.get() }
    public val artwork: ArtworkRepository by lazy { koin.get() }
    public val branding: BrandingCache by lazy { koin.get() }
    public val trackerLogin: TrackerLogin by lazy { koin.get() }
    public val trackerSignIns: TrackerSignIns by lazy { koin.get() }
    public val deviceSync: SyncService by lazy { koin.get() }
    public val thisDevice: ThisDevice by lazy { koin.get() }
    public val watchTogether: WatchTogether by lazy { koin.get() }
    public val startup: AppStartup by lazy { koin.get() }
    public val workReader: WorkReaderSettings by lazy { koin.get() }
    public val lockSecrets: LockSecrets by lazy { koin.get() }
    public val linkResolver: LinkResolver by lazy { koin.get() }
}

/**
 * A [TestGraph] over [db], each piece of the core graph a parameter with the value the app's own definition gives it (`coreModule`): a
 * null client, fetcher or chat connector keeps the graph's own over its [AppNetwork]. The directories go to the temp dir. The platform's
 * services ([syncSockets], [loopbackRedirects], [networkEngine], [loopbackProxies]) are the real ones unless the test passes a fake from
 * :testing; a null [loopbackProxies] follows [networkEngine], real over `OkHttpNetworkEngine` and [FakeLoopbackProxies] over any other. Telegram is unavailable without a [telegramHost].
 * The app lock asks for its own PIN or password, as on the desktop, unless [lockCheck] says otherwise.
 */
public fun TestGraph(
    db: TybaDatabase,
    http: HttpClient? = null,
    extensionHttp: HttpFetcher? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    clock: () -> Long = { TimeClock.System.now().toEpochMilliseconds() },
    chatConnector: ChatConnector? = null,
    pacers: Pacers = Pacers(),
    relayPeers: RelayPeers? = null,
    cacheDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-cache-${Random.nextLong().toULong()}",
    booksDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books",
    syncHost: SyncHost = SyncHost(),
    tunnel: Tunnel? = null,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    webView: WebViewBackend? = null,
    secretVault: SecretVault? = null,
    syncSockets: SyncSockets = JsseSyncSockets(),
    loopbackRedirects: LoopbackRedirects = SocketLoopbackRedirects(ioDispatcher),
    networkEngine: NetworkEngine.Factory = OkHttpNetworkEngine,
    loopbackProxies: LoopbackProxies? = null,
    telegramHost: TelegramHost? = null,
    loopbackSocks: LoopbackSocks? = null,
    torrentEngine: TorrentEngine? = FakeTorrentEngine(),
    fileServer: FileServer = FakeFileServer(),
    builtInSources: List<BuiltInSources> = emptyList(),
    lockCheck: LockCheck = LockCheck.SECRET,
): TestGraph {
    val prefs = PrefStore(db, scope, secretVault)
    val device = DeviceState().apply { this.webView = webView }
    // why: the modules are fresh per graph (getters), since Koin keeps a single's instance in its module
    return TestGraph(
        koinApplication {
            modules(
                coreModule(ioDispatcher, defaultDispatcher),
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
                module {
                    single<TybaDatabase> { db }
                    http?.let { h ->
                        single<HttpClient> { h }
                        single(MediaHttpClient) { h }
                        single(LocalTranslationClient) { h }
                    }
                    extensionHttp?.let { e -> single<HttpFetcher> { e } }
                    single<CoroutineScope>(BackgroundScope) { scope }
                    single<() -> Long>(Clock) { clock }
                    chatConnector?.let { c -> single<ChatConnector> { c } }
                    single { pacers }
                    single { prefs }
                    single(CacheDir) { cacheDir }
                    single(BooksDir) { booksDir }
                    single { device }
                    single { syncHost }
                    single { syncSockets }
                    single { loopbackRedirects }
                    single { networkEngine }
                    // why: SocketLoopbackProxies' relay clients extend the OkHttp engine's client, so another engine gets the fake proxies
                    single<LoopbackProxies> { loopbackProxies ?: if (networkEngine === OkHttpNetworkEngine) SocketLoopbackProxies(get()) else FakeLoopbackProxies() }
                    telegramHost?.let { t -> single<TelegramHost> { t } }
                    loopbackSocks?.let { s -> single<LoopbackSocks> { s } }
                    tunnel?.let { t -> single<Tunnel> { t } }
                    torrentEngine?.let { e -> single<TorrentEngine> { e } }
                    single<FileServer> { fileServer }
                    single<LockCheck> { lockCheck }
                    relayPeers?.let { r -> single<RelayPeers> { r } }
                    // why: named by their place, since the tests' providers share one type and a second definition of it would replace the first
                    builtInSources.forEachIndexed { i, b -> single<BuiltInSources>(named("built-in-$i")) { b } }
                },
            )
        }.koin,
    )
}

/** A [TestGraph] with a mock HTTP client that answers 404, a clock fixed at [now] and a fresh in-memory database and books directory. */
public fun testGraph(
    http: HttpClient = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true },
    extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
    now: Long = 1_000_000L,
    db: TybaDatabase = testDatabase(),
    clock: () -> Long = { now },
    syncHost: SyncHost = SyncHost(),
    tunnel: Tunnel? = null,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    booksDir: Path = (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books-${Random.nextLong().toULong()}").also { systemFileSystem().createDirectories(it) },
    webView: WebViewBackend? = null,
    secretVault: SecretVault? = null,
    syncSockets: SyncSockets = JsseSyncSockets(),
    loopbackRedirects: LoopbackRedirects = SocketLoopbackRedirects(Dispatchers.IO),
    networkEngine: NetworkEngine.Factory = OkHttpNetworkEngine,
    loopbackProxies: LoopbackProxies? = null,
    telegramHost: TelegramHost? = null,
    loopbackSocks: LoopbackSocks? = null,
    torrentEngine: TorrentEngine? = FakeTorrentEngine(),
    fileServer: FileServer = FakeFileServer(),
    builtInSources: List<BuiltInSources> = emptyList(),
    lockCheck: LockCheck = LockCheck.SECRET,
): TestGraph = TestGraph(
    db,
    http,
    extensionHttp,
    CoroutineScope(dispatcher),
    clock,
    syncHost = syncHost,
    tunnel = tunnel,
    defaultDispatcher = defaultDispatcher,
    booksDir = booksDir,
    webView = webView,
    secretVault = secretVault,
    syncSockets = syncSockets,
    loopbackRedirects = loopbackRedirects,
    networkEngine = networkEngine,
    loopbackProxies = loopbackProxies,
    telegramHost = telegramHost,
    loopbackSocks = loopbackSocks,
    torrentEngine = torrentEngine,
    fileServer = fileServer,
    builtInSources = builtInSources,
    lockCheck = lockCheck,
)
