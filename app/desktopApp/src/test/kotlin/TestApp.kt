package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.TrackerLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealthRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentCovers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAssistant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/**
 * What the entry points' Koin graph gives [App] (ADR 0002), over this test's [graph] and [player].
 * The [default] dispatcher runs inline, as Main does in the shots and the journey, so a click shows what it changed without a wait.
 */
internal fun desktopTestAppModule(
    graph: TestGraph,
    player: PlayerUi,
    default: CoroutineDispatcher = Dispatchers.Unconfined,
    extensions: ExtensionRepository = graph.extensions,
): Module = module {
    // why: included modules load after the outer one, so the graph bindings sit in a module included after uiModule to override its PlayerUi
    includes(
        uiModule,
        module {
            single<StreamRepository> { graph.streams }
            single<HistoryRepository> { graph.history }
            single<BrowseRepository> { graph.browse }
            single<ExtensionRepository> { extensions }
            single<FeedRepository> { graph.feed }
            single<FeedHighlights> { graph.get() }
            single<InboxRepository> { graph.inbox }
            single<ChannelRepository> { graph.channels }
            single<SubscriptionRepository> { graph.subscriptions }
            single<BackupRepository> { graph.backup }
            single { graph.gatekeeper }
            single { graph.tunnelControl }
            single { graph.trackerSignIns }
            single { graph.device }
            single<() -> Long>(Clock) { graph.clock }
            single<GroupRepository> { graph.groups }
            single<MediaLinkRepository> { graph.mediaLinkRepository }
            single<WorkRepository> { graph.get() }
            single<WorkSourceRepository> { graph.get() }
            single<SavedViewRepository> { graph.get() }
            single<BookmarkRepository> { graph.bookmarkRepository }
            single<ExtensionHealthRepository> { graph.get() }
            single<ExtensionUsageRepository> { graph.get() }
            single<SeriesRepository> { graph.seriesRepository }
            single<PlaylistRepository> { graph.playlistRepository }
            single<TrackingRepository> { graph.tracking }
            single<ToLinkRepository> { graph.get() }
            single<ForeignImports> { graph.get() }
            single<TrackerLists> { graph.get() }
            single<ArtworkRepository> { graph.artwork }
            single<UpcomingRepository> { graph.get() }
            single<LocalBookRepository> { graph.localBooks }
            single<QueueRepository> { graph.queueRepository }
            single<io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram> { graph.get() }
            single<io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry> { graph.get() }
            single { graph.prefs }
            single { graph.http }
            single { graph.networkPreferences }
            single { graph.network }
            single { graph.lockSecrets }
            // why: coreModule's, syncModule's and watchModule's, which this graph leaves out
            single { graph.syncHost }
            single { graph.deviceSync }
            single { graph.sourceRelay }
            single { graph.sourceCalls }
            single { graph.db.textVariants() }
            single<TranslationProviders> { graph.get() }
            single<DeviceSpeed> { graph.get() }
            single<DeviceLanguages> { graph.get() }
            single<TranslationHistories> { graph.get() }
            single<TranslationUsage> { graph.get() }
            single<AiAssistant> { graph.get() }
            single<MetadataTranslator> { graph.get() }
            single<VoiceModels> { graph.get() }
            single<VoiceTyping> { graph.get() }
            single { graph.watchTogether }
            single { graph.workReader }
            single<CoroutineDispatcher>(IoDispatcher) { graph.ioDispatcher }
            single<CoroutineDispatcher>(DefaultDispatcher) { default }
            single<CoroutineScope>(BackgroundScope) { graph.scope }
            single { graph.networkPolicy }
            single(CacheDir) { graph.cacheDir }
            single { graph.branding }
            single { player }
            single { player.platform }
            single { player.controller }
            single { player.downloads }
            single { graph.startup }
            single { graph.get<Torrents>() }
            single { graph.get<AddedTorrents>() }
            single { graph.get<TorrentDownloads>() }
            single { graph.get<TorrentCovers>() }
            single { graph.linkResolver }
            single { graph.titles }
            single<io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry> { graph.get() }
            single<io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram> { graph.get() }
        },
    )
}

/**
 * [App] on an isolated Koin graph of [graph] and [player] (ADR 0002), for the shots and the journey, with the introduction and the
 * one-time hints seen. A [newUser] gets the introduction and the hints instead.
 */
@Composable
internal fun TestApp(graph: TestGraph, player: PlayerUi, desktop: DesktopUi? = null, newUser: Boolean = false, extensions: ExtensionRepository = graph.extensions) {
    remember(graph) {
        runBlocking {
            graph.prefs.set(FirstRunPref, if (newUser) FirstRun.DUE else FirstRun.SEEN)
            graph.prefs.set(HintsSeenPref, if (newUser) emptySet() else Hint.entries.toSet())
        }
    }
    val koin = remember(graph, player) { koinApplication { modules(desktopTestAppModule(graph, player, extensions = extensions)) } }
    DisposableEffect(koin) { onDispose { koin.close() } }
    KoinIsolatedContext(koin) { App(desktop = desktop) }
}
