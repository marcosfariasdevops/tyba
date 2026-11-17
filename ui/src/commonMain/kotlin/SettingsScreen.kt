package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.HistoryToggleOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.historyPaused
import io.gitlab.marcosfariasdev.tyba.core.library.setHistoryPaused
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun MoreScreen(library: Library, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val paused by library.historyPaused().collectAsState(false)
    val downloads = LocalPlayerUi.current.downloads
    val rows by remember { downloads.downloads() }.collectAsState(emptyList())
    val active = rows.count { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
    val togglePause = { scope.launch { library.setHistoryPaused(!paused) }; Unit }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF8B7BFF), Color(0xFF5B3FD9)))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.PlayArrow, null, Modifier.size(40.dp), tint = Color.White) }
            Text(stringResource(Res.string.app_name), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(Res.string.more_tagline), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        MenuRow(
            Icons.Default.HistoryToggleOff,
            stringResource(Res.string.history_pause),
            stringResource(Res.string.more_pause_history_hint),
            trailing = { Switch(paused, { togglePause() }) },
            onClick = togglePause,
        )
        HorizontalDivider()
        MenuRow(
            Icons.Default.Download,
            stringResource(Res.string.more_downloads),
            if (active > 0) stringResource(Res.string.more_downloads_active, active) else stringResource(Res.string.more_downloads_hint),
        ) { onOpen(Routes.DOWNLOADS) }
        MenuRow(Icons.AutoMirrored.Filled.Label, stringResource(Res.string.more_groups), stringResource(Res.string.more_groups_hint)) { onOpen(Routes.GROUPS) }
        MenuRow(Icons.Default.Storage, stringResource(Res.string.more_data), stringResource(Res.string.more_data_hint)) { onOpen(Routes.DATA) }
        HorizontalDivider()
        MenuRow(Icons.Default.Settings, stringResource(Res.string.more_settings)) { onOpen(Routes.SETTINGS) }
    }
}

@Composable
fun SettingsScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    SubScreen(stringResource(Res.string.nav_settings), onBack) {
        Column {
            MenuRow(Icons.Default.PlayCircle, stringResource(Res.string.playback_title), stringResource(Res.string.settings_playback_hint)) { onOpen(Routes.SETTINGS_PLAYBACK) }
            MenuRow(Icons.Default.Download, stringResource(Res.string.dlset_title), stringResource(Res.string.settings_downloads_hint)) { onOpen(Routes.SETTINGS_DOWNLOADS) }
            MenuRow(Icons.Default.Extension, stringResource(Res.string.ext_repos_title), stringResource(Res.string.settings_ext_repos_hint)) { onOpen(Routes.SETTINGS_EXTENSIONS) }
        }
    }
}

@Composable
internal fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        AppBar(title, onBack)
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun PlaybackScreen(library: Library, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.playback_title), onBack) { SettingsPage { PlaybackSettings(library) } }

@Composable
fun DownloadSettingsScreen(library: Library, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.dlset_title), onBack) { SettingsPage { DownloadSettings(library) } }

@Composable
fun DataScreen(library: Library, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.more_data), onBack) { SettingsPage { DataSettings(library) } }

@Composable
fun GroupsScreen(library: Library, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.more_groups), onBack) { GroupsPane(library) }

@Composable
fun DownloadsScreen(library: Library, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.more_downloads), onBack) { DownloadsPane(library, onPlay) }

@Composable
fun ExtensionReposScreen(library: Library, onBack: () -> Unit) =
    SubScreen(stringResource(Res.string.ext_repos_title), onBack) { SettingsPage { ExtensionRepoSettings(library) } }
