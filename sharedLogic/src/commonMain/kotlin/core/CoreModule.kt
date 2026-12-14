package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.RoomDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path
import org.koin.core.module.Module
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** The app's process-wide `CoroutineScope` on the main thread. The entry point's platform module binds it, since the desktop's `main` makes it before the graph (ADR 0002). */
public val AppScope: Qualifier = named("appScope")

/** The `CoroutineScope` background work runs on: a supervisor over [IoDispatcher], so one failed job does not end the others. */
public val BackgroundScope: Qualifier = named("backgroundScope")

/** The wall clock, a `() -> Long` in epoch milliseconds; tests pin their own. */
public val Clock: Qualifier = named("clock")

/** The `CoroutineDispatcher` for blocking IO. */
public val IoDispatcher: Qualifier = named("ioDispatcher")

/** The `CoroutineDispatcher` for CPU-bound work. */
public val DefaultDispatcher: Qualifier = named("defaultDispatcher")

/** The SQLite file of [TybaDatabase], an Okio `Path` the platform module binds. */
public val DatabaseFile: Qualifier = named("databaseFile")

/** Files the app can rebuild (images, converted subtitles, transcripts): the platform's cache dir, not the temp dir (docs/network.md). The platform module binds it. */
public val CacheDir: Qualifier = named("cacheDir")

/** The app's own copies of books opened from this device (docs/reader.md), never a downloads location. The platform module binds it. */
public val BooksDir: Qualifier = named("booksDir")

/** The app's HTTP client: a non-2xx response throws, and a request gives up after 30 s. */
public fun appClient(): HttpClient = appHttpClient {
    expectSuccess = true
    install(HttpTimeout) { requestTimeoutMillis = 30_000 }
}

/** Room's builder for the database at [file], on the platform's own Room entry point. */
internal expect fun Scope.tybaDatabaseBuilder(file: Path): RoomDatabase.Builder<TybaDatabase>

/**
 * The app's infrastructure, the same on every platform (ADR 0002): the database and its DAOs, the HTTP clients, the background scope,
 * the clock, the dispatchers, the settings ([PrefStore]), the platform's [DeviceState] and the [NetworkPolicy] over them, the extensions' pacers,
 * chat connector and store write queue. The platform module binds [AppScope], [DatabaseFile], [CacheDir], [BooksDir] and the `Library`,
 * whose `SyncHost` this module hands out.
 */
public val coreModule: Module = coreModule()

/** [coreModule] over [ioDispatcher] and [defaultDispatcher]; a test can pass its own. */
public fun coreModule(ioDispatcher: CoroutineDispatcher = Dispatchers.IO, defaultDispatcher: CoroutineDispatcher = Dispatchers.Default): Module = module {
    single { tybaDatabaseBuilder(get(DatabaseFile)).tyba() }
    single { get<TybaDatabase>().subscriptions() }
    single { get<TybaDatabase>().groups() }
    single { get<TybaDatabase>().feed() }
    single { get<TybaDatabase>().extensions() }
    single { get<TybaDatabase>().settings() }
    single { get<TybaDatabase>().history() }
    single { get<TybaDatabase>().queue() }
    single { get<TybaDatabase>().downloads() }
    single { get<TybaDatabase>().playlists() }
    single { get<TybaDatabase>().channelCache() }
    single { get<TybaDatabase>().refreshLease() }
    single { get<TybaDatabase>().itemCategories() }
    single { get<TybaDatabase>().partProgress() }
    single { get<TybaDatabase>().watchSessions() }
    single { get<TybaDatabase>().mediaLinks() }
    single { get<TybaDatabase>().externalIds() }
    single { get<TybaDatabase>().bookmarks() }
    single { get<TybaDatabase>().bookHighlights() }
    single { get<TybaDatabase>().updates() }
    single { get<TybaDatabase>().matches() }
    single { get<TybaDatabase>().tracked() }
    single { get<TybaDatabase>().customCovers() }
    single { get<TybaDatabase>().pinnedThumbnails() }
    single { get<TybaDatabase>().storedThumbnails() }
    single { get<TybaDatabase>().customVolumes() }
    single { get<TybaDatabase>().seriesGrouping() }
    single { get<TybaDatabase>().pendingProgress() }
    single { get<TybaDatabase>().trackerRecords() }
    single { get<TybaDatabase>().sync() }
    single { appClient() }
    single<HttpFetcher> { KtorFetcher() }
    single(IoDispatcher) { ioDispatcher }
    single(DefaultDispatcher) { defaultDispatcher }
    // why: process-wide like the Library it serves, so nothing cancels it; tests that build a graph cancel it themselves
    single<CoroutineScope>(BackgroundScope) { CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher)) }
    single<() -> Long>(Clock) { { System.currentTimeMillis() } }
    single { Pacers() }
    single<ChatConnector> { KtorChatConnector() }
    // why: one queue for the extensions' store and WebView session writes, shared by the repository and the runtimes it opens
    single { StoreWrites(get(BackgroundScope), get(IoDispatcher)) }
    single { PrefStore(get(), get(BackgroundScope)) }
    single { DeviceState() }
    // why: the platform builds its sync host with the library (`newLibrary`), so the graph takes that one
    single<SyncHost> { get<Library>().syncHost }
    single { NetworkPolicy(get(), get(), get(), get(Clock), get()) }
}
