package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocationPref
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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

@Composable
internal fun DownloadSettings(library: Library, shown: SettingsSection?) {
    val downloads = LocalPlayerUi.current.downloads
    val scope = rememberCoroutineScope()
    val archive by remember { library.archiveEnabled() }.collectAsState(false)
    val cap by remember { library.archiveCapBytes() }.collectAsState(DEFAULT_ARCHIVE_CAP_BYTES)
    val wifi by remember { library.archiveWifiOnly() }.collectAsState(true)
    val quality by remember { library.downloadQuality() }.collectAsState(DEFAULT_QUALITY)
    val follows by remember { library.downloadQualityFollowsPlayback() }.collectAsState(true)
    var current by remember { mutableStateOf<DownloadLocation?>(null) }
    var pending by remember { mutableStateOf<DownloadLocation?>(null) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locSetting = rememberPref(library, DownloadLocationPref).value
    LaunchedEffect(locSetting) { current = downloads.currentLocation() }

    Section(SettingsSection.ARCHIVE, shown) {
        SwitchRow(stringResource(Res.string.dlset_archive), stringResource(Res.string.dlset_archive_hint), archive) { scope.launch { library.setArchiveEnabled(it) } }
        ChoiceRow(
            stringResource(Res.string.dlset_cap), stringResource(Res.string.dlset_cap_hint),
            CAPS_GB.map { it * 1_000_000_000L to stringResource(Res.string.dlset_cap_value, it) }, cap, enabled = archive,
        ) { scope.launch { library.setArchiveCapBytes(it) } }
        SwitchRow(stringResource(Res.string.dlset_wifi), checked = wifi, enabled = archive) { scope.launch { library.setArchiveWifiOnly(it) } }
    }

    Section(SettingsSection.MANUAL, shown) {
        ChoiceRow(
            stringResource(Res.string.dlset_quality), stringResource(Res.string.dlset_quality_hint),
            listOf<Pair<Quality?, String>>(null to stringResource(Res.string.dlset_quality_follow)) + qualityOptions(), if (follows) null else quality,
        ) { scope.launch { library.setDownloadQuality(it) } }
    }

    Section(SettingsSection.LOCATION, shown) {
        downloads.locations().forEachIndexed { i, loc ->
            SettingRow(
                if (i == 0) stringResource(Res.string.dlset_location_default) else loc.label ?: loc.path, loc.path.takeIf { i == 0 || loc.label != null },
                Modifier.selectable(loc.path == current?.path, !moving, role = Role.RadioButton) { pending = loc }, enabled = !moving,
                leading = { RadioButton(loc.path == current?.path, null, enabled = !moving) },
            )
        }
        if (moving) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            SettingNote(stringResource(Res.string.dlset_moving))
        }
        error?.let { SettingNote(stringResource(Res.string.dlset_move_failed, it), MaterialTheme.colorScheme.error) }
    }

    pending?.let { loc ->
        if (loc.path == current?.path) pending = null else ConfirmDialog(
            title = stringResource(Res.string.dlset_move_title),
            text = stringResource(Res.string.dlset_move_body, loc.path),
            confirmLabel = stringResource(Res.string.dlset_move_confirm),
            onConfirm = {
                moving = true
                error = null
                // why: the library scope lets the move survive leaving Settings
                library.scope.launch { error = runCatching { downloads.moveTo(loc) }.exceptionOrNull()?.errorText(); moving = false }
            },
            onDismiss = { pending = null },
        )
    }
}
