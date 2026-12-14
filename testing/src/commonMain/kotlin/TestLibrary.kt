package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.appClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.repositoryModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.lockModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.readerModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.startupModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayPeers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackersModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchModule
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
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.random.Random

// why: Room runs queries and invalidation on its own IO dispatcher, which a Compose test clock never sees, so waitForIdle returned before the first rows arrived; Unconfined runs them on the caller, inside the frame the test waits for
public fun testDatabase(queryDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).build()

/**
 * A [Library] over a graph of its own, each piece of the core graph a parameter with the value the app's own definition gives it
 * (`coreModule`), except the directories, which go to the temp dir. A test passes only what it pins.
 */
// why: named like the class so the tests that built a Library by hand keep their calls; the class takes only a Koin graph, so a call
// with a database resolves to this function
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
    // why: a library built by hand gets its own graph over the same modules as the app's, with these parts in place of the platform's.
    // It is never closed: it holds only singles over these parts, which the test that made the library owns and closes. The modules are fresh
    // per graph (getters), since Koin keeps a single's instance in its module
    val graph = koinApplication {
        modules(
            coreModule(ioDispatcher, defaultDispatcher),
            repositoryModule,
            syncModule,
            watchModule,
            networkModule,
            trackersModule,
            integrationsModule,
            titlesModule,
            readerModule,
            lockModule,
            startupModule,
            libraryModule,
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
                single { syncHost }
                tunnel?.let { t -> single<Tunnel> { t } }
                relayPeers?.let { r -> single<RelayPeers> { r } }
            },
        )
    }.koin
    return graph.get<Library>().also { rememberGraph(it, graph) }
}

// why: a shim below with a test's old call needs a part the library keeps internal (its database); the graph built for it has the part.
// The libraries are held weakly, which only the platform can do
internal expect fun rememberGraph(library: Library, graph: Koin)

internal expect fun graphOf(library: Library): Koin?

/** The graph [Library] built this library over, for a part the library does not name; only for a library made by this file's builders. */
public fun Library.testGraph(): Koin = checkNotNull(graphOf(this)) { "make the library with Library(db) or testLibrary()" }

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
