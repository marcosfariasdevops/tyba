package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InvertColorsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_background
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bg_black
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bg_gray
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bg_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_bg_white
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_chip_setting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_chip_setting_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_crop_borders
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_crop_borders_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_high
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_low
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_medium
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_first_alone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_first_alone_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit_height
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit_screen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit_width
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_gap_large
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_gap_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_gap_small
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_grayscale
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_grayscale_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_invert
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_invert_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_mode_ltr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_mode_rtl
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_mode_vertical
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_landscape
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_portrait
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen_one
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen_two
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_as_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_for_work
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_settings_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_skip_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_skip_read_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_split_wide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_split_wide_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_display
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_edges
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_inverted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_kindle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_l_shaped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_left_right
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_use_defaults
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_inverted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_center
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_left
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_right
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_start
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_start_hint
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val ReadingMode.label: StringResource get() = when (this) {
    ReadingMode.VERTICAL -> Res.string.reader_mode_vertical
    ReadingMode.PAGED_LTR -> Res.string.reader_mode_ltr
    ReadingMode.PAGED_RTL -> Res.string.reader_mode_rtl
}

internal val PageGap.label: StringResource get() = when (this) {
    PageGap.NONE -> Res.string.reader_gap_none
    PageGap.SMALL -> Res.string.reader_gap_small
    PageGap.LARGE -> Res.string.reader_gap_large
}

internal val PagesPerScreen.label: StringResource get() = when (this) {
    PagesPerScreen.AUTO -> Res.string.reader_per_screen_auto
    PagesPerScreen.ONE -> Res.string.reader_per_screen_one
    PagesPerScreen.TWO -> Res.string.reader_per_screen_two
}

internal val PageFit.label: StringResource get() = when (this) {
    PageFit.SCREEN -> Res.string.reader_fit_screen
    PageFit.WIDTH -> Res.string.reader_fit_width
    PageFit.HEIGHT -> Res.string.reader_fit_height
    PageFit.ORIGINAL -> Res.string.reader_fit_original
}

internal val ZoomStart.label: StringResource get() = when (this) {
    ZoomStart.AUTO -> Res.string.reader_zoom_auto
    ZoomStart.LEFT -> Res.string.reader_zoom_left
    ZoomStart.CENTER -> Res.string.reader_zoom_center
    ZoomStart.RIGHT -> Res.string.reader_zoom_right
}

internal val ReaderBackground.label: StringResource get() = when (this) {
    ReaderBackground.BLACK -> Res.string.reader_bg_black
    ReaderBackground.WHITE -> Res.string.reader_bg_white
    ReaderBackground.GRAY -> Res.string.reader_bg_gray
    ReaderBackground.THEME -> Res.string.reader_bg_theme
}

internal val PageDim.label: StringResource get() = when (this) {
    PageDim.OFF -> Res.string.reader_dim_off
    PageDim.LOW -> Res.string.reader_dim_low
    PageDim.MEDIUM -> Res.string.reader_dim_medium
    PageDim.HIGH -> Res.string.reader_dim_high
}

internal val TapZones.label: StringResource get() = when (this) {
    TapZones.EDGES -> Res.string.reader_tap_edges
    TapZones.INVERTED -> Res.string.reader_tap_inverted
    TapZones.OFF -> Res.string.reader_tap_off
    TapZones.L_SHAPED -> Res.string.reader_tap_l_shaped
    TapZones.KINDLE -> Res.string.reader_tap_kindle
    TapZones.LEFT_RIGHT -> Res.string.reader_tap_left_right
}

internal val ReaderOrientation.label: StringResource get() = when (this) {
    ReaderOrientation.SYSTEM -> Res.string.reader_orientation_system
    ReaderOrientation.PORTRAIT -> Res.string.reader_orientation_portrait
    ReaderOrientation.LANDSCAPE -> Res.string.reader_orientation_landscape
}

internal val VolumeKeys.label: StringResource get() = when (this) {
    VolumeKeys.OFF -> Res.string.reader_volume_keys_off
    VolumeKeys.ON -> Res.string.reader_volume_keys_on
    VolumeKeys.INVERTED -> Res.string.reader_volume_keys_inverted
}

// why: the same groups show in the reader sheet and in Settings > Reader (docs/reader.md).
internal enum class ReaderTab(val title: StringResource) {
    READING(Res.string.reader_tab_reading),
    LAYOUT(Res.string.reader_tab_layout),
    DISPLAY(Res.string.reader_tab_display),
}

@Composable
internal fun <T : Any> rememberReaderPref(library: Library, default: Pref<T>, chapter: PlayItem): PrefState<T> = rememberReaderPref(library.prefs, default, chapter)

// why: a change is saved for the work; a chapter outside a series has no work, so it changes the default (docs/reader.md).
@Composable
internal fun <T : Any> rememberReaderPref(prefs: PrefStore, default: Pref<T>, chapter: PlayItem): PrefState<T> {
    val global = rememberPref(prefs, default)
    val seriesId = chapter.entry?.seriesId ?: return global
    val work = rememberPref(prefs, workReaderPref(default, chapter.source, seriesId))
    val value = remember(work, global) { derivedStateOf { work.value ?: global.value } }
    return remember(value, work) { PrefState(value) { work.set(it) } }
}

// why: every change is saved for this work and Use defaults drops them (docs/reader.md).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettings(library: Library, chapter: PlayItem, mode: ReadingMode, onShowZones: () -> Unit, onDismiss: () -> Unit) {
    val seriesId = chapter.entry?.seriesId
    val workMode = seriesId?.let { rememberPref(library.prefs, workReadingModePref(chapter.source, it)) }
    val defaultMode = rememberPref(library.prefs, ReadingModePref)
    val overridden by remember(seriesId) { seriesId?.let { library.workReader.overridden(chapter.source, it) } ?: flowOf(false) }.collectAsState(false)
    val levels = LocalPlayerUi.current.platform.levels
    val systemBrightness = rememberPref(library.prefs, SystemBrightnessPref).value
    var tab by rememberSaveable { mutableStateOf(ReaderTab.READING) }
    // why: half open, the sheet hides most of a tab
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    // why: a desktop sheet has no back gesture and grows past the middle of the window, so it gets its own close button
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.reader_settings), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            IconAction(Icons.Default.Close, stringResource(Res.string.reader_settings_close), close)
        }
        SecondaryTabRow(tab.ordinal) {
            ReaderTab.entries.forEach { t ->
                Tab(t == tab, { tab = t }, Modifier.testTag("reader-tab-${t.name}"), text = { Text(stringResource(t.title), maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            when (tab) {
                ReaderTab.READING -> {
                    Choice(stringResource(Res.string.reader_mode), null, ReadingMode.entries, mode, { it.label }) { m -> if (workMode != null) workMode.set(m) else defaultMode.set(m) }
                    WorkChoice(library, chapter, TapZonesPref, Res.string.reader_tap_zones, Res.string.reader_tap_zones_hint, TapZones.entries) { it.label }
                    ShowTapZonesButton {
                        onShowZones()
                        close()
                    }
                    WorkToggle(library, chapter, SkipReadPref, Res.string.reader_skip_read, Res.string.reader_skip_read_hint)
                    // why: Android only; a desktop window has no volume keys to turn pages with and no orientation to hold
                    if (!LocalDesktop.current) {
                        WorkChoice(library, chapter, VolumeKeysPref, Res.string.reader_volume_keys, Res.string.reader_volume_keys_hint, VolumeKeys.entries) { it.label }
                        WorkChoice(library, chapter, ReaderOrientationPref, Res.string.reader_orientation, Res.string.reader_orientation_hint, ReaderOrientation.entries) { it.label }
                    }
                }

                ReaderTab.LAYOUT -> if (mode == ReadingMode.VERTICAL) {
                    WorkChoice(library, chapter, PageGapPref, Res.string.reader_gap, null, PageGap.entries) { it.label }
                    WorkToggle(library, chapter, CropBordersPref, Res.string.reader_crop_borders, Res.string.reader_crop_borders_hint)
                } else {
                    WorkChoice(library, chapter, PagesPerScreenPref, Res.string.reader_per_screen, null, PagesPerScreen.entries) { it.label }
                    WorkChoice(library, chapter, PageFitPref, Res.string.reader_fit, null, PageFit.entries) { it.label }
                    WorkChoice(library, chapter, ZoomStartPref, Res.string.reader_zoom_start, Res.string.reader_zoom_start_hint, ZoomStart.entries) { it.label }
                    WorkToggle(library, chapter, FirstPageAlonePref, Res.string.reader_first_alone, Res.string.reader_first_alone_hint)
                    WorkToggle(library, chapter, SplitWidePagesPref, Res.string.reader_split_wide, Res.string.reader_split_wide_hint)
                    WorkToggle(library, chapter, CropBordersPref, Res.string.reader_crop_borders, Res.string.reader_crop_borders_hint)
                }

                ReaderTab.DISPLAY -> {
                    WorkChoice(library, chapter, ReaderBackgroundPref, Res.string.reader_background, null, ReaderBackground.entries) { it.label }
                    WorkToggle(library, chapter, PageChipPref, Res.string.reader_chip_setting, Res.string.reader_chip_setting_hint)
                    WorkToggle(library, chapter, GrayscalePref, Res.string.reader_grayscale, Res.string.reader_grayscale_hint)
                    WorkToggle(library, chapter, InvertColorsPref, Res.string.reader_invert, Res.string.reader_invert_hint)
                    BrightnessRow(levels, systemBrightness)
                    WorkChoice(library, chapter, PageDimPref, Res.string.reader_dim, Res.string.reader_dim_hint, PageDim.entries) { it.label }
                    WorkToggle(library, chapter, ReaderFullscreenPref, Res.string.reader_fullscreen, Res.string.reader_fullscreen_hint)
                }
            }
            Text(
                stringResource(if (seriesId != null) Res.string.reader_saved_for_work else Res.string.reader_saved_as_default),
                Modifier.padding(top = Spacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (seriesId != null) {
                TextButton({ scope.launch { library.workReader.reset(chapter.source, seriesId) } }, Modifier.testTag("reader-use-defaults"), enabled = overridden) {
                    Text(stringResource(Res.string.reader_use_defaults))
                }
            }
        }
    }
}

@Composable
internal fun <T : Any> WorkChoice(library: Library, chapter: PlayItem, pref: Pref<T>, title: StringResource, hint: StringResource?, options: List<T>, label: (T) -> StringResource) = WorkChoice(library.prefs, chapter, pref, title, hint, options, label)

/** A choice of [options] for [pref], saved in [prefs] for [chapter]'s work. */
@Composable
internal fun <T : Any> WorkChoice(prefs: PrefStore, chapter: PlayItem, pref: Pref<T>, title: StringResource, hint: StringResource?, options: List<T>, label: (T) -> StringResource) {
    val state = rememberReaderPref(prefs, pref, chapter)
    Choice(stringResource(title), hint?.let { stringResource(it) }, options, state.value, label, state::set)
}

@Composable
internal fun WorkToggle(library: Library, chapter: PlayItem, pref: Pref<Boolean>, title: StringResource, hint: StringResource) = WorkToggle(library.prefs, chapter, pref, title, hint)

/** A switch for [pref], saved in [prefs] for [chapter]'s work. */
@Composable
internal fun WorkToggle(prefs: PrefStore, chapter: PlayItem, pref: Pref<Boolean>, title: StringResource, hint: StringResource) {
    val state = rememberReaderPref(prefs, pref, chapter)
    Toggle(stringResource(title), stringResource(hint), state.value, state::set)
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
internal fun <T> Choice(title: String, hint: String?, options: List<T>, selected: T, label: (T) -> StringResource, onPick: (T) -> Unit) {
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
