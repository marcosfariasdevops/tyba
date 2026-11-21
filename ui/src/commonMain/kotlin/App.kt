package io.gitlab.marcosfariasdev.tyba.ui

import org.jetbrains.compose.resources.getString
import io.gitlab.marcosfariasdev.tyba.core.sync.HandoffEvent
import io.gitlab.marcosfariasdev.tyba.core.sync.Handoff
import kotlinx.coroutines.delay
import io.gitlab.marcosfariasdev.tyba.core.library.start
import io.gitlab.marcosfariasdev.tyba.core.library.startupNotices
import io.gitlab.marcosfariasdev.tyba.core.library.Appearance
import io.gitlab.marcosfariasdev.tyba.core.library.appearance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.gitlab.marcosfariasdev.tyba.core.integrations.deArrowConfig
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.reduced
import io.gitlab.marcosfariasdev.tyba.core.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.core.lock.LockState
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.MiniPlayer
import io.gitlab.marcosfariasdev.tyba.ui.player.PipOverlay
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerScreen
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal object Routes {
    const val FEED = "feed"
    // why: under the feed's route, so the nav keeps Feed selected and reselecting Feed returns to its root (#9)
    const val SUBSCRIPTIONS = "feed/subscriptions"
    const val GROUPS = "feed/subscriptions/groups"
    const val GROUP_EDITOR = "feed/subscriptions/groups/edit"
    const val LIBRARY = "library"
    const val BROWSE = "browse"
    const val SETTINGS = "settings"
    const val FAILED_SUBSCRIPTIONS = "settings/failed"
}

internal enum class Destination(val route: String, val icon: ImageVector, val label: StringResource) {
    Feed(Routes.FEED, Icons.Default.Home, Res.string.nav_feed),
    Library(Routes.LIBRARY, Icons.Default.VideoLibrary, Res.string.nav_library),
    Browse(Routes.BROWSE, Icons.Default.Explore, Res.string.nav_browse),
}

internal enum class NavLayout { BOTTOM, RAIL, TOP }

// why: a portrait tablet is wide enough for the rail but holds like a phone, so it gets the bottom bar
internal fun navLayout(mode: UiLayout, desktop: Boolean, width: Dp, height: Dp): NavLayout = when (mode) {
    UiLayout.PHONE -> NavLayout.BOTTOM
    UiLayout.TABLET -> NavLayout.RAIL
    UiLayout.DESKTOP -> NavLayout.TOP
    UiLayout.AUTO -> when {
        desktop && width >= Sizes.topNavWindow -> NavLayout.TOP
        width < Sizes.railWindow -> NavLayout.BOTTOM
        !desktop && height > width -> NavLayout.BOTTOM
        else -> NavLayout.RAIL
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(library: Library, player: PlayerUi, desktop: Boolean = false, window: WindowControls? = null, lock: AppLock? = null, osAuth: OsAuth? = null, tray: Boolean = false, openFeed: Flow<Unit>? = null) = AppLanguage(library) {
    DataSaverImageLoader(library)
    val look by remember(library) { library.appearance() }.collectAsState(Appearance())
    val wholeApp = wholeAppActive(look.correctionScope, systemColorCorrection())
    val uiLayout = look.layout
    val colors = themeColors(look.palette, look.mode, systemTheme())
    TybaTheme(Accessibility(look.highContrast, look.animations.reduced(systemReducedMotion()), look.correction, look.correctionIntensity, wholeApp), colors) {
        SystemBars(MaterialTheme.colorScheme.background.luminance() < 0.5f)
        val nav = rememberNavController()
        val reduce = reduceMotion()
        val scope = rememberCoroutineScope()
        val notices = remember { Notices(SnackbarHostState(), scope) }
        val queueFeedback = remember { QueueFeedback() }
        val search = remember { BrowseSession(library, scope) }
        LaunchedEffect(library) { library.start { name, bytes -> writeAutoBackup(library, name, bytes) } }
        val chrome = MaterialTheme.colorScheme.surfaceContainer
        val pip by player.platform.windowMode.inPictureInPicture.collectAsState()
        if (pip) {
            if (desktop) PipOverlay(player, window) else player.platform.VideoSurface(Modifier.fillMaxSize().mediaCorrection())
            return@TybaTheme
        }
        val lockUi = remember(lock, osAuth) { lock?.let { LockUi(it, osAuth) } }
        val lockState = lock?.state?.collectAsState()?.value ?: LockState.OPEN
        // why: ADR 0017, the UI leaves composition while locked (dialogs and popups too); nav lives above, so unlocking returns to the same screen
        if (lockUi != null && lockState != LockState.OPEN) {
            CompositionLocalProvider(LocalWindowControls provides window) {
                if (lockState == LockState.LOCKED) LockScreen(library, lockUi) else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            }
            return@TybaTheme
        }
        val nowPlaying by player.controller.nowPlaying.collectAsState()
        val downloads by remember { player.downloads.downloads() }.collectAsState(emptyList())
        val deArrow by remember { library.deArrowConfig() }.collectAsState(null)
        val activeDownloads = downloads.count { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
        val current = nav.currentBackStackEntryAsState().value?.destination?.route
        val reselected = remember { MutableSharedFlow<String>(extraBufferCapacity = 1) }
        var settingsSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
        var editedGroup by rememberSaveable { mutableStateOf<Long?>(null) }
        // why: Settings on a phone is pushed over a destination, and the bottom bar keeps showing which one
        var lastDestination by rememberSaveable { mutableStateOf(Destination.Feed) }
        Destination.entries.firstOrNull { current == it.route || current?.startsWith(it.route + "/") == true }?.let { lastDestination = it }
        val inSettings = current == Routes.SETTINGS || current == Routes.FAILED_SUBSCRIPTIONS

        fun switchTo(route: String) = nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        fun select(d: Destination) {
            // why: otherwise restoreState would bring a channel page back when switching destinations
            while (nav.currentBackStackEntry?.destination?.let { it.hasRoute<ChannelRoute>() || it.hasRoute<CreatorRoute>() || it.hasRoute<RemotePlaylistRoute>() } == true) nav.popBackStack()
            // why: leaving Settings through the nav drops it from the stack, or it would be saved and restored as part of the destination under it
            if (inSettings) nav.popBackStack()
            val at = nav.currentBackStackEntry?.destination?.route
            when {
                at == d.route -> if (!inSettings) reselected.tryEmit(d.route)
                at?.startsWith(d.route + "/") == true -> if (!inSettings) nav.popBackStack(d.route, inclusive = false)
                else -> switchTo(d.route)
            }
        }

        if (openFeed != null) LaunchedEffect(openFeed) { openFeed.collect { player.expanded = false; select(Destination.Feed) } }

        // why: ADR 0015, one filter at the window root so images and the video drawn in Compose are corrected too
        BoxWithConstraints(Modifier.fillMaxSize().mouseNavigation(nav, player)) {
            val layout = navLayout(uiLayout, desktop, maxWidth, maxHeight)
            val topNav = layout == NavLayout.TOP
            val rail = layout == NavLayout.RAIL
            // why: a bar across a tablet-wide window is mostly empty, so there the mini-player is the desktop's card (the top bar draws its own); an explicit mode picks it regardless of width
            val floatingPlayer = if (uiLayout == UiLayout.AUTO) !topNav && maxWidth >= Sizes.railWindow else rail
            val shell = remember(rail, maxWidth >= Sizes.wideWindow, topNav) {
                Shell(
                    rail = rail, wide = maxWidth >= Sizes.wideWindow, reselectedRoutes = reselected, topNav = topNav,
                    openSettings = { category ->
                        if (category != settingsSection?.category) settingsSection = category?.sections?.first()
                        if (rail) switchTo(Routes.SETTINGS) else nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
                    },
                    openChannel = { r -> player.expanded = false; nav.navigate(r) },
                    openCreator = { r -> player.expanded = false; nav.navigate(r) },
                    openFailedSubscriptions = { player.expanded = false; nav.navigate(Routes.FAILED_SUBSCRIPTIONS) { launchSingleTop = true } },
                    openPlaylist = { r -> player.expanded = false; nav.navigate(r) },
                )
            }
            val currentShell by rememberUpdatedState(shell)
            LaunchedEffect(library) { library.startupNotices.collect { notices.show(it, currentShell) } }
            LaunchedEffect(player) {
                Handoff(library, player.controller).run { e ->
                    notices.show(
                        when (e) {
                            is HandoffEvent.Prepared -> getString(Res.string.handoff_from, e.deviceName)
                            is HandoffEvent.PlayingElsewhere -> getString(Res.string.handoff_playing_on, e.deviceName)
                        },
                    )
                }
            }
            LaunchedEffect(Unit) { if (reopenLanguageSettings) { reopenLanguageSettings = false; shell.openSettings(SettingsCategory.LANGUAGE) } }
            val icon: @Composable (Destination) -> Unit = { d ->
                if (d == Destination.Library) LibraryIcon(d.icon, activeDownloads, queueFeedback)
                else Icon(d.icon, null)
            }
            val content: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier) {
                    Box(Modifier.weight(1f)) {
                        Surface(Modifier.fillMaxSize()) {
                            NavHost(
                                nav, startDestination = Routes.FEED,
                                enterTransition = { navEnter(reduce) }, exitTransition = { navExit(reduce) },
                                popEnterTransition = { navEnter(reduce) }, popExitTransition = { navExit(reduce) },
                            ) {
                                val back: () -> Unit = { nav.popBackStack() }
                                composable(Routes.FEED) { FeedScreen(library, onOpenSubscriptions = { nav.navigate(Routes.SUBSCRIPTIONS) { launchSingleTop = true } }) }
                                composable(Routes.SUBSCRIPTIONS) { SubscriptionsScreen(library, onManageGroups = { nav.navigate(Routes.GROUPS) }, onBack = back) }
                                composable(Routes.GROUPS) { GroupsScreen(library, onEdit = { editedGroup = it; nav.navigate(Routes.GROUP_EDITOR) }, onBack = back) }
                                composable(Routes.GROUP_EDITOR) { GroupEditorScreen(library, editedGroup, onBack = back) }
                                composable(Routes.LIBRARY) { LibraryScreen(library, onPlay = player::open) }
                                composable(Routes.BROWSE) { BrowseScreen(library, search) }
                                composable<ChannelRoute> { entry -> ChannelScreen(library, entry.toRoute(), onBack = back, onOpenPlaylist = { nav.navigate(it) }) }
                                composable<CreatorRoute> { entry -> CreatorScreen(library, entry.toRoute(), onBack = back) }
                                composable<RemotePlaylistRoute> { entry -> RemotePlaylistScreen(library, entry.toRoute(), onBack = back) }
                                composable(Routes.FAILED_SUBSCRIPTIONS) { FailedSubscriptionsScreen(library, onBack = back) }
                                composable(Routes.SETTINGS) { SettingsScreen(library, settingsSection, { settingsSection = it }, onBack = if (rail) null else back) }
                            }
                        }
                        // why: the app's one snackbar sits above the mini-player and the bottom bar
                        ThemedSnackbarHost(notices.host, Modifier.align(Alignment.BottomCenter).padding(bottom = player.floatingLift))
                        if (floatingPlayer || topNav) FloatingPlayer(player, Modifier)
                    }
                    if (!topNav && !floatingPlayer && nowPlaying != null && !player.expanded) MiniPlayer(player)
                }
            }
            CompositionLocalProvider(LocalPlayerUi provides player, LocalBranding provides BrandingContext(library, deArrow), LocalNotices provides notices, LocalQueueFeedback provides queueFeedback, LocalDesktop provides desktop, LocalTray provides tray, LocalShell provides shell, LocalWindowControls provides window, LocalLock provides lockUi) {
                if (topNav) TopNavShell(
                    Destination.entries.map { d -> NavEntry(stringResource(d.label), { icon(d) }, !inSettings && d == lastDestination) { select(d) } },
                    NavEntry(stringResource(Res.string.nav_settings), {}, inSettings) { if (!inSettings) shell.openSettings(settingsSection?.category) },
                    library = library,
                    search = search,
                    onSearch = { q -> search.submit(q); if (current != Routes.BROWSE) select(Destination.Browse) },
                    onHome = { select(Destination.Feed) },
                    content = content,
                ) else if (rail) Column(Modifier.fillMaxSize()) {
                    WindowTitleBar(onHome = { select(Destination.Feed) })
                    Row(Modifier.weight(1f)) {
                        WideNavigationRail(
                            Modifier.width(Sizes.rail).fillMaxHeight(),
                            colors = WideNavigationRailDefaults.colors(containerColor = chrome),
                        ) {
                            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                                for (d in Destination.entries) WideNavigationRailItem(
                                    selected = !inSettings && d == lastDestination,
                                    onClick = { select(d) },
                                    icon = { icon(d) },
                                    label = { Text(stringResource(d.label), maxLines = 1) },
                                    railExpanded = false,
                                )
                                WideNavigationRailItem(
                                    selected = inSettings,
                                    onClick = { if (!inSettings) shell.openSettings(settingsSection?.category) },
                                    icon = { Icon(Icons.Default.Settings, null) },
                                    label = { Text(stringResource(Res.string.nav_settings), maxLines = 1) },
                                    railExpanded = false,
                                )
                            }
                        }
                        // why: with a rail nothing else keeps the mini-player and lists clear of the system navigation bar
                        content(Modifier.weight(1f).windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)))
                    }
                } else Column(Modifier.fillMaxSize()) {
                    WindowTitleBar(onHome = { select(Destination.Feed) })
                    content(Modifier.weight(1f))
                    ShortNavigationBar(containerColor = chrome) {
                        for (d in Destination.entries) ShortNavigationBarItem(
                            selected = d == lastDestination,
                            onClick = { select(d) },
                            icon = { icon(d) },
                            label = { Text(stringResource(d.label), maxLines = 1) },
                        )
                    }
                }
                if (player.expanded && nowPlaying != null) {
                    BackHandler(enabled = true) { player.expanded = false }
                    ExpandedPlayer(player, window != null)
                }
            }
        }
    }
}

/** The expanded player page. One fixed composition shape, so toggling fullscreen never recreates the video surface. */
@Composable
internal fun ExpandedPlayer(player: PlayerUi, titleBar: Boolean) {
    val fullscreen by player.platform.windowMode.fullscreen.collectAsState()
    Surface(Modifier.fillMaxSize()) {
        // why: an if/else around two PlayerScreen calls made fullscreen dispose the mpv view and create a new one; the new one stayed black
        PlayerScreen(player, onCollapse = { player.expanded = false }, titleBar = titleBar && !fullscreen)
    }
}

/** The Library nav icon: bounces and shows "+1" for 1.5 s when something is queued, otherwise the active-downloads badge. */
@Composable
private fun LibraryIcon(icon: ImageVector, activeDownloads: Int, feedback: QueueFeedback) {
    var plusOne by remember { mutableStateOf(false) }
    LaunchedEffect(feedback.plusOnes) {
        if (feedback.plusOnes > 0) { plusOne = true; delay(1500); plusOne = false }
    }
    Box(Modifier.queueBounce(feedback.navPulse)) {
        when {
            plusOne -> BadgedBox({ Badge { Text("+1") } }) { Icon(icon, null) }
            activeDownloads > 0 -> BadgedBox({ val downloads = stringResource(Res.string.a11y_media_downloads_active, activeDownloads); Badge(Modifier.semantics { contentDescription = downloads }) { Text("$activeDownloads") } }) { Icon(icon, null) }
            else -> Icon(icon, null)
        }
    }
}
