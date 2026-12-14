package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.appClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.repositoryModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem
import okio.Path
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.random.Random

// why: Room runs queries and invalidation on its own IO dispatcher, which a Compose test clock never sees, so waitForIdle returned before the first rows arrived; Unconfined runs them on the caller, inside the frame the test waits for
public fun testDatabase(queryDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).build()

/**
 * A [Library] built by hand instead of by Koin, each piece of the core graph a parameter with the value the app's own definition
 * gives it (`coreModule`), except the directories, which go to the temp dir. A test passes only what it pins.
 */
// why: named like the class so the tests that built a Library before Koin did keep their calls; the constructor takes the whole core
// graph with no defaults, so a call that leaves any of it out resolves to this function
public fun Library(
    db: TybaDatabase,
    http: HttpClient = appClient(),
    extensionHttp: HttpFetcher = KtorFetcher(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    clock: () -> Long = { System.currentTimeMillis() },
    chatConnector: ChatConnector = KtorChatConnector(),
    pacers: Pacers = Pacers(),
    relayPeers: RelayPeers? = null,
    cacheDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-cache",
    booksDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books",
    syncHost: SyncHost = SyncHost(),
    tunnel: Tunnel? = null,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    webView: WebViewBackend? = null,
    secretVault: SecretVault? = null,
): Library {
    val prefs = PrefStore(db, scope, secretVault)
    val device = DeviceState().apply { this.webView = webView }
    lateinit var library: Library
    // why: the repositories that left Library come from Koin; a library built by hand gets its own graph over the same parts. It is never
    // closed: it holds only singles over these parts, which the test that made the library owns and closes. The modules are fresh per
    // graph (getters), since Koin keeps a single's instance in its module
    val graph = koinApplication {
        modules(
            coreModule(ioDispatcher, defaultDispatcher),
            repositoryModule,
            syncModule,
            titlesModule,
            module {
                single<TybaDatabase> { db }
                single<HttpClient> { http }
                single<HttpFetcher> { extensionHttp }
                single<CoroutineScope>(BackgroundScope) { scope }
                single<() -> Long>(Clock) { clock }
                single<ChatConnector> { chatConnector }
                single { pacers }
                single { prefs }
                single(CacheDir) { cacheDir }
                single(BooksDir) { booksDir }
                single { device }
                single { library }
            },
        )
    }.koin
    library = Library(
        db,
        http,
        extensionHttp,
        scope,
        clock,
        chatConnector,
        pacers,
        lazy { graph.get<StoreWrites>() },
        cacheDir,
        booksDir,
        ioDispatcher,
        defaultDispatcher,
        prefs,
        device,
        lazy { NetworkPolicy(device, prefs, db.subscriptions(), clock, syncHost) },
        graph,
        relayPeers,
        syncHost,
        tunnel,
    )
    return library
}

public fun testLibrary(
    http: HttpClient = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true },
    extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
    now: Long = 1_000_000L,
    db: TybaDatabase = testDatabase(),
    clock: () -> Long = { now },
    syncHost: SyncHost = SyncHost(),
    tunnel: Tunnel? = null,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    booksDir: Path = (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books-${Random.nextLong().toULong()}").also { systemFileSystem().createDirectories(it) },
    webView: WebViewBackend? = null,
    secretVault: SecretVault? = null,
): Library = Library(db, http, extensionHttp, CoroutineScope(dispatcher), clock, syncHost = syncHost, tunnel = tunnel, booksDir = booksDir, webView = webView, secretVault = secretVault)
