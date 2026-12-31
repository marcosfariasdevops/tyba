package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.RoomDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Route
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.RoomSettingsStorage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SettingsStorage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Clock as TimeClock

/**
 * The app's infrastructure, the same on every platform (ADR 0002): the database and its DAOs, the HTTP clients, the background scope,
 * the clock, the dispatchers, the settings ([PrefStore]), the platform's [DeviceState] and the [NetworkPolicy] over them, the extensions' pacers,
 * chat connector, WebView proxies and store write queue. The platform module binds [AppScope], Room's `RoomDatabase.Builder` over [DatabaseFile], [CacheDir],
 * [BooksDir] and the platform's `SyncHost`.
 */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val coreModule: Module get() = coreModule()

/** [coreModule] over [ioDispatcher] and [defaultDispatcher]; a test can pass its own. */
public fun coreModule(ioDispatcher: CoroutineDispatcher = Dispatchers.IO, defaultDispatcher: CoroutineDispatcher = Dispatchers.Default): Module = module {
    // why: Room's builder is the platform's entry point (a Context on Android, a file path on the desktop), so the platform module binds it
    // (androidDatabaseModule, desktopDatabaseModule) and the configuration every platform shares is applied here
    single { get<RoomDatabase.Builder<TybaDatabase>>().tyba(get(IoDispatcher)) }
    single { get<TybaDatabase>().subscriptions() }
    single { get<TybaDatabase>().groups() }
    single { get<TybaDatabase>().feed() }
    single { get<TybaDatabase>().extensions() }
    single { get<TybaDatabase>().settings() }
    single { get<TybaDatabase>().history() }
    single { get<TybaDatabase>().queue() }
    single { get<TybaDatabase>().downloads() }
    single { get<TybaDatabase>().playlists() }
    single { get<TybaDatabase>().translationHistory() }
    single { get<TybaDatabase>().translationUsage() }
    single { get<TybaDatabase>().extensionUsage() }
    single { get<TybaDatabase>().channelCache() }
    single { get<TybaDatabase>().textVariants() }
    single { get<TybaDatabase>().refreshLease() }
    single { get<TybaDatabase>().itemCategories() }
    single { get<TybaDatabase>().partProgress() }
    single { get<TybaDatabase>().watchSessions() }
    single { get<TybaDatabase>().mediaLinks() }
    single { get<TybaDatabase>().externalIds() }
    single { get<TybaDatabase>().bookmarks() }
    single { get<TybaDatabase>().bookHighlights() }
    single { get<TybaDatabase>().followStates() }
    single { get<TybaDatabase>().inbox() }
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
    single { appClient(get()) }
    single(LocalTranslationClient) {
        get<AppNetwork>().httpClient(Route.LOCAL_ONLY) {
            followRedirects = false
            expectSuccess = false
        }
    }
    single(MediaHttpClient) {
        get<AppNetwork>().httpClient {
            followRedirects = false
            expectSuccess = false
        }
    }
    single<HttpFetcher> { KtorFetcher(get<AppNetwork>()) }
    single(IoDispatcher) { ioDispatcher }
    single(DefaultDispatcher) { defaultDispatcher }
    // why: process-wide, so nothing cancels it; tests that build a graph cancel it themselves
    single<CoroutineScope>(BackgroundScope) { CoroutineScope(SupervisorJob() + get<CoroutineDispatcher>(IoDispatcher)) }
    single<() -> Long>(Clock) { { TimeClock.System.now().toEpochMilliseconds() } }
    single { Pacers() }
    single<ChatConnector> { KtorChatConnector(get<AppNetwork>()) }
    single { WebViewProxies(get(), get()) }
    // why: one queue for the extensions' store and WebView session writes, shared by the repository and the runtimes it opens
    single { StoreWrites(get(BackgroundScope)) }
    single<SettingsStorage> { RoomSettingsStorage(get()) }
    single { PrefStore(get(), get(BackgroundScope), getOrNull()) }
    single { DeviceState() }
    single { NetworkPolicy(get(), get(), get(), get(Clock), get()) }
}
