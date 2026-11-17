package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.MiniPlayer
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerScreen
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private enum class Destination(val route: String, val icon: ImageVector, val label: StringResource) {
    Feed("feed", Icons.Default.NewReleases, Res.string.nav_feed),
    Library("library", Icons.Default.VideoLibrary, Res.string.nav_library),
    History("history", Icons.Default.History, Res.string.nav_history),
    Browse("browse", Icons.Default.Explore, Res.string.nav_browse),
    More("more", Icons.Default.MoreHoriz, Res.string.nav_more),
}

internal object Routes {
    const val DOWNLOADS = "more/downloads"
    const val GROUPS = "more/groups"
    const val DATA = "more/data"
    const val SETTINGS = "more/settings"
    const val SETTINGS_PLAYBACK = "more/settings/playback"
    const val SETTINGS_DOWNLOADS = "more/settings/downloads"
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun App(library: Library, player: PlayerUi) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
        val nav = rememberNavController()
        val pip by player.platform.inPictureInPicture.collectAsState()
        if (pip) {
            player.platform.VideoSurface(Modifier.fillMaxSize())
            return@MaterialTheme
        }
        val nowPlaying by player.controller.nowPlaying.collectAsState()
        AutoBackupEffect(library)
        val current = nav.currentBackStackEntryAsState().value?.destination?.route
        CompositionLocalProvider(LocalPlayerUi provides player) {
            Box(Modifier.fillMaxSize()) {
                NavigationSuiteScaffold(
                    navigationSuiteItems = {
                        for (d in Destination.entries) item(
                            selected = current == d.route || current?.startsWith(d.route + "/") == true,
                            onClick = {
                                nav.navigate(d.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(d.icon, contentDescription = null) },
                            label = { Text(stringResource(d.label)) },
                        )
                    },
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Surface(Modifier.weight(1f)) {
                            NavHost(nav, startDestination = Destination.Feed.route) {
                                val back: () -> Unit = { nav.popBackStack() }
                                composable(Destination.Feed.route) { FeedScreen(library) }
                                composable(Destination.Library.route) { LibraryScreen(library) }
                                composable(Destination.History.route) { HistoryScreen(library, onPlay = player::open) }
                                composable(Destination.Browse.route) { BrowseScreen(library) }
                                composable(Destination.More.route) { MoreScreen(library, onOpen = { nav.navigate(it) }) }
                                composable(Routes.DOWNLOADS) { DownloadsScreen(library, onPlay = player::open, onBack = back) }
                                composable(Routes.GROUPS) { GroupsScreen(library, onBack = back) }
                                composable(Routes.DATA) { DataScreen(library, onBack = back) }
                                composable(Routes.SETTINGS) { SettingsScreen(onOpen = { nav.navigate(it) }, onBack = back) }
                                composable(Routes.SETTINGS_PLAYBACK) { PlaybackScreen(library, onBack = back) }
                                composable(Routes.SETTINGS_DOWNLOADS) { DownloadSettingsScreen(library, onBack = back) }
                            }
                        }
                        if (nowPlaying != null && !player.expanded) MiniPlayer(player)
                    }
                }
                if (player.expanded && nowPlaying != null) {
                    BackHandler(enabled = true) { player.expanded = false }
                    Surface(Modifier.fillMaxSize()) { PlayerScreen(player, onCollapse = { player.expanded = false }) }
                }
            }
        }
    }
}
