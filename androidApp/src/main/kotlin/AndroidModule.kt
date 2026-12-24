package io.gitlab.marcosfariasdev.tyba

import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloadHost
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.player.Media3Files
import io.gitlab.marcosfariasdev.tyba.secrets.KeystoreVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.androidDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.androidSyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.androidTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.JlibtorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.SocksBridge
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentBridge
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClientIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import java.io.File

/** Where the core module's files live on Android (ADR 0002): the database in the app's database dir, the cache in its cache dir, books in its files dir. */
// why: a getter, so each graph gets its own module (see repositoryModule)
internal val androidCoreModule: Module get() = module {
    includes(androidDatabaseModule)
    single<Path>(DatabaseFile) { androidContext().getDatabasePath("tyba.db").toOkioPath() }
    single<Path>(CacheDir) { androidContext().cacheDir.toOkioPath() }
    single<Path>(BooksDir) { File(androidContext().filesDir, "books").toOkioPath() }
}

/** Android's platform module (ADR 0002): what the shared modules take from this platform, each built once per process on the application context. */
// why: a getter, so each graph gets its own module (see repositoryModule)
internal val androidModule: Module get() = module {
    includes(androidCoreModule)
    single<CoroutineScope>(AppScope) { MainScope() }
    // why: ADR 0023, the vault seals the secret settings at rest; it reaches the Keystore only on the first seal or open
    single<SecretVault> { KeystoreVault() }
    single<SyncHost> { androidSyncHost(androidContext()) }
    single<SyncSockets> { JsseSyncSockets() }
    single<LoopbackRedirects> { SocketLoopbackRedirects(get(IoDispatcher)) }
    single<NetworkEngine.Factory> { OkHttpNetworkEngine }
    single<LoopbackProxies> { SocketLoopbackProxies(get()) }
    // why: a factory, since who opens one also closes it with its connections, and torrents and Telegram do not share a run
    factory<LoopbackSocks> { SocketLoopbackSocks(get<AppNetwork>()::dialLikeApp) }
    single<FileServer> { Media3Files() }
    single<Tunnel> { androidTunnel(androidContext(), get()) }
    single<TorrentEngine> { JlibtorrentEngine(get(IoDispatcher)) }
    single<TorrentBridge> { SocksBridge(get<AppNetwork>()::dialLikeApp) }
    single {
        AndroidStart(
            context = androidContext(),
            appNetwork = get(),
            tunnelControl = get(),
            network = get(),
            device = get(),
            prefs = get(),
            syncHost = get(),
            watchTogether = get(),
        )
    }
    single { AndroidPlayerPlatform(androidContext(), get()) } bind PlayerPlatform::class
    single<PlayerEngine> { get<AndroidPlayerPlatform>().engine }
    single<DownloadHost> { AndroidDownloadHost(androidContext()) }
    single {
        TrackerConfig(
            mapOf(
                TrackerService.ANILIST to TrackerClient(TrackerClientIds.ANILIST_ANDROID, TrackerRedirects.ANILIST_ANDROID),
                TrackerService.MAL to TrackerClient(TrackerClientIds.MAL_ANDROID, TrackerRedirects.MAL_ANDROID),
            ),
            loopback = false,
        )
    }
}
