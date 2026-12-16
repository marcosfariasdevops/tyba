package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.reduced
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DataSaverImageLoader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FloatingPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyRecording
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalBranding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalFloatingLift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalRetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTitleLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTray
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalWindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavStack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoticesHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShortcutsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemBars
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tab
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TabMemories
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.appShortcut
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.isRail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mouseNavigation
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navExit
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navigationSuiteType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pushedKinds
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reopenLanguageSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.core.screenName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemColorCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemReducedMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.themeColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wholeAppActive
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.requestedDevicePage
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockUi
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.OsAuth
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.player.MiniPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PipOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.LocalQueueFeedback
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.QueueFeedback
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.queueBounce
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderAudio
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_media_downloads_active
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.handoff_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.handoff_playing_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unavailable_reason
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_unread
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.CrashPrompt
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TunnelInfoScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchNavigation
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchTogetherUi
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchTogetherViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.rememberWatchControls
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okio.Path
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val Destination.icon: ImageVector get() = when (this) {
    Destination.Feed -> Icons.Default.Home
    Destination.Library -> Icons.Default.VideoLibrary
    Destination.Browse -> Icons.Default.Explore
}

private val Destination.outlinedIcon: ImageVector get() = when (this) {
    Destination.Feed -> Icons.Outlined.Home
    Destination.Library -> Icons.Outlined.VideoLibrary
    Destination.Browse -> Icons.Outlined.Explore
}

private val Destination.motion: NavMotion get() = when (this) {
    Destination.Feed -> NavMotion.HOP
    Destination.Library -> NavMotion.SHELVE
    Destination.Browse -> NavMotion.COMPASS
}

@Composable
private fun SettingsNavIcon(selected: Boolean) = NavIcon(Icons.Outlined.Settings, Icons.Default.Settings, selected, NavMotion.SPIN)

private val Destination.label: StringResource get() = when (this) {
    Destination.Feed -> Res.string.nav_feed
    Destination.Library -> Res.string.nav_library
    Destination.Browse -> Res.string.nav_browse
}

/** [NavStack] over the app's `NavController`. */
private class NavControllerStack(private val nav: NavHostController) : NavStack {
    override val top: Any? get() = nav.currentBackStackEntry?.let { e ->
        pushedKinds.firstNotNullOfOrNull { it.routeOf(e) } ?: e.destination.route
    }
    override val topId: Any? get() = nav.currentBackStackEntry?.id

    override fun navigate(route: Any, singleTop: Boolean) {
        if (route is String) nav.navigate(route) { launchSingleTop = singleTop } else nav.navigate(route) { launchSingleTop = singleTop }
    }

    override fun pop() {
        nav.popBackStack()
    }

    override fun popTo(route: String) {
        nav.popBackStack(route, inclusive = false)
    }

    override fun switchTo(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
// why: pairLink is the inbox the platform code pushes a scanned or opened link into; App collects it and clears it once shown
@Suppress("MutableParams")
fun App(modifier: Modifier = Modifier, desktop: DesktopUi? = null, lock: AppLock? = null, osAuth: OsAuth? = null, pairLink: MutableStateFlow<PairRequest?>? = null, qrScanner: QrScanner? = null, backgroundReach: BackgroundReach? = null, watchLink: MutableStateFlow<String?>? = null, watchEnd: MutableStateFlow<ActiveWatch.Hosting?>? = null) {
    // why: ADR 0002, the entry points start Koin and App is the destination that takes the graph from it; the screens below get it as parameters
    val player = koinInject<PlayerUi>()
    val startup = koinInject<AppStartup>()
    val network = koinInject<NetworkPolicy>()
    val lockSecrets = koinInject<LockSecrets>()
    val clock = koinInject<() -> Long>(Clock)
    val cacheDir = koinInject<Path>(CacheDir)
    val background = koinInject<CoroutineScope>(BackgroundScope)
    val shell = koinViewModel<AppViewModel>()
    val io = koinInject<CoroutineDispatcher>(IoDispatcher)
    val books = koinInject<LocalBookRepository>()
    val titleLanguages = koinInject<TitleLanguagesUseCase>()
    val hasBookCopy: suspend (String) -> Boolean = remember(books, io) { { id -> withContext(io) { books.hasCopy(id) } } }
    val language by shell.language.collectAsState()
    val manifests by shell.manifests.collectAsState()
    CompositionLocalProvider(LocalQrScanner provides qrScanner, LocalBackgroundReach provides backgroundReach) {
        AppLanguage(language, manifests) {
            DataSaverImageLoader(network, cacheDir, background, player.downloads)
            val shellState by shell.uiState.collectAsState()
            val look = shellState.look
            val wholeApp = wholeAppActive(look.correctionScope, systemColorCorrection(io))
            val uiLayout = look.layout
            val colors = themeColors(look.palette, look.mode, systemTheme())
            TybaTheme(Accessibility(look.highContrast, look.animations.reduced(systemReducedMotion(io)), look.correction, look.correctionIntensity, wholeApp), colors) {
                SystemBars(MaterialTheme.colorScheme.background.luminance() < 0.5f)
                val nav = rememberNavController()
                val reduce = reduceMotion()
                val scope = rememberCoroutineScope()
                val notices = remember { Notices(SnackbarHostState(), scope) }
                val watchUi = koinViewModel<WatchTogetherViewModel>()
                WatchNotices(watchUi, notices)
                val pairingUi = koinViewModel<PairingViewModel>()
                // why: an entry a source lists as unavailable never opens; its reason comes from the one place everything opens through (docs/reader.md)
                LaunchedEffect(player.blocked) {
                    val item = player.blocked ?: return@LaunchedEffect
                    player.blocked = null
                    val reason = item.unavailable?.takeIf { it.isNotBlank() }
                    notices.show(if (reason != null) getString(Res.string.series_unavailable_reason, reason) else getString(Res.string.series_unavailable))
                }
                val queueFeedback = remember(player) { QueueFeedback { player.expanded } }
                val search: BrowseViewModel = koinViewModel()
                val tabs = remember { TabMemories(scope) }
                DisposableEffect(startup) {
                    startup.start(backupFolder = shell.backupFolder())
                    onDispose {}
                }
                val chrome = MaterialTheme.colorScheme.surfaceContainer
                val overlays = remember(player) { Overlays(player) }
                val navigator = rememberSaveable(
                    nav,
                    overlays,
                    saver = listSaver(
                        save = { listOf(it.lastDestination.name, it.settingsSection?.name) },
                        restore = { Navigator(NavControllerStack(nav), overlays, Destination.valueOf(it[0] as String), it[1]?.let { name -> SettingsSection.entries.firstOrNull { s -> s.name == name } }) },
                    ),
                ) { Navigator(NavControllerStack(nav), overlays) }
                // why: the navigator hears of back-stack changes from an effect, not from a state write during composition (ADR 0015)
                LaunchedEffect(nav, navigator) { nav.currentBackStackEntryFlow.collect { navigator.onStackChanged() } }
                // why: ADR 0012, a tray request or a notice that arrives while locked waits for the unlock instead of being dropped
                var pairFromTray by remember { mutableStateOf(false) }
                // why: the graph is set by the NavHost below the gate, so after an unlock it can lag the state change by a frame
                val untilShown: suspend () -> Unit = {
                    lock?.state?.first { it == LockState.OPEN }
                    nav.currentBackStackEntryFlow.first()
                }
                desktop?.openFeed?.let { openFeed ->
                    LaunchedEffect(openFeed, lock) {
                        openFeed.collect {
                            untilShown()
                            navigator.showFeed()
                        }
                    }
                }
                // why: the tray's device lines and Connect entry; the request carries a device id for the per-device page to come (#83), which Devices ignores for now
                desktop?.openDevices?.let { openDevices ->
                    LaunchedEffect(openDevices, lock) {
                        openDevices.collect {
                            untilShown()
                            requestedDevicePage.value = it.deviceId
                            navigator.openSettings(SettingsCategory.DEVICES)
                            if (it.pair) pairFromTray = true
                        }
                    }
                }
                LaunchedEffect(startup, lock) {
                    startup.notices.collect {
                        untilShown()
                        notices.show(it, navigator)
                    }
                }
                val pip by player.platform.windowMode.inPictureInPicture.collectAsState()
                if (pip) {
                    if (desktop != null) PipOverlay(player, desktop.window) else player.platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
                    return@TybaTheme
                }
                val lockUi = remember(lock, osAuth) { lock?.let { LockUi(it, osAuth) } }
                val lockState = lock?.state?.collectAsState()?.value ?: LockState.OPEN
                // why: ADR 0012, the UI leaves composition while locked (dialogs and popups too); nav lives above, so unlocking returns to the same screen
                if (lockUi != null && lockState != LockState.OPEN) {
                    CompositionLocalProvider(LocalWindowControls provides desktop?.window) {
                        if (lockState == LockState.LOCKED) LockScreen(lockSecrets, clock, lockUi) else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                    }
                    return@TybaTheme
                }
                LaunchedEffect(watchLink) {
                    watchLink?.filterNotNull()?.collect { request ->
                        watchUi.enteringLink = false
                        watchUi.link = request
                        watchLink.compareAndSet(request, null)
                    }
                }
                LaunchedEffect(watchEnd) {
                    watchEnd?.filterNotNull()?.collect { request ->
                        watchUi.requestEnd(request)
                        watchEnd.compareAndSet(request, null)
                    }
                }
                LaunchedEffect(desktop?.watchQuit, desktop?.confirmWatchQuit) {
                    val inbox = desktop?.watchQuit ?: return@LaunchedEffect
                    val confirmQuit = desktop.confirmWatchQuit ?: return@LaunchedEffect
                    inbox.filterNotNull().collect { expected ->
                        watchUi.requestEnd(expected, confirmQuit)
                        inbox.compareAndSet(expected, null)
                    }
                }
                val watchSession by watchUi.watch.session.collectAsState()
                val together = rememberWatchControls(watchUi)
                val nowPlaying by player.controller.nowPlaying.collectAsState()
                val activeDownloads by remember(player) { player.downloads.downloads().map { l -> l.count { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED } }.distinctUntilChanged() }.collectAsState(0)
                val deArrow = shellState.deArrow
                val unreadUpdates = shellState.unreadUpdates
                DisposableEffect(player, navigator) {
                    player.showSeries = { navigator.openSeries(SeriesRoute(it.source, it.seriesId, it.title, it.poster)) }
                    onDispose { player.showSeries = {} }
                }
                // why: the route's name only, with no ids or titles, so a pasted memory report says where the user was and nothing about what they watched
                val screen = screenName(nav.currentBackStackEntryAsState().value?.destination)
                DisposableEffect(screen) {
                    if (screen != null) Diagnostics.mark("screen $screen")
                    onDispose {}
                }
                val inSettings = navigator.inSettings
                var showHelp by remember { mutableStateOf(false) }
                var typing by remember { mutableStateOf(false) }
                val keymap = shellState.keymap
                val gate by shell.gate.collectAsState()
                if (showHelp) ShortcutsDialog(keymap) { showHelp = false }

                if (pairFromTray) {
                    val pairing by pairingUi.uiState.collectAsState()
                    PairDialog(pairing, pairingUi.events) { pairFromTray = false }
                }
                // why: held in the flow, not in composition, so a link that arrives while the app is locked waits for the unlock
                // why: ADR 0012, the confirmation of an opened link therefore also appears only after the unlock
                val request = pairLink?.collectAsState()?.value
                if (pairLink != null && request != null) {
                    DisposableEffect(request) {
                        navigator.openSettings(SettingsCategory.DEVICES)
                        onDispose {}
                    }
                    val pairing by pairingUi.uiState.collectAsState()
                    PairDialog(pairing, pairingUi.events, request) { pairLink.value = null }
                }
                // why: its exporter reports through Notices, which the content below provides only further down
                CompositionLocalProvider(LocalNotices provides notices) { CrashPrompt() }

                // why: ADR 0013, one filter at the window root so images and the video drawn in Compose are corrected too
                Box(
                    modifier.fillMaxSize().mouseNavigation(navigator).onFocusChanged { typing = it.hasFocus }.onPreviewKeyEvent { e ->
                        // why: a focused field or an open player panel may be taking text, so only the Ctrl shortcuts act there; the player owns plain keys while it is expanded
                        if (KeyRecording.active) return@onPreviewKeyEvent false
                        // why: with no header, Ctrl+K is Browse's field: it opens Browse and focuses the field, even from another field
                        if (e.type == KeyEventType.KeyDown && e.key == Key.K && (e.isCtrlPressed || e.isMetaPressed)) {
                            overlays.closeAll()
                            navigator.select(Destination.Browse)
                            search.field.requestFocus()
                            return@onPreviewKeyEvent true
                        }
                        val action = e.appShortcut(typing || overlays.anyOpen, keymap) ?: return@onPreviewKeyEvent false
                        val go = { d: Destination ->
                            overlays.closeAll()
                            navigator.select(d)
                        }
                        when (action) {
                            AppShortcut.OpenSettings -> {
                                overlays.closeAll()
                                navigator.openSettings()
                            }

                            AppShortcut.GoFeed -> go(Destination.Feed)

                            AppShortcut.GoLibrary -> go(Destination.Library)

                            AppShortcut.GoBrowse -> go(Destination.Browse)

                            AppShortcut.ToggleMiniPlayer -> if (player.expanded) {
                                player.expanded = false
                            } else if ((player.reading != null || player.readingBook != null) && nowPlaying != null) {
                                // why: docs/player.md, over a reader the shortcut tucks the player toolbar away and brings it back instead of leaving the page
                                shell.toggleReaderTuck()
                            } else if (nowPlaying != null) {
                                player.expanded = true
                            }

                            AppShortcut.ShowShortcuts -> showHelp = true

                            AppShortcut.ToggleSfw -> if (sfwModeOffered(gate.max)) shell.setSfwMode(!gate.sfwMode)

                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                ) {
                    val adaptive = currentWindowAdaptiveInfoV2()
                    val suite = navigationSuiteType(uiLayout, adaptive)
                    val rail = suite.isRail
                    // why: a bar across a tablet-wide window is mostly empty, so there the mini-player is the desktop's card; an explicit mode picks it regardless of width
                    val floatingPlayer = if (uiLayout == UiLayout.AUTO) adaptive.atLeastMedium else rail
                    val shellLayout = remember(navigator, suite, adaptive) { Shell(navigator, suite, adaptive) }
                    LaunchedEffect(player) {
                        shell.runHandoff { e ->
                            notices.show(
                                when (e) {
                                    is HandoffEvent.Prepared -> getString(Res.string.handoff_from, e.deviceName)
                                    is HandoffEvent.PlayingElsewhere -> getString(Res.string.handoff_playing_on, e.deviceName)
                                },
                            )
                        }
                    }
                    DisposableEffect(Unit) {
                        if (reopenLanguageSettings) {
                            reopenLanguageSettings = false
                            navigator.openSettings(SettingsSection.LANGUAGE)
                        }
                        onDispose {}
                    }
                    val icon: @Composable (Destination) -> Unit = { d ->
                        val navIcon: @Composable () -> Unit = { NavIcon(d.outlinedIcon, d.icon, navigator.highlighted(d), d.motion) }
                        if (d == Destination.Library) {
                            LibraryIcon(navIcon, activeDownloads, unreadUpdates, queueFeedback)
                        } else {
                            navIcon()
                        }
                    }
                    val content: @Composable (Modifier) -> Unit = { modifier ->
                        Column(modifier) {
                            Box(Modifier.weight(1f)) {
                                Surface(Modifier.fillMaxSize()) {
                                    NavHost(
                                        nav,
                                        startDestination = Routes.FEED,
                                        enterTransition = { navEnter(reduce) },
                                        exitTransition = { navExit(reduce) },
                                        popEnterTransition = { navEnter(reduce) },
                                        popExitTransition = { navExit(reduce) },
                                    ) {
                                        val back = navigator::back
                                        composable(Routes.FEED) {
                                            Tab(tabs, Routes.FEED) {
                                                FeedScreen(
                                                    onPlay = player::open,
                                                    onOpenSubscriptions = navigator::openSubscriptions,
                                                    onSearchSources = { q ->
                                                        search.field.submit(q, BrowsePlace.Home)
                                                        navigator.showSearch()
                                                    },
                                                )
                                            }
                                        }
                                        composable(Routes.SUBSCRIPTIONS) { SubscriptionsScreen(onManageGroups = { navigator.openGroups() }, onBack = back) }
                                        composable(Routes.GROUPS) { GroupsScreen(onBack = back, focus = navigator.groupsFocus, onFocusConsumed = { navigator.groupsFocus = null }) }
                                        composable(Routes.LIBRARY) { Tab(tabs, Routes.LIBRARY) { LibraryScreen(onPlay = player::open, onPlayFrom = player::open, onShowPlayer = { player.expanded = true }) } }
                                        composable(Routes.BROWSE) { Tab(tabs, Routes.BROWSE) { BrowseScreen(search, onPlay = player::open) } }
                                        composable<ChannelRoute> { entry -> ChannelScreen(entry.toRoute(), onPlay = player::open, onBack = back, onOpenPlaylist = navigator::openPlaylist) }
                                        composable<SeriesRoute> { entry -> SeriesScreen(entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<MediaLinkRoute> { entry -> MediaLinkScreen(entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<RemotePlaylistRoute> { entry -> RemotePlaylistScreen(entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<TagRoute> { entry -> TagScreen(entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<BrowseSourceRoute> { entry -> BrowseSourceScreen(search, entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<BrowseSectionRoute> { entry -> BrowseSectionScreen(search, entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable<BrowseResultsRoute> { entry -> BrowseResultsScreen(search, entry.toRoute(), onPlay = player::open, onBack = back) }
                                        composable(Routes.FAILED_SUBSCRIPTIONS) { FailedSubscriptionsScreen(onBack = back) }
                                        composable(Routes.TUNNEL_INFO) { TunnelInfoScreen(onBack = back) }
                                        composable(Routes.SETTINGS) { Tab(tabs, Routes.SETTINGS) { SettingsScreen(navigator.settingsSection, { navigator.settingsSection = it }, onBack = null, lock = lockUi, onJoinWatch = { watchUi.enteringLink = true }) } }
                                    }
                                }
                                // why: the app's one snackbar sits above the mini-player and the bottom bar; while an overlay is open it is drawn above it instead (the player draws its own copy)
                                if (!overlays.anyOpen) NoticesHost(notices.host, Modifier.align(Alignment.BottomCenter).padding(bottom = player.floatingLift))
                                if (floatingPlayer) FloatingPlayer(player, shellState.miniPlayerAnchor, shell::moveMiniPlayer, Modifier)
                            }
                            if (!floatingPlayer && nowPlaying != null && !overlays.anyOpen) MiniPlayer(player)
                        }
                    }
                    val branding = remember(shell, deArrow) { shell.branding(deArrow) }
                    val retry = remember(network) { RetryPolicy { s -> network.networkImagesBlocked().first() || (s != null && network.sparesImages(s)) } }
                    CompositionLocalProvider(LocalKeymap provides keymap, LocalContentGate provides gate, LocalFloatingLift provides player.floatingLift, LocalBranding provides branding, LocalRetryPolicy provides retry, LocalNotices provides notices, LocalQueueFeedback provides queueFeedback, LocalDesktop provides (desktop != null), LocalTray provides (desktop?.tray == true), LocalShell provides shellLayout, LocalGridMargin provides adaptive.windowMargin, LocalCompactWindow provides !adaptive.atLeastMedium, LocalWindowControls provides desktop?.window, LocalTitleLanguages provides titleLanguages) {
                        val label: @Composable (String) -> Unit = { Text(it, maxLines = 1) }
                        NavigationSuiteScaffold(
                            navigationItems = {
                                for (d in Destination.entries) {
                                    NavigationSuiteItem(
                                        selected = navigator.highlighted(d),
                                        onClick = { navigator.select(d) },
                                        icon = { icon(d) },
                                        label = { label(stringResource(d.label)) },
                                        navigationSuiteType = suite,
                                    )
                                }
                                NavigationSuiteItem(
                                    selected = inSettings,
                                    onClick = navigator::selectSettings,
                                    icon = { SettingsNavIcon(inSettings) },
                                    label = { label(stringResource(Res.string.nav_settings)) },
                                    navigationSuiteType = suite,
                                )
                            },
                            navigationSuiteType = suite,
                            navigationSuiteColors = NavigationSuiteDefaults.colors(
                                shortNavigationBarContainerColor = chrome,
                                wideNavigationRailColors = WideNavigationRailDefaults.colors(containerColor = chrome),
                            ),
                            containerColor = chrome,
                            // why: the destinations and Settings sit as one group in the middle of the rail
                            navigationItemVerticalArrangement = Arrangement.Center,
                        ) {
                            if (rail) {
                                // why: with a rail nothing else keeps the mini-player and lists clear of the system navigation bar
                                val navInsets = Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                                // why: docs/ui.md, the content is a rounded card on the chrome; the desktop window buttons sit in the chrome above it, without a title bar
                                Column(Modifier.fillMaxSize()) {
                                    if (desktop?.window != null) {
                                        WindowButtonStrip()
                                    } else {
                                        Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)).height(Spacing.sm))
                                    }
                                    Box(Modifier.weight(1f).padding(end = Spacing.sm, bottom = Spacing.sm).clip(MaterialTheme.shapes.large)) { content(Modifier.fillMaxSize().then(navInsets)) }
                                }
                            } else {
                                Column(Modifier.fillMaxSize()) {
                                    WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                                    content(Modifier.weight(1f))
                                }
                            }
                        }
                        // why: docs/reader.md, a comic chapter reads over the whole app, as the expanded player plays over it
                        ReaderScreen(player, together)
                        // why: docs/reader.md, a book reads over the whole app like a comic
                        BookReaderScreen(player, together)
                        ReaderAudio(player)
                        // why: docs/player.md, the player opened from a reader's toolbar draws over the reader, and back returns to the page
                        if (player.expanded && nowPlaying != null) {
                            BackHandler(enabled = true) { player.expanded = false }
                            ExpandedPlayer(player, desktop?.window != null, together)
                        }
                        // why: media screens cover the app, including the snackbar host beneath them
                        if (overlays.anyOpen) {
                            val lift = if (player.expanded) 0.dp else 72.dp
                            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))) {
                                NoticesHost(notices.host, Modifier.align(Alignment.BottomCenter).padding(bottom = lift))
                            }
                        }
                        WatchNavigation(player, watchSession, notices, hasBookCopy)
                        WatchTogetherUi(watchUi, watchSession)
                    }
                }
            }
        }
    }
}

/** The expanded player page, with Watch together's [together] from App. One fixed composition shape, so toggling fullscreen never recreates the video surface. */
@Composable
internal fun ExpandedPlayer(player: PlayerUi, titleBar: Boolean, together: WatchControls) {
    val fullscreen by player.platform.windowMode.fullscreen.collectAsState()
    // why: edge to edge, the status and navigation bars draw over the page (#98); fullscreen hides them and the video takes the whole screen
    val bars = if (fullscreen) WindowInsets(0) else WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Surface(Modifier.fillMaxSize()) {
        // why: an if/else around two PlayerScreen calls made fullscreen dispose the mpv view and create a new one; the new one stayed black
        Box(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
            PlayerScreen(player, onCollapse = { player.expanded = false }, titleBar = titleBar && !fullscreen, together = together)
        }
    }
}

/** The Library nav icon: bounces and shows "+1" for 1.5 s when something is queued, otherwise the active-downloads badge. */
@Composable
// why: the icon is a stateless vector; one badge variant is alive at a time
@Suppress("ContentSlotReused")
private fun LibraryIcon(icon: @Composable () -> Unit, activeDownloads: Int, unread: Int, feedback: QueueFeedback) {
    var plusOne by remember { mutableStateOf(false) }
    LaunchedEffect(feedback.plusOnes) {
        if (feedback.plusOnes > 0) {
            plusOne = true
            delay(1500)
            plusOne = false
        }
    }
    Box(Modifier.queueBounce(feedback.navPulse)) {
        when {
            plusOne -> BadgedBox({ Badge { Text("+1") } }) { icon() }

            activeDownloads > 0 -> BadgedBox({
                val downloads = stringResource(Res.string.a11y_media_downloads_active, activeDownloads)
                Badge(Modifier.semantics { contentDescription = downloads }) { Text("$activeDownloads") }
            }) { icon() }

            unread > 0 -> BadgedBox({
                val label = pluralStringResource(Res.plurals.updates_unread, unread, unread)
                Badge(Modifier.semantics { contentDescription = label }) { Text(if (unread > 99) "99+" else "$unread") }
            }) { icon() }

            else -> icon()
        }
    }
}
