package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.repositoryModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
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
    @Test fun theDatabaseOpensAtThePlatformsFileAndItsDaosShareIt() = runBlocking {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val koin = koinApplication {
            modules(
                coreModule,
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

    @Test fun theLibraryHoldsTheGraphsDeviceStateAndNetworkPolicy() {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val host = SyncHost()
        val koin = koinApplication {
            modules(
                coreModule,
                module {
                    single(DatabaseFile) { dir.resolve("tyba.db").toOkioPath() }
                    single(CacheDir) { dir.resolve("cache").toOkioPath() }
                    single(BooksDir) { dir.resolve("books").toOkioPath() }
                    single { getKoin().newLibrary(host, null) }
                },
            )
        }.koin
        try {
            val library = koin.get<Library>()
            assertSame(koin.get<DeviceState>(), library.device)
            assertSame(koin.get<NetworkPolicy>(), library.networkPolicy)
            assertSame(host, koin.get<SyncHost>())
        } finally {
            // why: newLibrary routes the process's requests through its tunnel control; the other tests expect none
            AppNetwork.tunnelHooks = null
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }

    @Test fun theLibraryHandsOutTheSeriesMediaLinkAndBackupRepositoriesKoinBuilds() {
        val dir = Files.createTempDirectory("core").toFile().also { it.deleteOnExit() }
        val koin = koinApplication {
            modules(
                coreModule,
                repositoryModule,
                syncModule,
                titlesModule,
                module {
                    single(DatabaseFile) { dir.resolve("tyba.db").toOkioPath() }
                    single(CacheDir) { dir.resolve("cache").toOkioPath() }
                    single(BooksDir) { dir.resolve("books").toOkioPath() }
                    single { getKoin().newLibrary(SyncHost(), null) }
                },
            )
        }.koin
        try {
            val library = koin.get<Library>()
            assertSame(koin.get<SeriesRepository>(), library.seriesRepository)
            assertSame(koin.get<MediaLinkRepository>(), library.mediaLinkRepository)
            assertSame(koin.get<BackupRepository>(), library.backup)
        } finally {
            // why: newLibrary routes the process's requests through its tunnel control; the other tests expect none
            AppNetwork.tunnelHooks = null
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }
}
