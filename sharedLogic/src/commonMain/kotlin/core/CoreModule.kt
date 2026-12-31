package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named

/** The app's process-wide `CoroutineScope` on the main thread. The entry point's platform module binds it, since the desktop's `main` makes it before the graph (ADR 0002). */
public val AppScope: Qualifier = named("appScope")

/** The `CoroutineScope` background work runs on: a supervisor over [IoDispatcher], so one failed job does not end the others. */
public val BackgroundScope: Qualifier = named("backgroundScope")

/** The wall clock, a `() -> Long` in epoch milliseconds; tests pin their own. */
public val Clock: Qualifier = named("clock")

/** The app's HTTP client for media/download fetches: it never follows redirects by itself so session headers are re-resolved per hop. */
public val MediaHttpClient: Qualifier = named("mediaHttpClient")

public val LocalTranslationClient: Qualifier = named("localTranslationClient")

/** The `CoroutineDispatcher` for blocking IO. */
public val IoDispatcher: Qualifier = named("ioDispatcher")

/** The `CoroutineDispatcher` for CPU-bound work. */
public val DefaultDispatcher: Qualifier = named("defaultDispatcher")

/** The SQLite file of `TybaDatabase`, an Okio `Path` the platform module binds; its Room builder opens the database there. */
public val DatabaseFile: Qualifier = named("databaseFile")

/** Files the app can rebuild (images, converted subtitles, transcripts): the platform's cache dir, not the temp dir (docs/network.md). The platform module binds it. */
public val CacheDir: Qualifier = named("cacheDir")

/** The app's own copies of books opened from this device (docs/reader.md), never a downloads location. The platform module binds it. */
public val BooksDir: Qualifier = named("booksDir")

/** The app's HTTP client on [network]: a non-2xx response throws, and a request gives up after 30 s. */
public fun appClient(network: AppNetwork): HttpClient = network.httpClient {
    expectSuccess = true
    install(HttpTimeout) { requestTimeoutMillis = 30_000 }
}
