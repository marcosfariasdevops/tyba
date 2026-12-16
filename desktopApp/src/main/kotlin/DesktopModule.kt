package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopCacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopSyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClientIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import java.io.File

/** The desktop's platform module (ADR 0002): what the shared modules take from this platform, each built once per process. */
internal fun desktopModule(scope: CoroutineScope, appVersion: suspend () -> String, window: () -> WindowState?): Module = module {
    includes(desktopDatabaseModule)
    single<CoroutineScope>(AppScope) { scope }
    // why: the core module's files: the database and books under XDG_DATA_HOME/tyba, the cache under XDG_CACHE_HOME/tyba; resolving the
    // database file creates the data dir, since Room does not make a missing parent directory
    single<Path>(DatabaseFile) { File(desktopDataDir().apply { mkdirs() }, "tyba.db").toOkioPath() }
    single<Path>(CacheDir) { desktopCacheDir().toOkioPath() }
    single<Path>(BooksDir) { File(desktopDataDir(), "books").toOkioPath() }
    single<SyncHost> { desktopSyncHost(appVersion) }
    single<SyncSockets> { JsseSyncSockets() }
    single<LoopbackRedirects> { SocketLoopbackRedirects(get(IoDispatcher)) }
    single<NetworkEngine.Factory> { OkHttpNetworkEngine }
    single<LoopbackProxies> { SocketLoopbackProxies(get()) }
    single<Tunnel> { desktopTunnel(get()) }
    single { ProxyBridge(get(), get()) }
    single { DesktopPlayerPlatform(scope, window = window, network = get(), proxy = get<ProxyBridge>()::url) } bind PlayerPlatform::class
    single<PlayerEngine> { get<DesktopPlayerPlatform>().engine }
    single<DownloadHost> { DesktopDownloadHost(desktopDataDir(), get<DeviceState>().metered, get<ProxyBridge>()::url) }
    single { TrackerConfig(TrackerClientIds.ANILIST_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, TrackerClientIds.MAL_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, loopback = true) }
}
