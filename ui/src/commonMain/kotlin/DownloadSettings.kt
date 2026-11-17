package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.download.DEFAULT_ARCHIVE_CAP_BYTES
import io.gitlab.marcosfariasdev.tyba.core.download.DOWNLOAD_LOCATION_SETTING
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.archiveCapBytes
import io.gitlab.marcosfariasdev.tyba.core.download.archiveEnabled
import io.gitlab.marcosfariasdev.tyba.core.download.archiveWifiOnly
import io.gitlab.marcosfariasdev.tyba.core.download.downloadQuality
import io.gitlab.marcosfariasdev.tyba.core.download.downloadQualityFollowsPlayback
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveCapBytes
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveEnabled
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveWifiOnly
import io.gitlab.marcosfariasdev.tyba.core.download.setDownloadQuality
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.player.DEFAULT_QUALITY
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val CAPS_GB = listOf(1, 2, 5, 10, 20, 50, 100)
private val QUALITY_HEIGHTS = listOf(2160, 1440, 1080, 720, 480, 360, 240, 144)

@Composable
fun DownloadSettings(library: Library) {
    val downloads = LocalPlayerUi.current.downloads
    val scope = rememberCoroutineScope()
    val archive by library.archiveEnabled().collectAsState(false)
    val cap by library.archiveCapBytes().collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)
    val wifi by library.archiveWifiOnly().collectAsState(true)
    val quality by library.downloadQuality().collectAsState(DEFAULT_QUALITY)
    val follows by library.downloadQualityFollowsPlayback().collectAsState(true)
    var capMenu by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf<DownloadLocation?>(null) }
    var pending by remember { mutableStateOf<DownloadLocation?>(null) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locSetting by library.db.settings().observe(DOWNLOAD_LOCATION_SETTING).collectAsState(null)
    LaunchedEffect(locSetting) { current = downloads.currentLocation() }
    val auto = stringResource(Res.string.dlset_auto)
    val follow = stringResource(Res.string.dlset_quality_follow)
    fun label(q: Quality) = if (q is Quality.Max) "${q.height}p" else auto

    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.dlset_title), style = MaterialTheme.typography.titleMedium)
        ListItem(
            headlineContent = { Text(stringResource(Res.string.dlset_archive)) },
            supportingContent = { Text(stringResource(Res.string.dlset_archive_hint)) },
            trailingContent = { Switch(archive, { scope.launch { library.setArchiveEnabled(it) } }) },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.dlset_cap)) },
            supportingContent = { Text(stringResource(Res.string.dlset_cap_hint)) },
            trailingContent = {
                TextButton(onClick = { capMenu = true }) { Text("${cap / 1_000_000_000} GB") }
                DropdownMenu(capMenu, { capMenu = false }) {
                    CAPS_GB.forEach { n ->
                        DropdownMenuItem(text = { Text("$n GB") }, onClick = { capMenu = false; scope.launch { library.setArchiveCapBytes(n * 1_000_000_000L) } })
                    }
                }
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.dlset_wifi)) },
            trailingContent = { Switch(wifi, { scope.launch { library.setArchiveWifiOnly(it) } }) },
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.dlset_quality)) },
            supportingContent = { Text(stringResource(Res.string.dlset_quality_hint)) },
            trailingContent = {
                TextButton(onClick = { qualityMenu = true }) { Text(if (follows) follow else label(quality)) }
                DropdownMenu(qualityMenu, { qualityMenu = false }) {
                    DropdownMenuItem(text = { Text(follow) }, onClick = { qualityMenu = false; scope.launch { library.setDownloadQuality(null) } })
                    (listOf(Quality.Auto) + QUALITY_HEIGHTS.map { Quality.Max(it) }).forEach { q ->
                        DropdownMenuItem(text = { Text(label(q)) }, onClick = { qualityMenu = false; scope.launch { library.setDownloadQuality(q) } })
                    }
                }
            },
        )
        ListItem(headlineContent = { Text(stringResource(Res.string.dlset_location)) })
        downloads.locations().forEachIndexed { i, loc ->
            ListItem(
                leadingContent = { RadioButton(loc.path == current?.path, { pending = loc }, enabled = !moving) },
                headlineContent = { Text(if (i == 0) stringResource(Res.string.dlset_location_default) else loc.label ?: loc.path) },
                supportingContent = { Text(loc.path) },
            )
        }
        if (moving) ListItem(
            leadingContent = { CircularProgressIndicator() },
            headlineContent = { Text(stringResource(Res.string.dlset_moving)) },
        )
        error?.let { ListItem(headlineContent = { Text(stringResource(Res.string.dlset_move_failed, it)) }) }
    }

    pending?.let { loc ->
        if (loc.path == current?.path) pending = null else AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(Res.string.dlset_move_title)) },
            text = { Text(stringResource(Res.string.dlset_move_body, loc.path)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    moving = true
                    error = null
                    // library scope: the move survives leaving Settings
                    library.scope.launch { error = runCatching { downloads.moveTo(loc) }.exceptionOrNull()?.message; moving = false }
                }) { Text(stringResource(Res.string.dlset_move_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(Res.string.dlset_cancel)) } },
        )
    }
}
