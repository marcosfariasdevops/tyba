package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationsModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.titlesModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.networkModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.readerModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.startupModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackersModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.watchModule
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The data layer's repositories, one per domain, each the single source of truth for its tables (ADR 0002). They live on the
 * platform's `Library` while the split from it goes on, so a repository taken from Koin and one reached through `Library` are the same.
 */
public val repositoryModule: Module = module {
    single<HistoryRepository> { get<Library>().history }
    single<GroupRepository> { get<Library>().groups }
    single<SubscriptionRepository> { get<Library>().subscriptions }
    single<FeedRepository> { get<Library>().feed }
    single<BrowseRepository> { get<Library>().browse }
    single<ExtensionRepository> { get<Library>().extensions }
    single<ChannelRepository> { get<Library>().channels }
    single<SeriesRepository> { get<Library>().seriesRepository }
    single<BookmarkRepository> { get<Library>().bookmarkRepository }
    single<LocalBookRepository> { get<Library>().localBooks }
    single<PlaylistRepository> { get<Library>().playlistRepository }
    single<QueueRepository> { get<Library>().queueRepository }
    single<MediaLinkRepository> { get<Library>().mediaLinkRepository }
    single<TrackingRepository> { get<Library>().tracking }
    single<UpdatesRepository> { get<Library>().updates }
    single<BackupRepository> { get<Library>().backup }
    single<StreamRepository> { get<Library>().streams }
    single<ArtworkRepository> { get<Library>().artwork }
    single<SourceCalls> { get<Library>().sourceCalls }
    single<ContentGatekeeper> { get<Library>().gatekeeper }
    single<ThisDevice> { get<Library>().thisDevice }
}

/** The download queue over the platform's `DownloadHost`. Not started here: the entry point starts it once its platform hooks are in place. */
public val downloadModule: Module = module {
    single { DownloadManager(get(), get()) }
}

/** The player controller over the platform's `PlayerEngine`, on [AppScope]. */
public val playerModule: Module = module {
    single { PlayerController(get(), get(), get(AppScope)) }
}

/**
 * The Koin modules of the graph below the UI (ADR 0002): [coreModule], the app's infrastructure, then one per domain, the services' in their
 * feature packages and [startupModule] for the app's start-up. `Library`
 * (built over [coreModule] with `newLibrary`), the `PlayerEngine`, the `DownloadHost`, [AppScope] and the paths [coreModule] names
 * come from the entry point's platform module.
 */
public val sharedLogicModules: List<Module> = listOf(
    coreModule,
    repositoryModule,
    syncModule,
    watchModule,
    networkModule,
    trackersModule,
    integrationsModule,
    titlesModule,
    readerModule,
    startupModule,
    downloadModule,
    playerModule,
)
