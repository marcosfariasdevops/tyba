package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedui.ChaptersPerGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val ReadingMode.label: StringResource get() = when (this) {
    ReadingMode.VERTICAL -> Res.string.reader_mode_vertical
    ReadingMode.PAGED_LTR -> Res.string.reader_mode_ltr
    ReadingMode.PAGED_RTL -> Res.string.reader_mode_rtl
}

private val PageGap.label: StringResource get() = when (this) {
    PageGap.NONE -> Res.string.reader_gap_none
    PageGap.SMALL -> Res.string.reader_gap_small
    PageGap.LARGE -> Res.string.reader_gap_large
}

private val PagesPerScreen.label: StringResource get() = when (this) {
    PagesPerScreen.AUTO -> Res.string.reader_per_screen_auto
    PagesPerScreen.ONE -> Res.string.reader_per_screen_one
    PagesPerScreen.TWO -> Res.string.reader_per_screen_two
}

private val PageFit.label: StringResource get() = when (this) {
    PageFit.SCREEN -> Res.string.reader_fit_screen
    PageFit.WIDTH -> Res.string.reader_fit_width
    PageFit.HEIGHT -> Res.string.reader_fit_height
    PageFit.ORIGINAL -> Res.string.reader_fit_original
}

private val ZoomStart.label: StringResource get() = when (this) {
    ZoomStart.AUTO -> Res.string.reader_zoom_auto
    ZoomStart.LEFT -> Res.string.reader_zoom_left
    ZoomStart.CENTER -> Res.string.reader_zoom_center
    ZoomStart.RIGHT -> Res.string.reader_zoom_right
}

private val ReaderBackground.label: StringResource get() = when (this) {
    ReaderBackground.BLACK -> Res.string.reader_bg_black
    ReaderBackground.WHITE -> Res.string.reader_bg_white
    ReaderBackground.GRAY -> Res.string.reader_bg_gray
    ReaderBackground.THEME -> Res.string.reader_bg_theme
}

private val TapZones.label: StringResource get() = when (this) {
    TapZones.EDGES -> Res.string.reader_tap_edges
    TapZones.INVERTED -> Res.string.reader_tap_inverted
    TapZones.OFF -> Res.string.reader_tap_off
}

/**
 * The reader's settings sheet: the mode is saved for this work (a chapter outside a series sets the default instead); the rest apply to
 * every work. Only what the current mode uses is shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettings(library: Library, chapter: PlayItem, mode: ReadingMode, onDismiss: () -> Unit) {
    val seriesId = chapter.entry?.seriesId
    val workMode = seriesId?.let { rememberPref(library, workReadingModePref(chapter.source, it)) }
    val defaultMode = rememberPref(library, ReadingModePref)
    val gap = rememberPref(library, PageGapPref)
    val perScreen = rememberPref(library, PagesPerScreenPref)
    val fit = rememberPref(library, PageFitPref)
    val firstAlone = rememberPref(library, FirstPageAlonePref)
    val zoomStart = rememberPref(library, ZoomStartPref)
    val background = rememberPref(library, ReaderBackgroundPref)
    val zones = rememberPref(library, TapZonesPref)
    val chip = rememberPref(library, PageChipPref)
    val skipRead = rememberPref(library, SkipReadPref)
    val perGroup = rememberPref(library, VolumeBlockPref)
    // why: the sheet holds a dozen rows; half open it hides most of them
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // why: a desktop sheet has no back gesture and grows past the middle of the window, so it gets its own close button
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            Row(Modifier.fillMaxWidth().padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.reader_settings), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                IconAction(Icons.Default.Close, stringResource(Res.string.reader_settings_close), close)
            }
            Choice(stringResource(Res.string.reader_mode), if (seriesId != null) stringResource(Res.string.reader_mode_hint) else null, ReadingMode.entries, mode, { it.label }) { m -> if (workMode != null) workMode.set(m) else defaultMode.set(m) }
            if (mode == ReadingMode.VERTICAL) {
                Choice(stringResource(Res.string.reader_gap), null, PageGap.entries, gap.value, { it.label }, gap::set)
            } else {
                Choice(stringResource(Res.string.reader_per_screen), null, PagesPerScreen.entries, perScreen.value, { it.label }, perScreen::set)
                Choice(stringResource(Res.string.reader_fit), null, PageFit.entries, fit.value, { it.label }, fit::set)
                Choice(stringResource(Res.string.reader_zoom_start), stringResource(Res.string.reader_zoom_start_hint), ZoomStart.entries, zoomStart.value, { it.label }, zoomStart::set)
                Toggle(stringResource(Res.string.reader_first_alone), stringResource(Res.string.reader_first_alone_hint), firstAlone.value, firstAlone::set)
            }
            Choice(stringResource(Res.string.reader_background), null, ReaderBackground.entries, background.value, { it.label }, background::set)
            Choice(stringResource(Res.string.reader_tap_zones), stringResource(Res.string.reader_tap_zones_hint), TapZones.entries, zones.value, { it.label }, zones::set)
            Toggle(stringResource(Res.string.reader_chip_setting), stringResource(Res.string.reader_chip_setting_hint), chip.value, chip::set)
            Toggle(stringResource(Res.string.reader_skip_read), stringResource(Res.string.reader_skip_read_hint), skipRead.value, skipRead::set)
            ChaptersPerGroup(perGroup.value, perGroup::set, Modifier.padding(top = Spacing.lg))
        }
    }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
private fun <T> Choice(title: String, hint: String?, options: List<T>, selected: T, label: (T) -> StringResource, onPick: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            options.forEachIndexed { i, o ->
                SegmentedButton(o == selected, { onPick(o) }, SegmentedButtonDefaults.itemShape(i, options.size)) {
                    Text(stringResource(label(o)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
