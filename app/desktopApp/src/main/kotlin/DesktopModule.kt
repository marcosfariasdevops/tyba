package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.desktop.secrets.desktopSecretVault
import io.gitlab.marcosfariasdev.tyba.desktop.voice.DesktopMicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.desktop.voice.openDesktopMicrophone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopCacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopSyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopTelegramHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopTunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SocketFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.JlibtorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.JniTinyTranslate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.TinyTranslateAdapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.JniTinyAsr
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.TinyAsrAdapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import java.io.File

/**
 * The desktop's platform module (ADR 0002): what the shared modules take from this platform, each built once per process.
 * [vault] is this OS's secret store; a [SecretVault] is bound only when it has one, and `PrefStore` seals secret settings with it.
 */
internal fun desktopModule(scope: CoroutineScope, appVersion: suspend () -> String, vault: () -> SecretVault? = ::desktopSecretVault, window: () -> WindowState?): Module = module {
    includes(desktopDatabaseModule)
    single<CoroutineScope>(AppScope) { scope }
    vault()?.let { v -> single<SecretVault> { v } }
    // why: the core module's files: the database, books and downloads under the platform data dir (XDG on Linux, LOCALAPPDATA\Tyba on
    // Windows, Application Support/Tyba on macOS), the cache under the platform cache dir; resolving the database file creates the data
    // dir, since Room does not make a missing parent directory
    single<Path>(DatabaseFile) { File(desktopDataDir().apply { mkdirs() }, "tyba.db").toOkioPath() }
    single<Path>(CacheDir) { desktopCacheDir().toOkioPath() }
    // why: a definition of its own, so the graph keeps the folder, and with it the lock, as long as the app is open
    single { TorrentFolder.take(desktopCacheDir()) }
    single<Path>(TorrentDir) { get<TorrentFolder>().dir.toOkioPath() }
    single<Path>(BooksDir) { File(desktopDataDir(), "books").toOkioPath() }
    // why: no OS prompt yet behind OsAuth on the desktop, so the lock needs the app's own PIN or password (ADR 0012)
    single<LockCheck> { LockCheck.SECRET }
    single<SyncHost> { desktopSyncHost(appVersion) }
    single<TelegramHost> { desktopTelegramHost(desktopDataDir(), get(DefaultDispatcher), get(IoDispatcher), appVersion) }
    single<SyncSockets> { JsseSyncSockets() }
    single<LoopbackRedirects> { SocketLoopbackRedirects(get(IoDispatcher)) }
    single<NetworkEngine.Factory> { OkHttpNetworkEngine }
    single<LoopbackProxies> { SocketLoopbackProxies(get()) }
    // why: a factory, since who opens one also closes it with its connections, and torrents and Telegram do not share a run
    factory<LoopbackSocks> { SocketLoopbackSocks(get<AppNetwork>()::dialLikeApp) }
    single<FileServer> { SocketFileServer() }
    single<Tunnel> { desktopTunnel(get()) }
    // why: jlibtorrent has no build for Windows on ARM; without an engine the app says torrents are unavailable
    if (!System.getProperty("os.name").startsWith("Windows") || System.getProperty("os.arch") != "aarch64") single<TorrentEngine> { JlibtorrentEngine(get(IoDispatcher)) { it.usableSpace } }
    single<DeviceTranslator> { TinyTranslateAdapter(JniTinyTranslate { loadDeviceLibrary("tybatranslation") }, get(IoDispatcher)) }
    single<SpeechRecognizer> { TinyAsrAdapter(JniTinyAsr { loadDeviceLibrary("tybaspeech") }, get(IoDispatcher)) }
    single { ProxyBridge(get(), get()) }
    single { DesktopPlayerPlatform(scope, window = window, network = get(), proxy = get<ProxyBridge>()::url) } bind PlayerPlatform::class
    single<PlayerEngine> { get<DesktopPlayerPlatform>().engine }
    single<DownloadHost> { DesktopDownloadHost(desktopDataDir(), get<DeviceState>().metered, get<AppNetwork>()) }
    single<MicrophoneAccess> { DesktopMicrophoneAccess() }
    single<VoiceRecorder> { MicrophoneRecorder(get(IoDispatcher)) { openDesktopMicrophone() } }
}

// why: Compose names this folder both to a packaged app and to :app:desktopApp:run; a hot run and the tests have none, and neither library
private fun loadDeviceLibrary(name: String) {
    val resources = System.getProperty("compose.application.resources.dir") ?: throw UnsatisfiedLinkError("no app resources")
    System.load(File(resources, System.mapLibraryName(name)).absolutePath)
}
