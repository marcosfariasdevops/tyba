package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.WindowState
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.desktop.secrets.desktopSecretVault
import io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClientIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The desktop's platform module (ADR 0002): what the shared modules take from this platform, each built once per process.
 * [vault] is this OS's secret store; a [SecretVault] is bound only when it has one, and the Library seals secret settings with it.
 */
internal fun desktopModule(scope: CoroutineScope, appVersion: String, vault: () -> SecretVault? = ::desktopSecretVault, window: () -> WindowState?): Module = module {
    single<CoroutineScope>(AppScope) { scope }
    vault()?.let { v -> single<SecretVault> { v } }
    single { openLibrary(desktopDataDir(), appVersion = appVersion, secretVault = getOrNull()).also { it.webView = DesktopWebViewBackend(it.cacheDir.toFile()) } }
    single { DesktopPlayerPlatform(scope, window = window) } bind PlayerPlatform::class
    single<PlayerEngine> { get<DesktopPlayerPlatform>().engine }
    single<DownloadHost> { DesktopDownloadHost(desktopDataDir(), get<Library>().metered) }
    single { TrackerConfig(TrackerClientIds.ANILIST_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, TrackerClientIds.MAL_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, loopback = true) }
}
