package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.Alignment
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

private enum class Destination(val route: String, val icon: ImageVector, val label: StringResource, val body: StringResource) {
    Feed("feed", Icons.Default.Home, Res.string.nav_feed, Res.string.placeholder_feed),
    Browse("browse", Icons.Default.Search, Res.string.nav_browse, Res.string.placeholder_browse),
    Library("library", Icons.Default.Favorite, Res.string.nav_library, Res.string.placeholder_library),
    Downloads("downloads", Icons.Default.KeyboardArrowDown, Res.string.nav_downloads, Res.string.placeholder_downloads),
    Settings("settings", Icons.Default.Settings, Res.string.nav_settings, Res.string.placeholder_settings),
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
                            selected = current == d.route,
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
                                for (d in Destination.entries) composable(d.route) {
                                    when (d) {
                                        Destination.Feed -> FeedScreen(library)
                                        Destination.Library -> LibraryScreen(library, onPlay = player::open)
                                        Destination.Settings -> SettingsScreen(library)
                                        else -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text(stringResource(d.body)) }
                                    }
                                }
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
