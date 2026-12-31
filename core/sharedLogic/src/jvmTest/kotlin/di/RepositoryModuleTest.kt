package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertSame

/** The repositories Koin builds from their own dependencies are single instances of the graph (ADR 0002). */
class RepositoryModuleTest {
    @Test fun theGraphBuildsOneOfEachFeedRepository() {
        val dir = Files.createTempDirectory("repositories").toFile().also { it.deleteOnExit() }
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
            assertSame(koin.get<ChannelRepository>(), koin.get<ChannelRepository>())
            assertSame(koin.get<SubscriptionRepository>(), koin.get<SubscriptionRepository>())
            assertSame(koin.get<FeedRepository>(), koin.get<FeedRepository>())
            assertSame(koin.get<GroupRepository>(), koin.get<GroupRepository>())
            assertSame(koin.get<PlaylistRepository>(), koin.get<PlaylistRepository>())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.get<TybaDatabase>().close()
            koin.close()
        }
    }
}
