package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.ios.player.IosPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ios.voice.IosMicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.ios.voice.openIosMicrophone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.iosDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.iosSyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.IosSystemDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IosLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Tunnel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IosSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.IosLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import okio.Path
import okio.Path.Companion.toPath
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

/** The app's own folder under one of the container's directories. iOS makes neither at install, and Room makes no missing parent. */
private fun appDir(directory: NSSearchPathDirectory): Path {
    val parent = NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).first() as String
    return (parent.toPath() / "Tyba").also(systemFileSystem()::createDirectories)
}

internal fun dataDir(): Path = appDir(NSApplicationSupportDirectory)

/** iOS's platform module (ADR 0002): what the shared modules take from this platform. What iOS cannot do yet is bound to an adapter that refuses it. */
internal fun iosModule(scope: CoroutineScope, network: NetworkEngine.Factory, appVersion: suspend () -> String): Module = module {
    includes(iosDatabaseModule)
    single<CoroutineScope>(AppScope) { scope }
    // why: with no vault bound the settings store keeps secrets in plain text (ADR 0023)
    single<SecretVault> { keychainVault(get(IoDispatcher)) }
    single<Path>(DatabaseFile) { dataDir() / "tyba.db" }
    single<Path>(CacheDir) { appDir(NSCachesDirectory) }
    single<Path>(BooksDir) { dataDir() / "books" }
    single<LockCheck> { LockCheck.SYSTEM }
    single<SyncHost> { iosSyncHost(appVersion) }
    single<SyncSockets> { IosSyncSockets() }
    single<LoopbackRedirects> { IosLoopbackRedirects { page, onClosed -> showSignIn(page, onClosed = onClosed) } }
    single<NetworkEngine.Factory> { network }
    single<LoopbackProxies> { IosLoopbackProxies() }
    single { iosTunnel(appWireGuard, get()) } bind Tunnel::class
    single<DeviceTranslator> { iosTranslator(appTinyTranslate) }
    single<SpeechRecognizer> { iosSpeechRecognizer(appTinyAsr) }
    single { IosPlayerPlatform(scope, get(), get()) } bind PlayerPlatform::class
    single<PlayerEngine> { get<IosPlayerPlatform>().engine }
    single<DownloadHost> { IosDownloadHost(dataDir(), get(), appRemuxer, get(), get(), IosSystemDownloads(dataDir(), get(), handOver, scope, ::transfersDelivered)) }
    single<MicrophoneAccess> { IosMicrophoneAccess() }
    single<VoiceRecorder> {
        val player = get<PlayerEngine>()
        MicrophoneRecorder(get(IoDispatcher)) { openIosMicrophone { player.state.value.loaded } }
    }
}
