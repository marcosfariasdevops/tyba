package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.player.ShortcutsPref
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import io.gitlab.marcosfariasdev.tyba.core.player.AppShortcut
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeChromePref
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeVariant
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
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
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.navigation.NavHostController
import androidx.compose.runtime.saveable.listSaver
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
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.StringResource
import io.gitlab.marcosfariasdev.tyba.core.library.unreadUpdates
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
        val d = e.destination
        when {
            d.hasRoute<ChannelRoute>() -> e.toRoute<ChannelRoute>()
            d.hasRoute<CreatorRoute>() -> e.toRoute<CreatorRoute>()
            d.hasRoute<RemotePlaylistRoute>() -> e.toRoute<RemotePlaylistRoute>()
            else -> d.route
        }
    }
    override val topId: Any? get() = nav.currentBackStackEntry?.id

    override fun navigate(route: Any, singleTop: Boolean) {
        if (route is String) nav.navigate(route) { launchSingleTop = singleTop } else nav.navigate(route) { launchSingleTop = singleTop }
    }

    override fun pop() { nav.popBackStack() }

    override fun popTo(route: String) { nav.popBackStack(route, inclusive = false) }

    override fun switchTo(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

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
fun App(library: Library, player: PlayerUi, desktop: Boolean = false, window: WindowControls? = null, lock: AppLock? = null, osAuth: OsAuth? = null, tray: Boolean = false, openFeed: Flow<Unit>? = null, openDevices: Flow<DevicesRequest>? = null, pairLink: MutableStateFlow<String?>? = null, qrScanner: QrScanner? = null, backgroundReach: BackgroundReach? = null) =
    CompositionLocalProvider(LocalQrScanner provides qrScanner, LocalBackgroundReach provides backgroundReach) { AppLanguage(library) {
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
        val chromeVariant = rememberPref(library, PrototypeChromePref).value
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
        val unreadUpdates by remember(library) { library.unreadUpdates() }.collectAsState(0)
        val activeDownloads = downloads.count { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
        // why: recomposes on every back-stack change, which the navigator hears about below
        nav.currentBackStackEntryAsState().value
        val navigator = rememberSaveable(nav, player, saver = listSaver(
            save = { listOf(it.lastDestination.name, it.settingsSection?.name, it.editedGroup) },
            restore = { Navigator(NavControllerStack(nav), player::expanded, Destination.valueOf(it[0] as String), (it[1] as String?)?.let(SettingsSection::valueOf), it[2] as Long?) },
        )) { Navigator(NavControllerStack(nav), player::expanded) }
        navigator.onStackChanged()
        val inSettings = navigator.inSettings
        var showHelp by remember { mutableStateOf(false) }
        var typing by remember { mutableStateOf(false) }
        val keymap = rememberPref(library, ShortcutsPref).value
        if (showHelp) ShortcutsDialog(keymap) { showHelp = false }

        if (openFeed != null) LaunchedEffect(openFeed) { openFeed.collect { navigator.showFeed() } }
        // why: the tray's device lines and Connect entry; the request carries a device id for the per-device page to come (#83), which Devices ignores for now
        var pairFromTray by remember { mutableStateOf(false) }
        if (openDevices != null) LaunchedEffect(openDevices) {
            openDevices.collect { requestedDevicePage.value = it.deviceId; navigator.openSettings(SettingsCategory.DEVICES); if (it.pair) pairFromTray = true }
        }
        if (pairFromTray) PairDialog(library) { pairFromTray = false }
        // why: held in the flow, not in composition, so a link that arrives while the app is locked waits for the unlock
        val scanned = pairLink?.collectAsState()?.value
        if (pairLink != null && scanned != null) {
            LaunchedEffect(scanned) { navigator.openSettings(SettingsCategory.DEVICES) }
            PairDialog(library, scanned) { pairLink.value = null }
        }
        CrashPrompt()

        // why: ADR 0015, one filter at the window root so images and the video drawn in Compose are corrected too
        BoxWithConstraints(
            Modifier.fillMaxSize().mouseNavigation(navigator).onFocusChanged { typing = it.hasFocus }.onPreviewKeyEvent { e ->
                // why: a focused field or an open player panel may be taking text, so only the Ctrl shortcuts act there; the player owns plain keys while it is expanded
                if (KeyRecording.active) return@onPreviewKeyEvent false
                val action = e.appShortcut(typing || player.expanded, keymap) ?: return@onPreviewKeyEvent false
                val go = { d: Destination -> player.expanded = false; navigator.select(d) }
                when (action) {
                    AppShortcut.OpenSettings -> { player.expanded = false; navigator.openSettings() }
                    AppShortcut.GoFeed -> go(Destination.Feed)
                    AppShortcut.GoLibrary -> go(Destination.Library)
                    AppShortcut.GoBrowse -> go(Destination.Browse)
                    AppShortcut.ToggleMiniPlayer -> if (player.expanded) player.expanded = false else if (nowPlaying != null) player.expanded = true
                    AppShortcut.ShowShortcuts -> showHelp = true
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
        ) {
            val layout = navLayout(uiLayout, desktop, maxWidth, maxHeight)
            val topNav = layout == NavLayout.TOP
            val rail = layout == NavLayout.RAIL
            // why: a bar across a tablet-wide window is mostly empty, so there the mini-player is the desktop's card (the top bar draws its own); an explicit mode picks it regardless of width
            val floatingPlayer = if (uiLayout == UiLayout.AUTO) !topNav && maxWidth >= Sizes.railWindow else rail
            navigator.layout = layout
            val wide = maxWidth >= Sizes.settingsTwoPane
            val shell = remember(navigator, layout, wide) { Shell(navigator, layout, wide) }
            LaunchedEffect(library) { library.startupNotices.collect { notices.show(it, navigator) } }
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
            LaunchedEffect(Unit) { if (reopenLanguageSettings) { reopenLanguageSettings = false; navigator.openSettings(SettingsCategory.LANGUAGE) } }
            val icon: @Composable (Destination) -> Unit = { d ->
                val navIcon: @Composable () -> Unit = { NavIcon(d.outlinedIcon, d.icon, navigator.highlighted(d), d.motion) }
                if (d == Destination.Library) LibraryIcon(navIcon, activeDownloads, unreadUpdates, queueFeedback)
                else navIcon()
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
                                val back = navigator::back
                                composable(Routes.FEED) {
                                    FeedScreen(
                                        library, onOpenSubscriptions = navigator::openSubscriptions,
                                        onSearchSources = { q -> search.submit(q); navigator.showSearch() },
                                    )
                                }
                                composable(Routes.SUBSCRIPTIONS) { SubscriptionsScreen(library, onManageGroups = navigator::openGroups, onBack = back) }
                                composable(Routes.GROUPS) { GroupsScreen(library, onEdit = navigator::editGroup, onBack = back) }
                                composable(Routes.GROUP_EDITOR) { GroupEditorScreen(library, navigator.editedGroup, onBack = back) }
                                composable(Routes.LIBRARY) { LibraryScreen(library, onPlay = player::open) }
                                composable(Routes.BROWSE) { BrowseScreen(library, search) }
                                composable<ChannelRoute> { entry -> ChannelScreen(library, entry.toRoute(), onBack = back, onOpenPlaylist = navigator::openPlaylist) }
                                composable<CreatorRoute> { entry -> CreatorScreen(library, entry.toRoute(), onBack = back) }
                                composable<RemotePlaylistRoute> { entry -> RemotePlaylistScreen(library, entry.toRoute(), onBack = back) }
                                composable(Routes.FAILED_SUBSCRIPTIONS) { FailedSubscriptionsScreen(library, onBack = back) }
                                composable(Routes.SETTINGS) { SettingsScreen(library, navigator.settingsSection, { navigator.settingsSection = it }, onBack = if (navigator.settingsHasBack) back else null) }
                            }
                        }
                        // why: the app's one snackbar sits above the mini-player and the bottom bar
                        ThemedSnackbarHost(notices.host, Modifier.align(Alignment.BottomCenter).padding(bottom = player.floatingLift))
                        if (floatingPlayer || topNav) FloatingPlayer(player, Modifier)
                    }
                    if (!topNav && !floatingPlayer && nowPlaying != null && !player.expanded) MiniPlayer(player)
                }
            }
            CompositionLocalProvider(LocalKeymap provides keymap, LocalPlayerUi provides player, LocalBranding provides BrandingContext(library, deArrow), LocalNotices provides notices, LocalQueueFeedback provides queueFeedback, LocalDesktop provides desktop, LocalTray provides tray, LocalShell provides shell, LocalWindowControls provides window, LocalLock provides lockUi, LocalChromeVariant provides chromeVariant) {
                if (topNav) TopNavShell(
                    Destination.entries.map { d -> NavEntry(stringResource(d.label), { icon(d) }, navigator.highlighted(d)) { navigator.select(d) } },
                    NavEntry(stringResource(Res.string.nav_settings), {}, inSettings, navigator::selectSettings),
                    library = library,
                    search = search,
                    onSearch = { q -> search.submit(q); navigator.showSearch() },
                    onHome = { navigator.select(Destination.Feed) },
                    content = content,
                ) else if (rail) {
                    val railNav: @Composable () -> Unit = {
                        WideNavigationRail(
                            Modifier.width(Sizes.rail).fillMaxHeight(),
                            colors = WideNavigationRailDefaults.colors(containerColor = if (chromeVariant == PrototypeVariant.B) MaterialTheme.colorScheme.surface else chrome),
                        ) {
                            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                                for (d in Destination.entries) WideNavigationRailItem(
                                    selected = navigator.highlighted(d),
                                    onClick = { navigator.select(d) },
                                    icon = { icon(d) },
                                    label = { Text(stringResource(d.label), maxLines = 1) },
                                    railExpanded = false,
                                )
                                WideNavigationRailItem(
                                    selected = inSettings,
                                    onClick = navigator::selectSettings,
                                    icon = { SettingsNavIcon(inSettings) },
                                    label = { Text(stringResource(Res.string.nav_settings), maxLines = 1) },
                                    railExpanded = false,
                                )
                            }
                        }
                    }
                    // why: with a rail nothing else keeps the mini-player and lists clear of the system navigation bar
                    val navInsets = Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
                    // TODO(#103): chrome prototype; OFF, A and B share today's layout, C and D rearrange it
                    when (chromeVariant) {
                        PrototypeVariant.C -> Row(Modifier.fillMaxSize()) {
                            railNav()
                            Column(Modifier.weight(1f)) {
                                WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                                content(Modifier.weight(1f).then(navInsets))
                            }
                        }
                        PrototypeVariant.D -> Column(Modifier.fillMaxSize()) {
                            WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                            Row(Modifier.weight(1f).background(chrome)) {
                                railNav()
                                Box(Modifier.weight(1f).padding(end = Spacing.sm, bottom = Spacing.sm).clip(MaterialTheme.shapes.large)) { content(Modifier.fillMaxSize().then(navInsets)) }
                            }
                        }
                        else -> Column(Modifier.fillMaxSize()) {
                            WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                            Row(Modifier.weight(1f)) {
                                railNav()
                                if (chromeVariant == PrototypeVariant.B) Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                                content(Modifier.weight(1f).then(navInsets))
                            }
                        }
                    }
                } else Column(Modifier.fillMaxSize()) {
                    WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                    content(Modifier.weight(1f))
                    ShortNavigationBar(containerColor = chrome) {
                        for (d in Destination.entries) ShortNavigationBarItem(
                            selected = navigator.highlighted(d),
                            onClick = { navigator.select(d) },
                            icon = { icon(d) },
                            label = { Text(stringResource(d.label), maxLines = 1) },
                        )
                        ShortNavigationBarItem(
                            selected = inSettings,
                            onClick = navigator::selectSettings,
                            icon = { SettingsNavIcon(inSettings) },
                            label = { Text(stringResource(Res.string.nav_settings), maxLines = 1) },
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
} }

/** The expanded player page. One fixed composition shape, so toggling fullscreen never recreates the video surface. */
@Composable
internal fun ExpandedPlayer(player: PlayerUi, titleBar: Boolean) {
    val fullscreen by player.platform.windowMode.fullscreen.collectAsState()
    // why: edge to edge, the status and navigation bars draw over the page (#98); fullscreen hides them and the video takes the whole screen
    val bars = if (fullscreen) WindowInsets(0) else WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Surface(Modifier.fillMaxSize()) {
        // why: an if/else around two PlayerScreen calls made fullscreen dispose the mpv view and create a new one; the new one stayed black
        Box(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
            PlayerScreen(player, onCollapse = { player.expanded = false }, titleBar = titleBar && !fullscreen)
        }
    }
}

/** The Library nav icon: bounces and shows "+1" for 1.5 s when something is queued, otherwise the active-downloads badge. */
@Composable
private fun LibraryIcon(icon: @Composable () -> Unit, activeDownloads: Int, unread: Int, feedback: QueueFeedback) {
    var plusOne by remember { mutableStateOf(false) }
    LaunchedEffect(feedback.plusOnes) {
        if (feedback.plusOnes > 0) { plusOne = true; delay(1500); plusOne = false }
    }
    Box(Modifier.queueBounce(feedback.navPulse)) {
        when {
            plusOne -> BadgedBox({ Badge { Text("+1") } }) { icon() }
            activeDownloads > 0 -> BadgedBox({ val downloads = stringResource(Res.string.a11y_media_downloads_active, activeDownloads); Badge(Modifier.semantics { contentDescription = downloads }) { Text("$activeDownloads") } }) { icon() }
            unread > 0 -> BadgedBox({ val label = pluralStringResource(Res.plurals.updates_unread, unread, unread); Badge(Modifier.semantics { contentDescription = label }) { Text(if (unread > 99) "99+" else "$unread") } }) { icon() }
            else -> icon()
        }
    }
}
