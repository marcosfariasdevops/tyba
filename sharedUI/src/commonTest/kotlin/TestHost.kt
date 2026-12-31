package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.Posture
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.TrackerLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSourceRegistry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealthRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tolink.ToLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentCovers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentEngine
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
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.book.bookModule
import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.bookmarksModule
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browseModule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalMetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTitleLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalVoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.coreUiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.downloadsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.extensionModule
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.feedModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.itemDialogsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.mediaLinkModule
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.mihonModule
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.notificationModule
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.onboardingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerModule
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueModule
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderOpen
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.comicReaderModule
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.remotePlaylistModule
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.settingsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.tagModule
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.telegramScreensModule
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.torrentsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.koin.compose.KoinIsolatedContext
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.coroutines.CoroutineContext
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** Shared by every ui test: the app's graph over an in-memory database, a fake player and the locals the screens read. */
// why: TestHost is handed only the graph, so the graph's own Koin holds the rest of its fixture (the player and the downloads) for [fixtureOf]; a
// map outside the two would keep every test's graph for the whole run, since the fixture holds its graph
internal fun testFixture(
    db: TybaDatabase = testDatabase(),
    secretVault: SecretVault? = null,
    syncSockets: SyncSockets = JsseSyncSockets(),
    builtInSources: List<BuiltInSources> = emptyList(),
    torrentEngine: TorrentEngine? = FakeTorrentEngine(),
    // why: the in-memory database has one connection, so a read on another thread makes the screen's own queries end there too, where waitForIdle does not see them (#1513)
    newGraph: (TybaDatabase, () -> Long) -> TestGraph = { d, clock -> coreTestGraph(db = d, clock = clock, defaultDispatcher = Dispatchers.Unconfined, secretVault = secretVault, syncSockets = syncSockets, builtInSources = builtInSources, torrentEngine = torrentEngine) },
): AppFixture = AppFixture(db, newGraph = newGraph).also { it.graph.koin.declare(it) }

/** The graph of a new [testFixture] over [db], which [fixtureOf] finds again. */
internal fun testGraph(db: TybaDatabase = testDatabase(), secretVault: SecretVault? = null, syncSockets: SyncSockets = JsseSyncSockets(), builtInSources: List<BuiltInSources> = emptyList(), torrentEngine: TorrentEngine? = FakeTorrentEngine()): TestGraph = testFixture(db, secretVault, syncSockets, builtInSources, torrentEngine).graph

/** History's ViewModel over [graph], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testHistoryViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): HistoryViewModel = sectionHistoryViewModel(graph, handle)

/** The book reader's ViewModel for [item] over [graph], as Koin builds it at the destination (docs/ui.md). */
internal fun testBookReaderViewModel(graph: TestGraph, item: PlayItem, series: SeriesRepository = graph.seriesRepository): BookReaderViewModel = BookReaderViewModel(
    item,
    graph.localBooks,
    graph.history,
    graph.bookmarkRepository,
    series,
    graph.device,
    graph.watchTogether,
    graph.workReader,
    graph.prefs,
    graph.ioDispatcher,
    graph.scope,
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    testItemActions(graph),
)

/** Settings' ViewModel over [graph], as Koin builds it at the destination (docs/ui.md); a test hands its pages [SettingsViewModel.model]. */
internal fun testSettingsViewModel(graph: TestGraph, levels: Levels = VideoDim()): SettingsViewModel = SettingsViewModel(
    prefs = graph.prefs,
    feed = graph.feed,
    streams = graph.streams,
    browse = graph.browse,
    channels = graph.channels,
    gatekeeper = graph.gatekeeper,
    backup = graph.backup,
    foreignImports = graph.get(),
    groups = graph.groups,
    subscriptions = graph.subscriptions,
    extensions = graph.extensions,
    history = graph.history,
    tunnel = graph.tunnelControl,
    device = graph.device,
    networkPreferences = graph.networkPreferences,
    tunnelProviders = TunnelProviders(graph.prefs, graph.http, graph.clock, graph.network.outsideTunnelHttp),
    lockSecrets = graph.lockSecrets,
    trackerSignIns = graph.trackerSignIns,
    downloads = fixtureOf(graph).downloads,
    books = graph.localBooks,
    platform = TestPlatform(fixtureOf(graph).engine, levels),
    torrents = graph.get(),
    telegram = graph.get(),
    background = graph.scope,
    clock = graph.clock,
    ioDispatcher = graph.ioDispatcher,
)

/** The pages' [SettingsModel] over [graph]. */
internal fun testSettingsModel(graph: TestGraph, levels: Levels = VideoDim()): SettingsModel = testSettingsViewModel(graph, levels).model

/** The comic reader's ViewModel over [graph] for [chapter] opened on [startPage], as Koin builds it for the reader (docs/ui.md). */
internal fun testReaderViewModel(graph: TestGraph, chapter: PlayItem, startPage: Int? = null, series: SeriesRepository = graph.seriesRepository): ReaderViewModel = ReaderViewModel(
    series,
    graph.history,
    graph.bookmarkRepository,
    graph.workReader,
    graph.networkPolicy,
    graph.device,
    graph.watchTogether,
    graph.prefs,
    graph.scope,
    LinkTrustUseCase(graph.linkResolver, graph.gatekeeper),
    testItemActions(graph),
    ReaderOpen(chapter, startPage),
)

/** Browse's ViewModel over [graph], as Koin builds it for App (docs/ui.md), with [handle] as its saved state. */
internal fun testBrowseViewModel(graph: TestGraph, handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = sectionBrowseViewModel(graph, handle)

internal class TestPlatform(override val engine: PlayerEngine, override val levels: Levels) : PlayerPlatform {
    @Composable override fun VideoSurface(modifier: Modifier) {
        Box(modifier.background(Color(0xFF101014)))
    }
    override val windowMode: WindowMode = TestWindowMode()
    override val screenshots = Screenshots { null }
}

internal class TestWindowMode : WindowMode {
    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen
    override fun setFullscreen(on: Boolean) {
        _fullscreen.value = on
    }
    private val _inPictureInPicture = MutableStateFlow(false)
    override val inPictureInPicture: StateFlow<Boolean> = _inPictureInPicture
    override fun enterPictureInPicture() {
        _inPictureInPicture.value = true
    }
    override fun exitPictureInPicture() {
        _inPictureInPicture.value = false
    }
}

/**
 * Cancels the scopes of [viewModels] and waits for their work to end; a ViewModel test calls it before `resetMain`. Work still running on
 * another thread, such as an extension call on its runtime's dispatcher, resumes on Main when it ends, so it would run inside the next test.
 */
// why: bounded, so a coroutine that ignores cancellation fails this test instead of hanging the whole jvmTest run
// why: a failed join throws before the caller's resetMain, so Main is reset here and the failure stays in one test
internal fun joinViewModels(viewModels: List<ViewModel>) {
    var joined = false
    try {
        runBlocking { withTimeout(5_000) { viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } } }
        joined = true
    } finally {
        if (!joined) Dispatchers.resetMain()
    }
}

/** The item actions over [graph], as Koin builds them (docs/ui.md). */
internal fun testItemActions(graph: TestGraph): ItemActions = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, fixtureOf(graph).downloads, graph.tracking, graph.watchTogether)

/** A menu that offers nothing, for a test of a card or row's own look and semantics. */
internal val NoMenu = ItemMenuEvents({ _, _ -> flowOf(emptyList()) }, { _, _ -> emptyList() }, { _, _ -> null }, { _, _ -> })

/** What a link does over [graph], as Koin builds [LinkTrustUseCase] (ADR 0003). */
internal fun testLinkEvents(graph: TestGraph): LinkEvents = LinkTrustUseCase(graph.linkResolver, graph.gatekeeper).events()

internal fun fixtureOf(graph: TestGraph): AppFixture = checkNotNull(graph.koin.getOrNull<AppFixture>()) { "make the graph with testGraph() or testFixture()" }

internal fun testPlayerUi(graph: TestGraph, levels: Levels = VideoDim()): PlayerUi {
    val f = fixtureOf(graph)
    return PlayerUi(graph.watchTogether, f.controller, TestPlatform(f.engine, levels), f.downloads)
}

/** What the entry points' Koin graph gives [App] (ADR 0002), over this test's [graph] and [player]. */
internal fun testAppModule(graph: TestGraph, player: PlayerUi, defaultDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): Module = module {
    includes(appModule, coreUiModule, historyModule, devicesModule, watchModule, browseModule, extensionModule, bookmarksModule, downloadsModule, libraryModule, playlistsModule, queueModule, trackingModule, feedModule, mediaLinkModule, mihonModule, remotePlaylistModule, seriesModule, tagModule, telegramScreensModule, torrentsModule, settingsModule, subscriptionsModule, bookModule, comicReaderModule, playerModule, itemDialogsModule, onboardingModule, notificationModule)
    single<StreamRepository> { graph.streams }
    single<HistoryRepository> { graph.history }
    single<BrowseRepository> { graph.browse }
    single<ExtensionRepository> { graph.extensions }
    single<FeedRepository> { graph.feed }
    single<FeedHighlights> { graph.get() }
    single<InboxRepository> { graph.inbox }
    single<ChannelRepository> { graph.channels }
    single<SubscriptionRepository> { graph.subscriptions }
    single<BackupRepository> { graph.backup }
    single<ForeignImports> { graph.get() }
    single<TrackerLists> { graph.get() }
    single { graph.gatekeeper }
    single<BuiltInSourceRegistry> { graph.get() }
    single { graph.tunnelControl }
    single { graph.get<Torrents>() }
    single { graph.get<AddedTorrents>() }
    single { graph.get<TorrentDownloads>() }
    single { graph.get<TorrentCovers>() }
    single { graph.trackerSignIns }
    single { graph.device }
    single<() -> Long>(Clock) { graph.clock }
    single<Telegram> { graph.get() }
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
    single<ArtworkRepository> { graph.artwork }
    single<UpcomingRepository> { graph.get() }
    single<LocalBookRepository> { graph.localBooks }
    single<QueueRepository> { graph.queueRepository }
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
    single { graph.db }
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
    // why: inline, as Main is in these tests, so a click shows what it changed without a wait
    single<CoroutineDispatcher>(DefaultDispatcher) { defaultDispatcher }
    single<CoroutineScope>(BackgroundScope) { graph.scope }
    single { graph.networkPolicy }
    single(CacheDir) { graph.cacheDir }
    single { graph.branding }
    single { player }
    single { player.platform }
    single { player.controller }
    single { player.downloads }
    single { graph.startup }
    single { graph.linkResolver }
    single { graph.titles }
}

/**
 * [App] on an isolated Koin graph of [graph] and [player], so tests never share the global one; each of [pairLinks] arrives as a link the platform opened, and so does [torrent].
 * The introduction counts as seen, or with [firstRun] the start-up decides it as on a device; so do the one-time hints unless [hints].
 */
@Composable
internal fun TestApp(graph: TestGraph, player: PlayerUi, desktop: DesktopUi? = null, lock: AppLock? = null, pairLinks: Flow<PairRequest>? = null, torrent: TorrentRequest? = null, firstRun: Boolean = false, hints: Boolean = false, backgroundReach: BackgroundReach? = null) {
    remember(graph) {
        runBlocking {
            if (!firstRun) graph.prefs.set(FirstRunPref, FirstRun.SEEN)
            if (!hints) graph.prefs.set(HintsSeenPref, Hint.entries.toSet())
        }
        graph
    }
    val pairLink = remember { MutableStateFlow<PairRequest?>(null) }
    val torrentRequest = remember { MutableStateFlow(torrent) }
    LaunchedEffect(pairLinks) { pairLinks?.collect { pairLink.value = it } }
    val koin = remember(graph, player) { koinApplication { modules(testAppModule(graph, player)) } }
    DisposableEffect(koin) { onDispose { koin.close() } }
    KoinIsolatedContext(koin) { App(desktop = desktop, lock = lock, pairLink = pairLink, torrentRequest = torrentRequest, backgroundReach = backgroundReach) }
}

/** A shell for one screen under test: the bottom bar on a compact window, or with [rail] the collapsed rail on an expanded one ([large] for the large class; [expanded] takes the expanded window with the bottom bar, for two-pane Settings). */
internal fun testShell(
    rail: Boolean = false,
    expanded: Boolean = false,
    large: Boolean = false,
    stack: NavState = NavState(),
): Shell {
    val suite = if (rail || large) NavigationSuiteType.WideNavigationRailCollapsed else NavigationSuiteType.ShortNavigationBarCompact
    val info = when {
        large -> windowInfo(1400, 900)
        rail || expanded -> windowInfo(1000, 800)
        else -> windowInfo(400, 800)
    }
    return Shell(Navigator(stack, Overlays(PlayerSheet())), suite, info)
}

/** The channel pages opened on this stack, oldest first. */
internal val NavState.channels: List<ChannelRoute> get() = shown.filterIsInstance<ChannelRoute>()

/** Material's V2 window classes for a window of [widthDp] by [heightDp], as `currentWindowAdaptiveInfoV2` computes them. */
internal fun windowInfo(widthDp: Int, heightDp: Int): WindowAdaptiveInfo {
    val minWidth = listOf(0, 600, 840, 1200, 1600).last { widthDp >= it }
    val minHeight = listOf(0, 480, 900).last { heightDp >= it }
    return WindowAdaptiveInfo(WindowSizeClass(minWidth.toFloat(), minHeight.toFloat()), Posture())
}

/** [TestHost] for a test that drives the player: [content] gets the [PlayerUi] the graph holds, as App hands it to the player and the readers. */
@Composable
internal fun PlayerTestHost(
    graph: TestGraph,
    accessibility: Accessibility = Accessibility(),
    shell: Shell = testShell(),
    desktop: Boolean = false,
    levels: Levels = VideoDim(),
    content: @Composable (PlayerUi) -> Unit,
) {
    val player = remember(graph) { testPlayerUi(graph, levels) }
    TestHost(graph, accessibility, shell, desktop, levels, player) { content(player) }
}

@Composable
internal fun TestHost(
    graph: TestGraph,
    accessibility: Accessibility = Accessibility(),
    shell: Shell = testShell(),
    desktop: Boolean = false,
    levels: Levels = VideoDim(),
    player: PlayerUi? = null,
    content: @Composable () -> Unit,
) = TybaTheme(accessibility) {
    // why: a test that drives the player makes its own [PlayerUi] (testPlayerUi) and hands it here, so App's graph holds the same one
    val ui = remember(graph, player) { player ?: testPlayerUi(graph, levels) }
    // why: a destination under test takes its ViewModel with koinViewModel, so it needs the graph App would have
    val koin = remember(graph, ui) { koinApplication { modules(testAppModule(graph, ui)) } }
    DisposableEffect(koin) { onDispose { koin.close() } }
    val titleLanguages = remember(koin) { koin.koin.get<TitleLanguagesUseCase>() }
    val translator = remember(koin) { koin.koin.get<MetadataTranslator>() }
    val translates by translator.available.collectAsStateWithLifecycle(false)
    val voice = remember(koin) { koin.koin.get<VoiceTyping>() }
    val dictates by remember(voice) { voice.offered }.collectAsStateWithLifecycle(false)
    val sfwToggle = remember(koin) { koin.koin.get<ContentGateUseCase>().sfw() }
    val sfw by sfwToggle.collectAsState(SfwToggle())
    KoinIsolatedContext(koin) {
        CompositionLocalProvider(
            LocalNotices provides Notices(SnackbarHostState(), rememberCoroutineScope()),
            LocalDesktop provides desktop,
            LocalShell provides shell,
            LocalGridMargin provides shell.window.windowMargin,
            LocalTitleLanguages provides titleLanguages,
            LocalMetadataTranslator provides translator.takeIf { translates },
            LocalVoiceTyping provides voice.takeIf { dictates },
            LocalSfwSwitch provides SfwSwitch(sfw) { on -> runBlocking { graph.prefs.set(SfwModePref, on) } },
        ) { Surface { content() } }
    }
}

/**
 * The platform's `runComposeUiTest` with a Main dispatcher, in a window of [width] by [height] dp: `Dispatchers.setMain(main)` before the test and `resetMain` after it, [main] being `Dispatchers.Unconfined` unless a test passes another.
 * `collectAsStateWithLifecycle` collects on `Dispatchers.Main.immediate`, and the tests exclude `kotlinx-coroutines-swing`, so without a Main a screen
 * test fails. Work runs inline on the calling thread and `delay` keeps real time. The coroutines that ran on Main end with the test, before Main is reset: a ViewModel
 * a screen took lives in a store nothing clears, and one still waiting in a `delay` would reach for the reset Main inside a later test. A test that sets Main itself around a screen uses the library's `runComposeUiTest`.
 * The test's class extends [UiTest], so the Android host run has the Android framework the screen draws on.
 */
// why: the public kotlinx-coroutines-test API; a JUnit extension would not reach the JVM run, which is on JUnit 4 (kotlin-test-junit through :testing), and a ServiceLoader factory rests on coroutines internals
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
internal fun runComposeUiTest(
    width: Int = 1024,
    height: Int = 768,
    main: CoroutineDispatcher = Dispatchers.Unconfined,
    block: suspend ComposeUiTest.() -> Unit,
) = withScreenTestMain(main) { runPlatformComposeUiTest(width, height, block) }

/** Stores [value] for [pref] and waits until a screen that opens now shows it. */
// why: screens read [PrefStore.prefState], a copy of the rows in memory that gets a write a moment after [PrefStore.set] returns; a reader opened in between showed the tap-zones overlay, which took the test's press
internal suspend fun <T> PrefStore.setAndShow(pref: Pref<T>, value: T) {
    set(pref, value)
    withTimeout(20_000) { prefState(pref).first { it == value } }
}

/** Waits for [done], a condition on a plain value the screen or its work sets. */
// why: on the Android host nothing composes until the test idles or looks at the tree, so `waitUntil` on such a condition alone may wait for ever (#1503)
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.waitFor(done: () -> Boolean) = waitUntil(timeoutMillis = 20_000) {
    waitForIdle()
    done()
}

/** The library's `runComposeUiTest` of the platform, in a window of [width] by [height] dp at one pixel per dp. */
@OptIn(ExperimentalTestApi::class)
internal expect fun runPlatformComposeUiTest(width: Int, height: Int, block: suspend ComposeUiTest.() -> Unit)

/**
 * The base class of a test that composes UI. On the Android host it runs on Robolectric (the Android docs' runner for Compose UI host
 * tests), which supplies the Android framework that Compose's Android actuals draw on; on the JVM it adds nothing.
 */
// why: JUnit 4 takes a class's runner from its @RunWith, which a subclass inherits; commonTest cannot name Robolectric, so the Android host's actual carries it
expect abstract class UiTest()

/** The width in dp of a window in which a test may open a dialog with a text field: a phone's where the platform can. */
internal expect val textDialogWidth: Int

@OptIn(ExperimentalCoroutinesApi::class)
internal fun withScreenTestMain(main: CoroutineDispatcher, test: () -> Unit) {
    // why: a TestDispatcher is a Delay on virtual time, which ScreenTestMain does not pass on, so a test that wants one sets Main itself and uses the library's runComposeUiTest
    require(main !is TestDispatcher) { "a screen test takes a plain Main dispatcher; to run on a TestDispatcher set Main yourself and call the library's runComposeUiTest" }
    val screenMain = ScreenTestMain(main)
    Dispatchers.setMain(screenMain)
    try {
        // why: the test's own failure comes first; a coroutine that will not end is added to it, and is the failure only when the test passed
        val failure = runCatching(test).exceptionOrNull()
        val ending = runCatching { screenMain.end() }.exceptionOrNull()
        failure?.let { ending?.let(it::addSuppressed) }
        (failure ?: ending)?.let { throw it }
    } finally {
        Dispatchers.resetMain()
    }
}

/**
 * [delegate] as the Main of one screen test, remembering each coroutine dispatched on it so [end] can cancel the ones still running.
 */
// why: a coroutine is noted when it first asks this dispatcher whether it must dispatch; one started UNDISPATCHED that parks in a delay before any later dispatch is not tracked
// (it would need a hook where the coroutine starts), and such a coroutine is not among the leaks seen in sharedUI's screen tests
private class ScreenTestMain(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    private val jobs: MutableSet<Job> = concurrentSet()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean {
        context[Job]?.let { job -> if (jobs.add(job)) job.invokeOnCompletion { jobs.remove(job) } }
        return delegate.isDispatchNeeded(context)
    }

    override fun dispatch(context: CoroutineContext, block: Runnable) = delegate.dispatch(context, block)

    // why: bounded, like joinViewModels, so a coroutine that ignores cancellation fails this test instead of hanging the whole run
    // why: iterated as it is, since a copy with toList throws when the last job ends by itself in that moment
    fun end() = runBlocking { withTimeout(5_000) { jobs.forEach { it.cancelAndJoin() } } }
}

/** A fresh temporary directory for a test's files. */
internal expect fun tempDirectory(prefix: String = "tyba"): okio.Path

/** A repository key's public bytes and the signature of [signedMessage] for [manifest] and [bundle]. */
internal expect fun signManifestBundle(manifest: ByteArray, bundle: ByteArray): Pair<ByteArray, ByteArray>
