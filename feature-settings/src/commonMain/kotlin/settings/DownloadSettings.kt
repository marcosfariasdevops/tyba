package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_ahead_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_ahead_value
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_cap_value
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_location_default
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_move_body
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_move_confirm
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_move_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_move_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_moving
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_quality_follow
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_all_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_more
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_restore
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_removed_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_subtitles_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_subtitles_chosen
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_subtitles_mine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAheadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitleLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.MAX_DOWNLOAD_AHEAD
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SubtitleKeep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.restoreRemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CONTENT_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagesRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListFilterField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_removed_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_removed_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val CAPS_GB = listOf(1, 2, 5, 10, 20, 50, 100)
private const val REMOVED_PAGE = 50
private val AHEAD_CHOICES = listOf(0, 1, 2, 3, 5, MAX_DOWNLOAD_AHEAD)

/** Downloads & storage › Archive; the items removed from it are a page in place (docs/ui.md). */
@Composable
fun ArchiveSection(model: SettingsModel, shown: SettingsSection?) {
    val archive = rememberPref(model.prefs, ArchivePref)
    val ahead = rememberPref(model.prefs, DownloadAheadPref)
    // why: chapters downloaded ahead are archive rows, so the space and the Wi-Fi rule apply to them with archiving off too (ADR 0010)
    val archived = archive.value || ahead.value > 0
    val removed = rememberPref(model.prefs, RemovedDownloadsPref)
    val page = LocalOpenPage.current
    Section(SettingsSection.ARCHIVE, shown) {
        SwitchRow(Setting.dlsetArchive, model.prefs)
        ChoiceRow(
            Setting.dlsetCap,
            model.prefs,
            CAPS_GB.map { it * 1_000_000_000L to stringResource(SettingsRes.string.dlset_cap_value, it) },
            enabled = archived,
        )
        SwitchRow(Setting.dlsetWifi, model.prefs, enabled = archived)
        ArchiveRulesSettings(model, enabled = archive.value)
        // why: docs/ui.md, the removed list grows with use, so it is a page of its own opened from one tile
        if (removed.value.isNotEmpty()) NavRow(Setting.dlsetRemoved, stringResource(SettingsRes.string.dlset_removed_count, removed.value.size)) { page.value = InPlace.REMOVED_DOWNLOADS }
    }
}

/** Downloads & storage › Manual downloads. */
@Composable
fun ManualDownloadsSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.MANUAL, shown) {
    ChoiceRow(
        Setting.dlsetQuality,
        model.prefs,
        listOf<Pair<Quality?, String>>(null to stringResource(SettingsRes.string.dlset_quality_follow)) + qualityOptions(),
    )
    SwitchRow(Setting.dlsetSaveVariants, model.prefs)
}

/** Downloads & storage › Subtitles: which ones a download keeps. */
@Composable
fun DownloadSubtitlesSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.DOWNLOAD_SUBTITLES, shown) {
    val keep = rememberPref(model.prefs, DownloadSubtitlesPref)
    ChoiceRow(
        Setting.dlsetSubtitles,
        model.prefs,
        listOf(
            SubtitleKeep.MINE to stringResource(SettingsRes.string.dlset_subtitles_mine),
            SubtitleKeep.ALL to stringResource(SettingsRes.string.dlset_subtitles_all),
            SubtitleKeep.CHOSEN to stringResource(SettingsRes.string.dlset_subtitles_chosen),
        ),
    )
    if (keep.value == SubtitleKeep.CHOSEN) {
        val chosen = rememberPref(model.prefs, DownloadSubtitleLanguagesPref)
        val kept = rememberPref(model.prefs, KeptLanguagesPref)
        LanguagesRow(
            Setting.dlsetSubtitleLanguages,
            CONTENT_LANGUAGES,
            keptLanguagesFor(chosen.value.ifBlank { kept.value }, LocalAppLocale.current.toLanguageTag()),
        ) { chosen.set(it.joinToString(",")) }
    }
}

/** Downloads & storage › Chapters: download the next chapters ahead and delete the read ones (ADR 0010). */
@Composable
fun DownloadChaptersSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.CHAPTERS, shown) {
    val off = stringResource(SettingsRes.string.dlset_ahead_off)
    ChoiceRow(Setting.dlsetAhead, model.prefs, AHEAD_CHOICES.map { it to if (it == 0) off else pluralStringResource(SettingsRes.plurals.dlset_ahead_value, it, it) })
    SwitchRow(Setting.dlsetDeleteRead, model.prefs)
}

/** Downloads & storage › Location: where downloads go, and moving them there. */
@Composable
fun DownloadLocationSection(model: SettingsModel, shown: SettingsSection?) {
    var current by remember { mutableStateOf<DownloadLocation?>(null) }
    var pending by remember { mutableStateOf<DownloadLocation?>(null) }
    var moving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locSetting = rememberPref(model.prefs, DownloadLocationPref).value
    LaunchedEffect(locSetting) { current = model.downloadLocation() }

    Section(SettingsSection.LOCATION, shown) {
        model.downloadLocations().forEachIndexed { i, loc ->
            SettingRow(
                if (i == 0) stringResource(SettingsRes.string.dlset_location_default) else loc.label ?: loc.path,
                loc.path.takeIf { i == 0 || loc.label != null },
                Modifier.selectable(loc.path == current?.path, !moving, role = Role.RadioButton) { pending = loc },
                enabled = !moving,
                leading = { RadioButton(loc.path == current?.path, null, enabled = !moving) },
            )
        }
        if (moving) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            SettingNote(stringResource(SettingsRes.string.dlset_moving))
        }
        error?.let { SettingNote(stringResource(SettingsRes.string.dlset_move_failed, it), color = MaterialTheme.colorScheme.error) }
    }

    pending?.let { loc ->
        if (loc.path == current?.path) {
            pending = null
        } else {
            ConfirmDialog(
                title = stringResource(SettingsRes.string.dlset_move_title),
                text = stringResource(SettingsRes.string.dlset_move_body, loc.path),
                confirmLabel = stringResource(SettingsRes.string.dlset_move_confirm),
                onConfirm = {
                    moving = true
                    error = null
                    // why: the library scope lets the move survive leaving Settings
                    model.launchInBackground {
                        try {
                            // why: user-triggered; a failed move is shown as its error, an Error included; a cancellation is not caught, and `moving` resets either way
                            error = runCatchingContained { model.moveDownloads(loc) }.exceptionOrNull()?.errorText()
                        } finally {
                            moving = false
                        }
                    }
                },
                onDismiss = { pending = null },
            )
        }
    }
}

private fun ContentGate.visibility(removed: RemovedDownload): ContentVisibility = visibility(removed.source, removed.contentRating, stored = true)

/** Downloads & storage › Removed from archive: the removed items, newest first, filtered by title or channel, each with Restore. */
@Composable
fun RemovedPage(model: SettingsModel, onBack: () -> Unit) {
    val removed = rememberPref(model.prefs, RemovedDownloadsPref)
    var query by rememberSaveable { mutableStateOf("") }
    var limit by rememberSaveable(query) { mutableIntStateOf(REMOVED_PAGE) }
    var confirmAll by remember { mutableStateOf(false) }
    val all = removed.value
    val gate = LocalContentGate.current
    SubPage(stringResource(CoreRes.string.dlset_removed_title), onBack) {
        SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
            // why: the button clears every row, the ones the gate hides too, so it counts them all; it names none
            if (all.size > 1) ActionRow(Setting.dlsetRemoved, stringResource(SettingsRes.string.dlset_removed_clear), hint = stringResource(SettingsRes.string.dlset_removed_count, all.size)) { confirmAll = true }
            SettingNote(stringResource(CoreRes.string.dlset_removed_hint))
        }
        SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
            if (all.isEmpty()) {
                SettingNote(stringResource(SettingsRes.string.dlset_removed_empty))
            } else {
                ListFilterField(query, { query = it }, stringResource(SettingsRes.string.dlset_removed_search), Modifier.testTag("removed-filter"))
                val q = query.trim()
                val found = if (q.isEmpty()) all else all.filter { it.title.contains(q, true) || it.creatorName?.contains(q, true) == true || it.source.contains(q, true) }
                val shown = found.filter { gate.visibility(it) != ContentVisibility.HIDE }
                if (found.isEmpty()) SettingNote(stringResource(SettingsRes.string.dlset_removed_none))
                shown.take(limit).forEach { r ->
                    val blurred = gate.visibility(r) == ContentVisibility.BLUR
                    val title = r.title.ifEmpty { r.itemId }
                    SettingRow(if (blurred) title.masked() else title, r.creatorName?.let { if (blurred) it.masked() else it } ?: r.source) {
                        TextButton({ model.restoreRemovedDownload(r.key) }) { Text(stringResource(SettingsRes.string.dlset_removed_restore)) }
                    }
                }
                LeftOutNote(found.size - shown.size, Modifier.padding(horizontal = TileInset, vertical = Spacing.sm))
                // why: thousands of rows in the settings column would all be laid out at once, so the list grows a page at a time
                if (shown.size > limit) {
                    Box(Modifier.groupTile().padding(Spacing.xs), contentAlignment = Alignment.Center) {
                        TextButton({ limit += REMOVED_PAGE }) { Text(stringResource(SettingsRes.string.dlset_removed_more, minOf(REMOVED_PAGE, shown.size - limit))) }
                    }
                }
            }
        }
    }
    if (confirmAll) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.dlset_removed_all_title, all.size),
            text = stringResource(CoreRes.string.dlset_removed_hint),
            confirmLabel = stringResource(SettingsRes.string.dlset_removed_clear),
            onConfirm = { removed.set(emptyList()) },
            onDismiss = { confirmAll = false },
        )
    }
}
