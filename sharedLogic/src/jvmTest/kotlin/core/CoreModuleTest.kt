package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The core module builds the app's infrastructure over the paths a platform module binds (ADR 0002). */
class CoreModuleTest {
    @Test fun theDatabaseOpensThroughTheBuilderThePlatformBinds() = runBlocking {
        val koin = koinApplication {
            modules(coreModule, module { single { Room.inMemoryDatabaseBuilder<TybaDatabase>() } })
        }.koin
        try {
            koin.get<SettingsDao>().put(Setting("core-test", "in memory"))
            assertEquals("in memory", koin.get<TybaDatabase>().settings().get("core-test"))
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }

    @Test fun theDatabaseOpensAtThePlatformsFileAndItsDaosShareIt() = runBlocking {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val koin = koinApplication {
            modules(
                coreModule,
                desktopDatabaseModule,
                module {
                    single(DatabaseFile) { dir.resolve("tyba.db").toOkioPath() }
                    single(CacheDir) { dir.resolve("cache").toOkioPath() }
                    single(BooksDir) { dir.resolve("books").toOkioPath() }
                },
            )
        }.koin
        try {
            koin.get<SettingsDao>().put(Setting("core-test", "written"))
            assertEquals("written", koin.get<TybaDatabase>().settings().get("core-test"))
            assertTrue(dir.resolve("tyba.db").exists())
            assertSame(koin.get<StoreWrites>(), koin.get<StoreWrites>())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }

    @Test fun theGraphHoldsOneDeviceStateAndNetworkPolicyAndThePlatformsSyncHost() {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val host = SyncHost()
        val koin = koinApplication {
            modules(
                coreModule,
                desktopDatabaseModule,
                module {
                    single(DatabaseFile) { dir.resolve("tyba.db").toOkioPath() }
                    single(CacheDir) { dir.resolve("cache").toOkioPath() }
                    single(BooksDir) { dir.resolve("books").toOkioPath() }
                    single { host }
                },
            )
        }.koin
        try {
            assertSame(koin.get<DeviceState>(), koin.get<DeviceState>())
            assertSame(koin.get<NetworkPolicy>(), koin.get<NetworkPolicy>())
            assertSame(host, koin.get<SyncHost>())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }

    @Test fun theGraphBuildsOneSeriesMediaLinkAndBackupRepository() {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val koin = koinApplication {
            modules(
                sharedLogicModules +
                    desktopDatabaseModule +
                    module {
                        single(DatabaseFile) { dir.resolve("tyba.db").toOkioPath() }
                        single(CacheDir) { dir.resolve("cache").toOkioPath() }
                        single(BooksDir) { dir.resolve("books").toOkioPath() }
                        single { SyncHost() }
                        single<SyncSockets> { JsseSyncSockets() }
                        single<LoopbackRedirects> { SocketLoopbackRedirects(get(IoDispatcher)) }
                        single<NetworkEngine.Factory> { OkHttpNetworkEngine }
                        single<LoopbackProxies> { SocketLoopbackProxies(get()) }
                        single<LockCheck> { LockCheck.SECRET }
                    },
            )
        }.koin
        try {
            assertSame(koin.get<SeriesRepository>(), koin.get<SeriesRepository>())
            assertSame(koin.get<MediaLinkRepository>(), koin.get<MediaLinkRepository>())
            assertSame(koin.get<BackupRepository>(), koin.get<BackupRepository>())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }
}
