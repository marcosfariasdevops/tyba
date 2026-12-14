package io.gitlab.marcosfariasdev.tyba

import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloadHost
import io.gitlab.marcosfariasdev.tyba.download.AndroidDownloads
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.secrets.KeystoreVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClientIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/** Android's platform module (ADR 0002): what the shared modules take from this platform, each built once per process on the application context. */
internal val androidModule: Module = module {
    single<CoroutineScope>(AppScope) { MainScope() }
    // why: ADR 0023, the vault seals the secret settings at rest; it reaches the Keystore only on the first seal or open
    single<SecretVault> { KeystoreVault() }
    single { AndroidDownloads.newLibrary(androidContext(), get()) }
    single { AndroidPlayerPlatform(androidContext()) } bind PlayerPlatform::class
    single<PlayerEngine> { get<AndroidPlayerPlatform>().engine }
    single<DownloadHost> { AndroidDownloadHost(androidContext()) }
    single { TrackerConfig(TrackerClientIds.ANILIST_ANDROID.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.ANILIST_ANDROID) }, TrackerClientIds.MAL_ANDROID.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.MAL_ANDROID) }, loopback = false) }
}
