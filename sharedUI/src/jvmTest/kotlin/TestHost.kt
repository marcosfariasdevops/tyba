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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.book.bookModule
import io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks.bookmarksModule
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browseModule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.coreUiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.downloadsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.extensionModule
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.feedModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.library.libraryModule
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.mediaLinkModule
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.mihonModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.player.WindowMode
import io.gitlab.marcosfariasdev.tyba.sharedui.player.playerModule
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.playlistsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueModule
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderOpen
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.comicReaderModule
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.remotePlaylistModule
import io.gitlab.marcosfariasdev.tyba.sharedui.series.seriesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.settingsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.tagModule
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.trackingModule
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.updatesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.compose.KoinIsolatedContext
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.util.Collections
import java.util.WeakHashMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary as coreTestLibrary

// why: TestHost is handed only the library, so it finds the rest of that library's graph here
private val fixtures = Collections.synchronizedMap(WeakHashMap<Library, AppFixture>())

/** Shared by every ui test: the app's graph over an in-memory library, a fake player and the locals the screens read. */
internal fun testFixture(
    db: TybaDatabase = testDatabase(),
    newLibrary: (TybaDatabase, () -> Long) -> Library = { d, clock -> coreTestLibrary(db = d, clock = clock) },
): AppFixture = AppFixture(db, newLibrary = newLibrary).also { fixtures[it.library] = it }

internal fun testLibrary(db: TybaDatabase = testDatabase()): Library = testFixture(db).library

/** History's ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testHistoryViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): HistoryViewModel = HistoryViewModel(library.history, { library.prefs.pref(HistoryPausedPref) }, handle)

/** The book reader's ViewModel for [item] over [library], as Koin builds it at the destination (docs/ui.md). */
internal fun testBookReaderViewModel(library: Library, item: PlayItem): BookReaderViewModel = BookReaderViewModel(
    item,
    library.localBooks,
    library.history,
    library.bookmarkRepository,
    library.seriesRepository,
    library.device,
    library.watchTogether,
    library.workReader,
    library.prefs,
    library.ioDispatcher,
    library.scope,
)

/** Settings' ViewModel over [library], as Koin builds it at the destination (docs/ui.md); a test hands its pages [SettingsViewModel.model]. */
internal fun testSettingsViewModel(library: Library, levels: Levels = VideoDim(), trackers: TrackerConfig = TrackerConfig(null, null, loopback = false)): SettingsViewModel = SettingsViewModel(
    prefs = library.prefs,
    feed = library.feed,
    streams = library.streams,
    browse = library.browse,
    channels = library.channels,
    gatekeeper = library.gatekeeper,
    backup = library.backup,
    groups = library.groups,
    subscriptions = library.subscriptions,
    extensions = library.extensions,
    history = library.history,
    tunnel = library.tunnelControl,
    trackerLogin = library.trackerLogin,
    device = library.device,
    networkPreferences = library.networkPreferences,
    tunnelProviders = TunnelProviders(library.prefs, library.http, library.clock),
    lockSecrets = library.lockSecrets,
    trackers = trackers,
    downloads = fixtureOf(library).downloads,
    books = library.localBooks,
    platform = TestPlatform(fixtureOf(library).engine, levels),
    background = library.scope,
    clock = library.clock,
    ioDispatcher = library.ioDispatcher,
)

/** The pages' [SettingsModel] over [library]. */
internal fun testSettingsModel(library: Library, levels: Levels = VideoDim(), trackers: TrackerConfig = TrackerConfig(null, null, loopback = false)): SettingsModel = testSettingsViewModel(library, levels, trackers).model

/** The Subscriptions ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testSubscriptionsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): SubscriptionsViewModel = SubscriptionsViewModel(library.subscriptions, library.groups, library.mediaLinkRepository, handle)

/** The Groups ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testGroupsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): GroupsViewModel = GroupsViewModel(library.groups, library.prefs, handle)

/** The Failed subscriptions ViewModel over [library], as Koin builds it at the destination (docs/ui.md), with [handle] as its saved state. */
internal fun testFailedSubscriptionsViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): FailedSubscriptionsViewModel = FailedSubscriptionsViewModel(library.subscriptions, library.feed, handle)

/** The Channel ViewModel of [route] over [library], as Koin builds it at the destination (docs/ui.md): Navigation puts the route's arguments in the saved state. */
internal fun testChannelViewModel(library: Library, route: ChannelRoute, handle: SavedStateHandle = SavedStateHandle(mapOf("source" to route.source, "creatorId" to route.creatorId, "name" to route.name, "avatar" to route.avatar))): ChannelViewModel = ChannelViewModel(library.subscriptions, library.channels, library.mediaLinkRepository, library.feed, library.prefs, handle)

/** The editor of group [groupId] (a new one when null) over [library], with a draft of its own, as Groups draws it. */
@Composable
internal fun TestGroupEditor(library: Library, groupId: Long?, onDone: () -> Unit) = TestGroupEditor(library, remember { GroupDraft(groupId) }, onDone)

/** The editor of [draft] over [library], as Groups draws it. */
@Composable
internal fun TestGroupEditor(library: Library, draft: GroupDraft, onDone: () -> Unit) {
    val grouped by remember { library.groups.grouped() }.collectAsState(null)
    val categories by remember { library.groups.channelCategories() }.collectAsState(emptyMap())
    GroupEditor(library, grouped, categories, draft, onSave = { draft.save(library.groups) }, onDone = onDone)
}

/** The comic reader's ViewModel over [library] for [chapter] opened on [startPage], as Koin builds it for the reader (docs/ui.md). */
internal fun testReaderViewModel(library: Library, chapter: PlayItem, startPage: Int? = null): ReaderViewModel = ReaderViewModel(
    library.seriesRepository,
    library.history,
    library.bookmarkRepository,
    library.workReader,
    library.networkPolicy,
    library.device,
    library.watchTogether,
    library.prefs,
    library.scope,
    ReaderOpen(chapter, startPage),
)

/** Browse's ViewModel over [library], as Koin builds it for App (docs/ui.md), with [handle] as its saved state. */
internal fun testBrowseViewModel(library: Library, handle: SavedStateHandle = SavedStateHandle()): BrowseViewModel = BrowseViewModel(library.browse, library.prefs, handle)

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

/** The item actions over [library], as Koin builds them (docs/ui.md). */
internal fun testItemActions(library: Library): ItemActions = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, fixtureOf(library).downloads)

/** What a link does over [library], as Koin builds [LinkTrustUseCase] (ADR 0003). */
internal fun testLinkEvents(library: Library): LinkEvents = LinkTrustUseCase(library.linkResolver, library.gatekeeper).events()

private fun fixtureOf(library: Library): AppFixture = checkNotNull(fixtures[library]) { "make the library with testLibrary()" }

internal fun testPlayerUi(library: Library, levels: Levels = VideoDim()): PlayerUi {
    val f = fixtureOf(library)
    return PlayerUi(library, f.controller, TestPlatform(f.engine, levels), f.downloads)
}

/** What the entry points' Koin graph gives [App] (ADR 0002), over this test's [library] and [player]; a build with no tracker clients. */
internal fun testAppModule(library: Library, player: PlayerUi): Module = module {
    includes(appModule, coreUiModule, historyModule, devicesModule, watchModule, browseModule, extensionModule, bookmarksModule, downloadsModule, libraryModule, playlistsModule, queueModule, trackingModule, feedModule, updatesModule, mediaLinkModule, mihonModule, remotePlaylistModule, seriesModule, tagModule, settingsModule, subscriptionsModule, bookModule, comicReaderModule, playerModule, itemDialogsModule)
    single { library }
    single<StreamRepository> { library.streams }
    single<HistoryRepository> { library.history }
    single<BrowseRepository> { library.browse }
    single<ExtensionRepository> { library.extensions }
    single<FeedRepository> { library.feed }
    single<StreamRepository> { library.streams }
    single<ChannelRepository> { library.channels }
    single<SubscriptionRepository> { library.subscriptions }
    single<BackupRepository> { library.backup }
    single { library.gatekeeper }
    single { library.tunnelControl }
    single { library.trackerLogin }
    single { library.device }
    single(BackgroundScope) { library.scope }
    single<() -> Long>(Clock) { library.clock }
    single(IoDispatcher) { library.ioDispatcher }
    single<GroupRepository> { library.groups }
    single<MediaLinkRepository> { library.mediaLinkRepository }
    single<UpdatesRepository> { library.updates }
    single<BookmarkRepository> { library.bookmarkRepository }
    single<SeriesRepository> { library.seriesRepository }
    single<PlaylistRepository> { library.playlistRepository }
    single<TrackingRepository> { library.tracking }
    single<ArtworkRepository> { library.artwork }
    single<LocalBookRepository> { library.localBooks }
    single<QueueRepository> { library.queueRepository }
    single { library.prefs }
    single { library.http }
    single { library.networkPreferences }
    single { library.lockSecrets }
    // why: coreModule's, syncModule's and watchModule's, which this graph leaves out
    single { library.syncHost }
    single { library.deviceSync }
    single { library.watchTogether }
    single { library.device }
    single { library.workReader }
    single<CoroutineDispatcher>(IoDispatcher) { library.ioDispatcher }
    single<CoroutineScope>(BackgroundScope) { library.scope }
    single { library.networkPolicy }
    single(CacheDir) { library.cacheDir }
    single { library.branding }
    single { player }
    single { player.platform }
    single { player.controller }
    single(Clock) { library.clock }
    single { player.downloads }
    single { library.startup }
    single { library.linkResolver }
    single { library.titles }
    single { TrackerConfig(null, null, loopback = false) }
}

/** [App] on an isolated Koin graph of [library] and [player], so tests never share the global one. */
@Composable
internal fun TestApp(library: Library, player: PlayerUi, desktop: DesktopUi? = null, lock: AppLock? = null) {
    val koin = remember(library, player) { koinApplication { modules(testAppModule(library, player)) } }
    KoinIsolatedContext(koin) { App(desktop = desktop, lock = lock) }
}

/** A shell for one screen under test: the bottom bar on a compact window, or with [rail] the collapsed rail on an expanded one ([large] for the large class; [expanded] takes the expanded window with the bottom bar, for two-pane Settings). */
internal fun testShell(
    rail: Boolean = false,
    expanded: Boolean = false,
    large: Boolean = false,
    stack: ListStack = ListStack(),
    openChannel: (ChannelRoute) -> Unit = {},
): Shell {
    stack.onNavigate = { if (it is ChannelRoute) openChannel(it) }
    val suite = if (rail || large) NavigationSuiteType.WideNavigationRailCollapsed else NavigationSuiteType.ShortNavigationBarCompact
    val info = when {
        large -> windowInfo(1400, 900)
        rail || expanded -> windowInfo(1000, 800)
        else -> windowInfo(400, 800)
    }
    return Shell(Navigator(stack, Overlays(PlayerSheet())), suite, info)
}

/** Material's V2 window classes for a window of [widthDp] by [heightDp], as `currentWindowAdaptiveInfoV2` computes them. */
internal fun windowInfo(widthDp: Int, heightDp: Int): WindowAdaptiveInfo {
    val minWidth = listOf(0, 600, 840, 1200, 1600).last { widthDp >= it }
    val minHeight = listOf(0, 480, 900).last { heightDp >= it }
    return WindowAdaptiveInfo(WindowSizeClass(minWidth.toFloat(), minHeight.toFloat()), Posture())
}

@Composable
internal fun TestHost(
    library: Library,
    accessibility: Accessibility = Accessibility(),
    shell: Shell = testShell(),
    desktop: Boolean = false,
    levels: Levels = VideoDim(),
    content: @Composable () -> Unit,
) = TybaTheme(accessibility) {
    val player = remember(library) { testPlayerUi(library, levels) }
    // why: a destination under test takes its ViewModel with koinViewModel, so it needs the graph App would have
    val koin = remember(library, player) { koinApplication { modules(testAppModule(library, player)) } }
    KoinIsolatedContext(koin) {
        CompositionLocalProvider(
            LocalPlayerUi provides player,
            LocalNotices provides Notices(SnackbarHostState(), rememberCoroutineScope()),
            LocalDesktop provides desktop,
            LocalShell provides shell,
            LocalGridMargin provides shell.window.windowMargin,
        ) { Surface { content() } }
    }
}
