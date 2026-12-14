package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertSame

/** The repositories Koin builds from their own dependencies are the ones the library hands out (ADR 0002). */
class RepositoryModuleTest {
    @Test fun theLibraryHandsOutTheGraphsFeedRepositories() {
        val dir = Files.createTempDirectory("repositories").toFile().also { it.deleteOnExit() }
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
            assertSame(koin.get<ChannelRepository>(), library.channels)
            assertSame(koin.get<SubscriptionRepository>(), library.subscriptions)
            assertSame(koin.get<FeedRepository>(), library.feed)
            assertSame(koin.get<GroupRepository>(), library.groups)
            assertSame(koin.get<PlaylistRepository>(), library.playlistRepository)
        } finally {
            // why: newLibrary routes the process's requests through its tunnel control; the other tests expect none
            AppNetwork.tunnelHooks = null
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }
}
