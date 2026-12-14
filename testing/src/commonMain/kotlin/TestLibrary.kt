package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.Path
import kotlin.random.Random

// why: Room runs queries and invalidation on its own IO dispatcher, which a Compose test clock never sees, so waitForIdle returned before the first rows arrived; Unconfined runs them on the caller, inside the frame the test waits for
public fun testDatabase(queryDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(queryDispatcher).build()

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
