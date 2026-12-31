package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.RoomBrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RoomExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RoomHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.RoomStreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.FakeSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.FakeLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import org.koin.core.Koin
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertSame

/** The shared Koin modules resolve over what a platform module provides, here the fakes from :testing (ADR 0002). */
class KoinModulesTest {
    // why: stands in for androidModule and desktopModule, the one place each platform builds these
    private fun platformFakes(f: AppFixture, scope: CoroutineScope): Module = module {
        single { f.db }
        single { SyncHost() }
        single<SyncSockets> { FakeSyncSockets() }
        single<LoopbackRedirects> { FakeLoopbackRedirects() }
        single<NetworkEngine.Factory> { NetworkEngine.Factory { FakeNetworkEngine() } }
        single<LoopbackProxies> { FakeLoopbackProxies() }
        single(CacheDir) { FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-cache" }
        single(BooksDir) { FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-books" }
        single<PlayerEngine> { f.engine }
        single<DownloadHost> { FakeDownloadHost() }
        single<LockCheck> { LockCheck.SECRET }
        single<PlayerPlatform> { TestPlatform(get(), VideoDim()) }
        single<CoroutineScope>(AppScope) { scope }
    }

    private fun TestScope.appScope() = CoroutineScope(backgroundScope.coroutineContext + SupervisorJob(backgroundScope.coroutineContext.job))

    /** Ends the work of [app] and of this graph's own background scope, then closes the graph and the database of [f]. */
    // why: the graph reads settings on a scope of its own, which f.close() does not know. A query still running when the database closes throws, and the
    // next runTest or Compose test of the JVM reports that as its own failure (#2025). app ends first, since what waits on it would start while this waits
    private suspend fun Koin.end(app: CoroutineScope, f: AppFixture) {
        app.coroutineContext.job.cancelAndJoin()
        get<CoroutineScope>(BackgroundScope).coroutineContext.job.cancelAndJoin()
        close()
        f.close()
    }

    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everyConstructorDependencyIsDeclared() {
        module { includes(sharedLogicModules + uiModule) }.verify(
            // why: the HttpClient's engine is the one AppNetwork.httpClient picks, not a definition of the graph; uiParameterTypes are what the destinations
            // pass to Koin; a Path is a directory the platform module names (CacheDir, BooksDir) and the FileSystem is systemFileSystem(); PlayerParts' content gate is a Flow of ContentGatekeeper; the sync sockets,
            // the loopback redirects, the network engine, the loopback proxies, the SOCKS5 server, the torrent engine, the file server, the Telegram host, the device's translator and what voice typing listens with are what each platform module declares
            extraTypes = listOf(
                FileSystem::class,
                TorrentEngine::class,
                LoopbackSocks::class,
                SyncHost::class,
                SyncSockets::class,
                LoopbackRedirects::class,
                NetworkEngine.Factory::class,
                LoopbackProxies::class,
                FileServer::class,
                TelegramHost::class,
                PlayerEngine::class,
                DownloadHost::class,
                PlayerPlatform::class,
                CoroutineScope::class,
                HttpClientEngine::class,
                Flow::class,
                Path::class,
                SpeechRecognizer::class,
                VoiceRecorder::class,
                MicrophoneAccess::class,
                DeviceTranslator::class,
            ) + uiParameterTypes,
        )
    }

    @Test fun theGraphResolvesOverThePlatformFakes() = runTest {
        val f = testFixture()
        val app = appScope()
        val koin = koinApplication { modules(sharedLogicModules + uiModule + platformFakes(f, app)) }.koin
        try {
            val ui = koin.get<PlayerUi>()
            assertSame(koin.get<PlayerController>(), ui.controller)
            assertSame(koin.get<DownloadManager>(), ui.downloads)
            assertSame(f.engine, ui.controller.engine)
            assertIs<RoomHistoryRepository>(koin.get<HistoryRepository>())
            assertIs<RoomBrowseRepository>(koin.get<BrowseRepository>())
            assertIs<RoomExtensionRepository>(koin.get<ExtensionRepository>())
            assertIs<RoomStreamRepository>(koin.get<StreamRepository>())
            // why: Koin builds these from their own dependencies (over the fixture's database), once each
            assertSame(koin.get<SyncService>(), koin.get<SyncService>())
            assertSame(koin.get<SourceRelay>(), koin.get<SourceRelay>())
            assertSame(koin.get<WatchTogether>(), koin.get<WatchTogether>())
            assertSame(koin.get<TunnelControl>(), koin.get<TunnelControl>())
            assertSame(koin.get<TrackerLogin>(), koin.get<TrackerLogin>())
            assertSame(koin.get<Telegram>(), koin.get<Telegram>())
            assertSame(koin.get<BrandingCache>(), koin.get<BrandingCache>())
            assertSame(koin.get<TitlesReload>(), koin.get<TitlesReload>())
            assertSame(koin.get<WorkReaderSettings>(), koin.get<WorkReaderSettings>())
            assertSame(koin.get<AppStartup>(), koin.get<AppStartup>())
            assertSame(koin.get<ArtworkRepository>(), koin.get<ArtworkRepository>())
            assertSame(koin.get<BookmarkRepository>(), koin.get<BookmarkRepository>())
            assertSame(koin.get<LocalBookRepository>(), koin.get<LocalBookRepository>())
            assertSame(koin.get<QueueRepository>(), koin.get<QueueRepository>())
            assertSame(koin.get<TrackingRepository>(), koin.get<TrackingRepository>())
            assertSame(koin.get<ChannelRepository>(), koin.get<ChannelRepository>())
            assertSame(koin.get<SubscriptionRepository>(), koin.get<SubscriptionRepository>())
            assertSame(koin.get<FeedRepository>(), koin.get<FeedRepository>())
            assertSame(koin.get<GroupRepository>(), koin.get<GroupRepository>())
            assertSame(koin.get<PlaylistRepository>(), koin.get<PlaylistRepository>())
            assertSame(koin.get<SeriesRepository>(), koin.get<SeriesRepository>())
            assertSame(koin.get<MediaLinkRepository>(), koin.get<MediaLinkRepository>())
            assertSame(koin.get<BackupRepository>(), koin.get<BackupRepository>())
        } finally {
            koin.end(app, f)
        }
    }

    @Test fun aTestModuleOverridesADefinition() = runTest {
        val f = testFixture()
        val app = appScope()
        val own = DownloadManager(f.graph, FakeDownloadHost())
        val koin = koinApplication { modules(sharedLogicModules + uiModule + platformFakes(f, app) + module { single { own } }) }.koin
        try {
            assertSame(own, koin.get<PlayerUi>().downloads)
        } finally {
            koin.end(app, f)
        }
    }
}
