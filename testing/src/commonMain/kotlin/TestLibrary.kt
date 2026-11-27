package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

public fun testDatabase(): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build()

public fun testLibrary(
    http: HttpClient = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true },
    extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
    now: Long = 1_000_000L,
    db: TybaDatabase = testDatabase(),
    clock: () -> Long = { now },
    syncHost: SyncHost = SyncHost(),
    tunnel: Tunnel? = null,
): Library = Library(db, http, extensionHttp, CoroutineScope(Dispatchers.Unconfined), clock, syncHost = syncHost, tunnel = tunnel)
