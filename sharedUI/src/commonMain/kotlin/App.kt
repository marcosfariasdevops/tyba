package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.reduced
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sfwModeOffered
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseHomePage
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseResultsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSceneStrategy
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.browsePage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DataSaverImageLoader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FailedSubscriptionsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FeedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FloatingPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FloatingVoicePanel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintLayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyRecording
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalBranding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalFloatingLift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalHints
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalKeymap
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalMetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQueueFeedback
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalRetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSystemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTitleLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTray
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalVoiceTyping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalWindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NoticesHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QueueFeedback
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RetryPolicy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscriptionsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tab
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TabMemories
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramAccountRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramChannelsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrackerKeyRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationHistoryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TunnelInfoRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowTitleBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.badgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.filmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.isRail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.listDetailTwoPane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navExit
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navigationSuiteType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.queueBounce
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberNavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberShownEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reopenLanguageSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.core.screenName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemColorCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.systemReducedMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.themeColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.unavailableWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wholeAppActive
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.requestedDevicePage
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.film.FilmScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockUi
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.OsAuth
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.NotificationRationale
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.NotificationRationaleViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.Rationale
import io.gitlab.marcosfariasdev.tyba.sharedui.notify.rationale
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunFlow
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.FirstRunViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.OnDeviceViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.SourceApprovals
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.SourcesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.onboarding.firstRunSteps
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalSubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedui.player.MiniPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PipOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderAudio
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_media_downloads_active
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.handoff_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.handoff_playing_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.CrashPrompt
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.HistoryLinks
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.KindOfTextScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TrackerKeyScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TranslationHistoryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TunnelInfoScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.translationHistoryParameters
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.NavIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.NavMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.ShortcutsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.SystemBars
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.appShortcut
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.mouseNavigation
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.systemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.JointMediaScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.MediaViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramChannelsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.TelegramScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.AddTorrentDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.LocalSystemChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SystemChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchNavigation
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchTogetherUi
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchTogetherViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.rememberWatchControls
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    Destination.Feed -> CoreRes.string.nav_feed
    Destination.Library -> Res.string.nav_library
    Destination.Browse -> Res.string.nav_browse
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
// why: pairLink is the inbox the platform code pushes a scanned or opened link into; App collects it and clears it once shown
@Suppress("MutableParams")
fun App(modifier: Modifier = Modifier, desktop: DesktopUi? = null, lock: AppLock? = null, osAuth: OsAuth? = null, pairLink: MutableStateFlow<PairRequest?>? = null, qrScanner: QrScanner? = null, backgroundReach: BackgroundReach? = null, watchLink: MutableStateFlow<String?>? = null, watchEnd: MutableStateFlow<ActiveWatch.Hosting?>? = null, systemChecks: SystemChecks? = null, torrentRequest: MutableStateFlow<TorrentRequest?>? = null) {
    // why: ADR 0002, the entry points start Koin and App is the destination that takes the graph from it; the screens below get it as parameters
    val player = koinInject<PlayerUi>()
    val prefs = koinInject<PrefStore>()
    val startup = koinInject<AppStartup>()
    val network = koinInject<NetworkPolicy>()
    val appNetwork = koinInject<AppNetwork>()
    val extensions = koinInject<ExtensionRepository>()
    val lockSecrets = koinInject<LockSecrets>()
    val telegram = koinInject<Telegram>()
    val clock = koinInject<() -> Long>(Clock)
    val cacheDir = koinInject<Path>(CacheDir)
    val background = koinInject<CoroutineScope>(BackgroundScope)
    val shell = koinViewModel<AppViewModel>()
    val io = koinInject<CoroutineDispatcher>(IoDispatcher)
    val books = koinInject<LocalBookRepository>()
    val titleLanguages = koinInject<TitleLanguagesUseCase>()
    val translator = koinInject<MetadataTranslator>()
    val voice = koinInject<VoiceTyping>()
    val dictates by remember(voice) { voice.offered }.collectAsStateWithLifecycle(false)
    val translates by translator.available.collectAsStateWithLifecycle(false)
    val hasBookCopy: suspend (String) -> Boolean = remember(books, io) { { id -> withContext(io) { books.hasCopy(id) } } }
    val language by shell.language.collectAsStateWithLifecycle()
    val manifests by shell.manifests.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalQrScanner provides qrScanner, LocalBackgroundReach provides backgroundReach, LocalSystemChecks provides systemChecks) {
        AppLanguage(language, manifests) {
            DataSaverImageLoader(network, cacheDir, background, player.downloads, appNetwork, extensions, telegram)
            val shellState by shell.uiState.collectAsStateWithLifecycle()
            val look = shellState.look
            val wholeApp = wholeAppActive(look.correctionScope, systemColorCorrection(io))
            val uiLayout = look.layout
            val system = systemTheme()
            val colors = themeColors(look.palette, look.mode, system)
            TybaTheme(Accessibility(look.highContrast, look.animations.reduced(systemReducedMotion(io)), look.correction, look.correctionIntensity, wholeApp), colors, look.coverColours) {
                // why: the viewer of a channel's media is black in every theme
                SystemBars(MaterialTheme.colorScheme.background.luminance() < 0.5f || (player.viewing != null && !player.expanded))
                val navState = rememberNavState()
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
                    val (words, about) = unavailableWords(item.unavailable.orEmpty())
                    notices.show(getString(words, about))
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
                    navState,
                    overlays,
                    saver = listSaver(
                        save = { listOf(it.lastDestination.name, it.settingsSection?.name) },
                        restore = { Navigator(navState, overlays, Destination.valueOf(it[0] as String), it[1]?.let(SettingsSection::of)) },
                    ),
                ) { Navigator(navState, overlays) }
                val hintsSeen = rememberPref(prefs, HintsSeenPref)
                val hints = remember { HintHost(hintsSeen) }
                val intro = koinViewModel<FirstRunViewModel>()
                val sources = koinViewModel<SourcesViewModel>()
                val introOpen by intro.open.collectAsStateWithLifecycle()
                val introReopened by intro.reopened.collectAsStateWithLifecycle()
                val introStep by intro.step.collectAsStateWithLifecycle()
                // why: the introduction stands in place of the pages, so one that opens meanwhile (an added torrent, the tray, a notice) takes its place instead of opening unseen
                // why: above the lock, since a request that waited for the unlock moves the pages before the introduction is back
                LaunchedEffect(introOpen) {
                    if (!introOpen) return@LaunchedEffect
                    snapshotFlow { navState.moves }.drop(1).first()
                    intro.putAway()
                }
                // why: ADR 0012, a tray request or a notice that arrives while locked waits for the unlock instead of being dropped
                var pairFromTray by remember { mutableStateOf(false) }
                val untilShown: suspend () -> Unit = { lock?.state?.first { it == LockState.OPEN } }
                desktop?.openFeed?.let { openFeed ->
                    LaunchedEffect(openFeed, lock) {
                        openFeed.collect {
                            untilShown()
                            navigator.showFeed()
                        }
                    }
                }
                // why: the tray's device lines and Connect entry; the section, not the category alone, so a page left open there (Backup) gives way to the paired devices, whose page opens the device asked for
                desktop?.openDevices?.let { openDevices ->
                    LaunchedEffect(openDevices, lock) {
                        openDevices.collect {
                            untilShown()
                            requestedDevicePage.value = it.deviceId
                            navigator.openSettings(SettingsSection.PAIRED_DEVICES)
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
                val pip by player.platform.windowMode.inPictureInPicture.collectAsStateWithLifecycle()
                if (pip) {
                    if (desktop != null) PipOverlay(player, desktop.window) else player.platform.VideoSurface(Modifier.fillMaxSize())
                    return@TybaTheme
                }
                val lockUi = remember(lock, osAuth) { lock?.let { LockUi(it, osAuth) } }
                val lockState = lock?.state?.collectAsStateWithLifecycle()?.value ?: LockState.OPEN
                // why: ADR 0012, the UI leaves composition while locked (dialogs and popups too); nav lives above, so unlocking returns to the same screen
                if (lockUi != null && lockState != LockState.OPEN) {
                    CompositionLocalProvider(LocalWindowControls provides desktop?.window) {
                        if (lockState == LockState.LOCKED) LockScreen(lockSecrets, clock, lockUi) else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                    }
                    return@TybaTheme
                }
                LaunchedEffect(watchLink) {
                    watchLink?.filterNotNull()?.collect { request ->
                        watchUi.presentLink(request)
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
                val watchSession by watchUi.watch.session.collectAsStateWithLifecycle()
                val together = rememberWatchControls(watchUi)
                val nowPlaying by player.controller.nowPlaying.collectAsStateWithLifecycle()
                val playingNow by remember(player) { player.playingNow() }.collectAsStateWithLifecycle(PlayingNow())
                val activeDownloads by remember(player) { player.downloads.activeCount() }.collectAsStateWithLifecycle(0)
                val deArrow = shellState.deArrow
                val inboxPending = shellState.inboxPending
                DisposableEffect(player, navigator) {
                    player.showSeries = { navigator.openSeries(SeriesRoute(it.source, it.seriesId, it.title, it.poster)) }
                    player.showFilm = { navigator.openFilm(it.filmRoute()) }
                    onDispose {
                        player.showSeries = {}
                        player.showFilm = {}
                    }
                }
                // why: the route's name only, with no ids or titles, so a pasted memory report says where the user was and nothing about what they watched
                val screen = screenName(navState.top)
                DisposableEffect(screen) {
                    Diagnostics.mark("screen $screen")
                    onDispose {}
                }
                val inSettings = navigator.inSettings
                var showHelp by remember { mutableStateOf(false) }
                var typing by remember { mutableStateOf(false) }
                val keymap = shellState.keymap
                val gate by shell.gate.collectAsStateWithLifecycle()
                if (showHelp) ShortcutsDialog(keymap) { showHelp = false }

                if (pairFromTray) {
                    val pairing by pairingUi.uiState.collectAsStateWithLifecycle()
                    PairDialog(pairing, pairingUi.events) { pairFromTray = false }
                }
                // why: held in the flow, not in composition, so a link that arrives while the app is locked waits for the unlock
                // why: ADR 0012, the confirmation of an opened link therefore also appears only after the unlock
                val request = pairLink?.collectAsStateWithLifecycle()?.value
                if (pairLink != null && request != null) {
                    DisposableEffect(request) {
                        // why: the dialog alone answers the link, so a new device that is being paired keeps its introduction
                        if (!introOpen) navigator.openSettings(SettingsSection.PAIRED_DEVICES)
                        onDispose {}
                    }
                    val pairing by pairingUi.uiState.collectAsStateWithLifecycle()
                    PairDialog(pairing, pairingUi.events, request) { pairLink.value = null }
                }
                // why: docs/torrents.md, a link or a file from another app only fills in the dialog, after the unlock; adding it is the user's own tap
                val sentTorrent = torrentRequest?.collectAsStateWithLifecycle()?.value
                val searchedLink = search.field.torrentLink
                val openedTorrent = sentTorrent ?: remember(searchedLink) { searchedLink?.let(TorrentRequest::Link) }
                if (openedTorrent != null) {
                    val torrents: TorrentsViewModel = koinViewModel()
                    val torrentsState by torrents.uiState.collectAsStateWithLifecycle()
                    AddTorrentDialog(torrentsState, torrents.events, openedTorrent, onAdded = { id, title -> navigator.openSeries(SeriesRoute(TORRENT_SOURCE, id, title)) }) {
                        if (sentTorrent == null) search.field.torrentLink = null else torrentRequest.compareAndSet(sentTorrent, null)
                    }
                }
                // why: its exporter reports through Notices, which the content below provides only further down
                CompositionLocalProvider(LocalNotices provides notices) { CrashPrompt(io) }

                // why: ADR 0013, one filter at the window root so images and the video drawn in Compose are corrected too
                Box(
                    modifier.fillMaxSize().mouseNavigation(navigator, forward = !introOpen).onFocusChanged { typing = it.hasFocus }.onPreviewKeyEvent { e ->
                        // why: a focused field or an open player panel may be taking text, so only the Ctrl shortcuts act there; the player owns plain keys while it is expanded
                        // why: the introduction stands in place of the pages, so a shortcut would move what nobody sees
                        if (KeyRecording.active || introOpen) return@onPreviewKeyEvent false
                        // why: with no header, Ctrl+K is Browse's field: it opens Browse and focuses the field, even from another field
                        if (e.type == KeyEventType.KeyDown && e.key == Key.K && (e.isCtrlPressed || e.isMetaPressed)) {
                            overlays.closeAll()
                            navigator.showSearch()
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
                                player.expand()
                            }

                            AppShortcut.ShowShortcuts -> showHelp = true

                            AppShortcut.ToggleSfw -> if (sfwModeOffered(gate.max)) shell.setSfwMode(!gate.sfwMode)

                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                ) {
                    // why: a media screen covers the page without closing it, and nothing there would show that a field under it listens
                    SideEffect(overlays.open) { voice.stop() }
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
                            navigator.openSettings(SettingsSection.ACCESSIBILITY)
                        }
                        onDispose {}
                    }
                    val icon: @Composable (Destination) -> Unit = { d ->
                        val navIcon: @Composable () -> Unit = { NavIcon(d.outlinedIcon, d.icon, navigator.highlighted(d), d.motion) }
                        when (d) {
                            Destination.Feed -> FeedIcon(navIcon, inboxPending)
                            Destination.Library -> LibraryIcon(navIcon, activeDownloads, queueFeedback)
                            else -> navIcon()
                        }
                    }
                    val back = navigator::back
                    // why: held here, so another page can lead to one setting as a search hit does
                    val settingFocus = remember { SettingFocus() }
                    val view: (MediaViewing) -> Unit = { player.viewing = it }
                    val pages = entryProvider<NavKey> {
                        entry<FeedRoute> {
                            Tab(tabs, FeedRoute) {
                                FeedScreen(
                                    onPlay = player::open,
                                    onOpen = player::openCard,
                                    onOpenSubscriptions = navigator::openSubscriptions,
                                    onSearchSources = { q ->
                                        search.field.submit(q, BrowsePlace.Home)
                                        navigator.showSearch()
                                    },
                                )
                            }
                        }
                        entry<SubscriptionsRoute> { SubscriptionsScreen(onManageGroups = { navigator.openGroups() }, onBack = back) }
                        entry<GroupsRoute> { GroupsScreen(onBack = back, focus = navigator.groupsFocus, onFocusConsumed = { navigator.groupsFocus = null }) }
                        entry<LibraryRoute> { Tab(tabs, LibraryRoute) { LibraryScreen(onPlay = player::open, onPlayFrom = player::open, onShowPlayer = { player.expanded = true }) } }
                        entry<BrowseRoute>(metadata = BrowseHomePage) { Tab(tabs, BrowseRoute) { BrowseScreen(search, onView = view, onPlay = player::openCard) } }
                        entry<ChannelRoute> { route -> ChannelScreen(route, onPlay = player::openCard, onView = view, onBack = back, onOpenPlaylist = navigator::openPlaylist) }
                        entry<SeriesRoute> { route -> SeriesScreen(route, onPlay = player::open, onBack = back, onPlayFrom = player::open) }
                        entry<FilmRoute> { route -> FilmScreen(route, onPlay = player::open, onOpen = player::openCard, onBack = back) }
                        entry<MediaLinkRoute> { route -> MediaLinkScreen(route, onPlay = player::openCard, onBack = back) }
                        entry<RemotePlaylistRoute> { route -> RemotePlaylistScreen(route, onPlay = player::open, onBack = back) }
                        entry<TagRoute> { route -> TagScreen(route, onPlay = player::openCard, onBack = back) }
                        entry<BrowseSourceRoute>(metadata = { browsePage(it.source) }) { route -> BrowseSourceScreen(search, route, onPlay = player::openCard, onBack = back) }
                        entry<BrowseSectionRoute>(metadata = { browsePage(it.source) }) { route -> BrowseSectionScreen(search, route, onPlay = player::openCard, onBack = back) }
                        entry<JointMediaRoute> { route -> JointMediaScreen(route, onPlay = player::openCard, onView = view, onBack = back) }
                        entry<BrowseResultsRoute>(metadata = { browsePage(it.source) }) { route -> BrowseResultsScreen(search, route, onPlay = player::openCard, onBack = back) }
                        entry<FailedSubscriptionsRoute> { FailedSubscriptionsScreen(onBack = back) }
                        entry<TunnelInfoRoute> { TunnelInfoScreen(onBack = back) }
                        entry<TelegramAccountRoute> { TelegramScreen(onBack = back, onChooseChannels = navigator::openTelegramChannels) }
                        entry<TelegramChannelsRoute> { TelegramChannelsScreen(onBack = back) }
                        entry<TrackerKeyRoute> { route -> TrackerKeyScreen(route.service, onBack = back) }
                        entry<TranslationHistoryRoute> { route ->
                            val links = HistoryLinks(onOpen = player::openCard) { setting ->
                                settingFocus.seek(setting)
                                navigator.openSettings(setting.section)
                            }
                            TranslationHistoryScreen(koinViewModel(parameters = translationHistoryParameters(route)), onBack = back, links = links)
                        }
                        entry<SettingsRoute> { Tab(tabs, SettingsRoute) { SettingsScreen(navigator.settingsSection, { navigator.settingsSection = it }, onBack = null, slots = rememberSettingsSlots(lockUi, intro::reopen) { watchUi.setEnteringLink(true) }, focus = settingFocus) } }
                    }
                    // why: the entries' saved state lives with them here, outside the frame the rail and the bar swap
                    val shownEntries = rememberShownEntries(navState, pages)
                    val browseScene = remember(search, adaptive, reduce) { BrowseSceneStrategy(listDetailTwoPane(adaptive), search, reduce) }
                    val content: @Composable () -> Unit = {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f)) {
                                Surface(Modifier.fillMaxSize()) {
                                    // why: the app owns its back stacks (docs/ui.md); NavDisplay shows them and hands system back, predictive back included, to the navigator
                                    NavDisplay(
                                        entries = shownEntries,
                                        onBack = back,
                                        sceneStrategies = listOf(browseScene),
                                        transitionSpec = { navEnter(reduce) togetherWith navExit(reduce) },
                                        popTransitionSpec = { navEnter(reduce) togetherWith navExit(reduce) },
                                        predictivePopTransitionSpec = { navEnter(reduce) togetherWith navExit(reduce) },
                                    )
                                }
                                // why: the app's one snackbar sits above the mini-player and the bottom bar; while an overlay is open it is drawn above it instead (the player draws its own copy)
                                if (!overlays.anyOpen) {
                                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = player.floatingLift), horizontalAlignment = Alignment.CenterHorizontally) {
                                        FloatingVoicePanel()
                                        NoticesHost(notices.host)
                                    }
                                }
                                if (floatingPlayer) FloatingPlayer(player, shellState.miniPlayerAnchor, shell::moveMiniPlayer, Modifier)
                            }
                            if (!floatingPlayer && nowPlaying?.clip == false && !overlays.anyOpen) MiniPlayer(player)
                        }
                    }
                    val branding = remember(shell, deArrow) { shell.branding(deArrow) }
                    val retry = remember(network) { RetryPolicy { s -> network.networkImagesBlocked().first() || (s != null && network.sparesImages(s)) } }
                    CompositionLocalProvider(LocalKeymap provides keymap, LocalSystemTheme provides system, LocalContentGate provides gate, LocalSfwSwitch provides SfwSwitch(SfwToggle(sfwModeOffered(gate.max), gate.sfwMode), shell::setSfwMode), LocalFloatingLift provides player.floatingLift, LocalBranding provides branding, LocalRetryPolicy provides retry, LocalNotices provides notices, LocalQueueFeedback provides queueFeedback, LocalDesktop provides (desktop != null), LocalTray provides (desktop?.tray == true), LocalDesktopNotifications provides (desktop?.notifications ?: DesktopNotifications.SERVICE), LocalShell provides shellLayout, LocalGridMargin provides adaptive.windowMargin, LocalCompactWindow provides !adaptive.atLeastMedium, LocalWindowControls provides desktop?.window, LocalTitleLanguages provides titleLanguages, LocalMetadataTranslator provides translator.takeIf { translates }, LocalVoiceTyping provides voice.takeIf { dictates }, LocalPlayingNow provides playingNow, LocalHints provides hints, LocalSubtitleTranslator provides { onDismiss -> KindOfTextScreen(TranslatedField.SUBTITLE, onDismiss) }) {
                        val label: @Composable (String) -> Unit = { Text(it, maxLines = 1) }
                        // why: in place of the pages rather than over them, so neither the keyboard nor a screen reader reaches what it covers; their saved state is held above
                        if (introOpen) {
                            val onDevice by koinViewModel<OnDeviceViewModel>().offered.collectAsStateWithLifecycle()
                            val steps = remember(onDevice) { firstRunSteps(onDevice) }
                            FirstRunFlow(FirstRunEvents(onLeave = { intro.leave(navigator::select) }, onImported = intro::imported, onClose = if (introReopened) intro::close else null, onStep = intro::turned), step = introStep, steps = steps)
                        } else {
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
                                        label = { label(stringResource(CoreRes.string.nav_settings)) },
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
                                // why: docs/ui.md, with a rail the desktop window buttons sit in the chrome above the card, without a title bar
                                ShellFrame(rail, header = {
                                    when {
                                        !rail -> WindowTitleBar(onHome = { navigator.select(Destination.Feed) })
                                        desktop?.window != null -> WindowButtonStrip()
                                        else -> Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)).height(Spacing.sm))
                                    }
                                }, content = content)
                            }
                        }
                        SourceApprovals(sources)
                        val rationales = if (backgroundReach != null) koinViewModel<NotificationRationaleViewModel>() else null
                        val need = rationales?.need?.collectAsStateWithLifecycle()?.value
                        val unlocked = lock == null || lock.state.collectAsStateWithLifecycle().value == LockState.OPEN
                        val missing = backgroundReach?.needsNotificationPermission == true
                        if (need != null && !missing) SideEffect { rationales.unneeded() }
                        // why: never over the introduction or the lock; it waits for them
                        val asking = need?.takeIf { missing && !introOpen && unlocked }
                        if (asking != null && backgroundReach != null) NotificationAsk(asking.rationale, backgroundReach, { request, refused -> rationales.answer(asking, request, refused) }, navigator)
                        // why: a hint is a popup, which would draw over whatever covers its control
                        val layer = when {
                            asking != null || player.expanded || player.viewing != null -> HintLayer.OTHER
                            player.reading != null || player.readingBook != null -> HintLayer.READER
                            else -> HintLayer.PAGES
                        }
                        SideEffect { hints.layer = layer }
                        // why: docs/reader.md, a comic chapter reads over the whole app, as the expanded player plays over it
                        ReaderScreen(player, together)
                        // why: docs/reader.md, a book reads over the whole app like a comic
                        BookReaderScreen(player, together)
                        ReaderAudio(player)
                        // why: docs/ui.md, the pictures and videos of a channel one after the other, over the page they were opened from
                        MediaViewer(player)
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
                        WatchTogetherUi(watchUi, watchSession, nowPlaying)
                    }
                }
            }
        }
    }
}

/** [rationale], then the system's question on Allow; a refusal, either way, says the action goes on and where to allow it later. */
@Composable
private fun NotificationAsk(rationale: Rationale, reach: BackgroundReach, onAnswer: (request: suspend () -> Boolean, refused: suspend () -> Unit) -> Unit, navigator: Navigator) {
    val notices = LocalNotices.current
    val refused: suspend () -> Unit = {
        notices.show(getString(rationale.refused), getString(CoreRes.string.nav_settings)) { navigator.openSettings(SettingsSection.NOTIFICATIONS) }
    }
    NotificationRationale(rationale, onAllow = { onAnswer(reach::requestNotifications, refused) }, onLater = { onAnswer({ false }, refused) })
}

/** The expanded player page, with Watch together's [together] from App. One fixed composition shape, so toggling fullscreen never recreates the video surface. */
@Composable
internal fun ExpandedPlayer(player: PlayerUi, titleBar: Boolean, together: WatchControls) {
    val fullscreen by player.platform.windowMode.fullscreen.collectAsStateWithLifecycle()
    // why: edge to edge, the status and navigation bars draw over the page (#98); fullscreen hides them and the video takes the whole screen
    val bars = if (fullscreen) WindowInsets(0) else WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Surface(Modifier.fillMaxSize()) {
        // why: an if/else around two PlayerScreen calls made fullscreen dispose the mpv view and create a new one; the new one stayed black
        Box(Modifier.fillMaxSize().windowInsetsPadding(bars)) {
            PlayerScreen(player, onCollapse = { player.expanded = false }, titleBar = titleBar && !fullscreen, together = together)
        }
    }
}

/** The Feed nav icon with the number of [pending] Inbox groups, which its label explains to a screen reader; none at zero. */
@Composable
// why: the icon is a stateless vector; one badge variant is alive at a time
@Suppress("ContentSlotReused")
private fun FeedIcon(icon: @Composable () -> Unit, pending: Int) {
    if (pending == 0) return icon()
    BadgedBox({
        val label = pluralStringResource(Res.plurals.feed_inbox_badge, pending, pending)
        Badge(Modifier.semantics { contentDescription = label }) { Text(badgeText(pending)) }
    }) { icon() }
}

/** The Library nav icon: bounces and shows "+1" for 1.5 s when something is queued, otherwise the active-downloads badge. */
@Composable
// why: the icon is a stateless vector; one badge variant is alive at a time
@Suppress("ContentSlotReused")
private fun LibraryIcon(icon: @Composable () -> Unit, activeDownloads: Int, feedback: QueueFeedback) {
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

            else -> icon()
        }
    }
}

/**
 * The frame around the pages: [header], then [content]; with [rail], [content] is a rounded card on the chrome (docs/ui.md).
 * [content] keeps one slot for the rail and the bar, so a window crossing the breakpoint keeps every page's saved state.
 */
@Composable
internal fun ShellFrame(rail: Boolean, header: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxSize()) {
        header()
        val card = if (rail) Modifier.padding(end = Spacing.sm, bottom = Spacing.sm).clip(MaterialTheme.shapes.large) else Modifier
        // why: with a rail nothing else keeps the mini-player and lists clear of the system navigation bar
        val navInsets = if (rail) Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.End)) else Modifier
        Box(Modifier.weight(1f).then(card).then(navInsets)) { content() }
    }
}
