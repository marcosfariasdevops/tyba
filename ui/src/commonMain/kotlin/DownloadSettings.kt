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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val CAPS_GB = listOf(1, 2, 5, 10, 20, 50, 100)

@Composable
internal fun DownloadSettings(library: Library, shown: SettingsSection?) {
    val downloads = LocalPlayerUi.current.downloads
    val archive = rememberPref(library, ArchivePref)
    val cap = rememberPref(library, ArchiveCapPref)
    val wifi = rememberPref(library, ArchiveWifiOnlyPref)
    val quality = rememberPref(library, DownloadQualityPref)
    var current by remember { mutableStateOf<DownloadLocation?>(null) }
    var pending by remember { mutableStateOf<DownloadLocation?>(null) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locSetting = rememberPref(library, DownloadLocationPref).value
    LaunchedEffect(locSetting) { current = downloads.currentLocation() }

    Section(SettingsSection.ARCHIVE, shown) {
        SwitchRow(stringResource(Res.string.dlset_archive), stringResource(Res.string.dlset_archive_hint), archive.value) { archive.set(it) }
        ChoiceRow(
            stringResource(Res.string.dlset_cap), stringResource(Res.string.dlset_cap_hint),
            CAPS_GB.map { it * 1_000_000_000L to stringResource(Res.string.dlset_cap_value, it) }, cap.value, enabled = archive.value,
        ) { cap.set(it) }
        SwitchRow(stringResource(Res.string.dlset_wifi), checked = wifi.value, enabled = archive.value) { wifi.set(it) }
    }

    Section(SettingsSection.MANUAL, shown) {
        ChoiceRow(
            stringResource(Res.string.dlset_quality), stringResource(Res.string.dlset_quality_hint),
            listOf<Pair<Quality?, String>>(null to stringResource(Res.string.dlset_quality_follow)) + qualityOptions(), quality.value,
        ) { quality.set(it) }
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

/** Downloads settings, searched from Settings. */
internal val DownloadsSearch = listOf(
    SettingEntry(SettingsSection.ARCHIVE, Res.string.dlset_archive, Res.string.dlset_archive_hint),
    SettingEntry(SettingsSection.ARCHIVE, Res.string.dlset_cap, Res.string.dlset_cap_hint),
    SettingEntry(SettingsSection.ARCHIVE, Res.string.dlset_wifi),
    SettingEntry(SettingsSection.MANUAL, Res.string.dlset_quality, Res.string.dlset_quality_hint),
    SettingEntry(SettingsSection.LOCATION, Res.string.dlset_location),
)
