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
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bg_black
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bg_gray
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bg_theme
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bg_white
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_dim_high
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_dim_low
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_dim_medium
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_dim_off
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fit_height
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fit_original
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fit_screen
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fit_width
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_gap_large
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_gap_none
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_gap_small
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_mode_ltr
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_mode_rtl
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_mode_vertical
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_orientation_landscape
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_orientation_portrait
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_orientation_system
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_per_screen_auto
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_per_screen_one
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_per_screen_two
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_saved_as_default
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_saved_for_work
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_settings
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_settings_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_edges
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_inverted
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_kindle
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_l_shaped
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_left_right
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_tap_off
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_use_defaults
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_volume_keys_inverted
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_volume_keys_off
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_volume_keys_on
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_zoom_auto
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_zoom_center
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_zoom_left
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_zoom_right
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.InvertColorsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_background
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_chip_setting
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_chip_setting_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_crop_borders
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_crop_borders_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_dim
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_dim_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_first_alone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_first_alone_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_gap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_grayscale
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_grayscale_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_invert
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_invert_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_skip_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_skip_read_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_split_wide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_split_wide_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_display
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_zoom_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_zoom_start_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

val ReadingMode.label: StringResource get() = when (this) {
    ReadingMode.VERTICAL -> ReaderRes.string.reader_mode_vertical
    ReadingMode.PAGED_LTR -> ReaderRes.string.reader_mode_ltr
    ReadingMode.PAGED_RTL -> ReaderRes.string.reader_mode_rtl
}

val PageGap.label: StringResource get() = when (this) {
    PageGap.NONE -> ReaderRes.string.reader_gap_none
    PageGap.SMALL -> ReaderRes.string.reader_gap_small
    PageGap.LARGE -> ReaderRes.string.reader_gap_large
}

val PagesPerScreen.label: StringResource get() = when (this) {
    PagesPerScreen.AUTO -> ReaderRes.string.reader_per_screen_auto
    PagesPerScreen.ONE -> ReaderRes.string.reader_per_screen_one
    PagesPerScreen.TWO -> ReaderRes.string.reader_per_screen_two
}

val PageFit.label: StringResource get() = when (this) {
    PageFit.SCREEN -> ReaderRes.string.reader_fit_screen
    PageFit.WIDTH -> ReaderRes.string.reader_fit_width
    PageFit.HEIGHT -> ReaderRes.string.reader_fit_height
    PageFit.ORIGINAL -> ReaderRes.string.reader_fit_original
}

val ZoomStart.label: StringResource get() = when (this) {
    ZoomStart.AUTO -> ReaderRes.string.reader_zoom_auto
    ZoomStart.LEFT -> ReaderRes.string.reader_zoom_left
    ZoomStart.CENTER -> ReaderRes.string.reader_zoom_center
    ZoomStart.RIGHT -> ReaderRes.string.reader_zoom_right
}

val ReaderBackground.label: StringResource get() = when (this) {
    ReaderBackground.BLACK -> ReaderRes.string.reader_bg_black
    ReaderBackground.WHITE -> ReaderRes.string.reader_bg_white
    ReaderBackground.GRAY -> ReaderRes.string.reader_bg_gray
    ReaderBackground.THEME -> ReaderRes.string.reader_bg_theme
}

val PageDim.label: StringResource get() = when (this) {
    PageDim.OFF -> ReaderRes.string.reader_dim_off
    PageDim.LOW -> ReaderRes.string.reader_dim_low
    PageDim.MEDIUM -> ReaderRes.string.reader_dim_medium
    PageDim.HIGH -> ReaderRes.string.reader_dim_high
}

val TapZones.label: StringResource get() = when (this) {
    TapZones.EDGES -> ReaderRes.string.reader_tap_edges
    TapZones.INVERTED -> ReaderRes.string.reader_tap_inverted
    TapZones.OFF -> ReaderRes.string.reader_tap_off
    TapZones.L_SHAPED -> ReaderRes.string.reader_tap_l_shaped
    TapZones.KINDLE -> ReaderRes.string.reader_tap_kindle
    TapZones.LEFT_RIGHT -> ReaderRes.string.reader_tap_left_right
}

val ReaderOrientation.label: StringResource get() = when (this) {
    ReaderOrientation.SYSTEM -> ReaderRes.string.reader_orientation_system
    ReaderOrientation.PORTRAIT -> ReaderRes.string.reader_orientation_portrait
    ReaderOrientation.LANDSCAPE -> ReaderRes.string.reader_orientation_landscape
}

val VolumeKeys.label: StringResource get() = when (this) {
    VolumeKeys.OFF -> ReaderRes.string.reader_volume_keys_off
    VolumeKeys.ON -> ReaderRes.string.reader_volume_keys_on
    VolumeKeys.INVERTED -> ReaderRes.string.reader_volume_keys_inverted
}

// why: the same groups show in the reader sheet and in Settings > Reading (docs/reader.md).
enum class ReaderTab(val title: StringResource) {
    READING(CoreRes.string.reader_tab_reading),
    LAYOUT(CoreRes.string.reader_tab_layout),
    DISPLAY(CoreRes.string.reader_tab_display),
}

// why: a change is saved for the work; a chapter outside a series has no work, so it changes the default (docs/reader.md).
@Composable
fun <T : Any> rememberReaderPref(prefs: PrefStore, default: Pref<T>, chapter: PlayItem): PrefState<T> {
    val global = rememberPref(prefs, default)
    val seriesId = chapter.entry?.seriesId ?: return global
    val work = rememberPref(prefs, workReaderPref(default, chapter.source, seriesId))
    val value = remember(work, global) { derivedStateOf { work.value ?: global.value } }
    return remember(value, work) { PrefState(value) { work.set(it) } }
}

// why: every change is saved for this work and Use defaults drops them (docs/reader.md).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettings(
    prefs: PrefStore,
    levels: Levels,
    chapter: PlayItem,
    mode: ReadingMode,
    overridden: Boolean,
    onUseDefaults: () -> Unit,
    onShowZones: () -> Unit,
    onDismiss: () -> Unit,
) {
    val seriesId = chapter.entry?.seriesId
    val workMode = seriesId?.let { rememberPref(prefs, workReadingModePref(chapter.source, it)) }
    val defaultMode = rememberPref(prefs, ReadingModePref)
    val systemBrightness = rememberPref(prefs, SystemBrightnessPref).value
    var tab by rememberSaveable { mutableStateOf(ReaderTab.READING) }
    // why: half open, the sheet hides most of a tab
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    // why: a desktop sheet has no back gesture and grows past the middle of the window, so it gets its own close button
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(ReaderRes.string.reader_settings), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            IconAction(Icons.Default.Close, stringResource(ReaderRes.string.reader_settings_close), close)
        }
        SecondaryTabRow(tab.ordinal) {
            ReaderTab.entries.forEach { t ->
                Tab(t == tab, { tab = t }, Modifier.testTag("reader-tab-${t.name}"), text = { Text(stringResource(t.title), maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            when (tab) {
                ReaderTab.READING -> {
                    Choice(stringResource(CoreRes.string.reader_mode), null, ReadingMode.entries, mode, { it.label }) { m -> if (workMode != null) workMode.set(m) else defaultMode.set(m) }
                    WorkChoice(prefs, chapter, TapZonesPref, CoreRes.string.reader_tap_zones, CoreRes.string.reader_tap_zones_hint, TapZones.entries) { it.label }
                    ShowTapZonesButton {
                        onShowZones()
                        close()
                    }
                    WorkToggle(prefs, chapter, SkipReadPref, CoreRes.string.reader_skip_read, CoreRes.string.reader_skip_read_hint)
                    // why: Android only; a desktop window has no volume keys to turn pages with and no orientation to hold
                    if (!LocalDesktop.current) {
                        WorkChoice(prefs, chapter, VolumeKeysPref, CoreRes.string.reader_volume_keys, CoreRes.string.reader_volume_keys_hint, VolumeKeys.entries) { it.label }
                        WorkChoice(prefs, chapter, ReaderOrientationPref, CoreRes.string.reader_orientation, CoreRes.string.reader_orientation_hint, ReaderOrientation.entries) { it.label }
                    }
                }

                ReaderTab.LAYOUT -> if (mode == ReadingMode.VERTICAL) {
                    WorkChoice(prefs, chapter, PageGapPref, CoreRes.string.reader_gap, null, PageGap.entries) { it.label }
                    WorkToggle(prefs, chapter, CropBordersPref, CoreRes.string.reader_crop_borders, CoreRes.string.reader_crop_borders_hint)
                } else {
                    WorkChoice(prefs, chapter, PagesPerScreenPref, CoreRes.string.reader_per_screen, null, PagesPerScreen.entries) { it.label }
                    WorkChoice(prefs, chapter, PageFitPref, CoreRes.string.reader_fit, null, PageFit.entries) { it.label }
                    WorkChoice(prefs, chapter, ZoomStartPref, CoreRes.string.reader_zoom_start, CoreRes.string.reader_zoom_start_hint, ZoomStart.entries) { it.label }
                    WorkToggle(prefs, chapter, FirstPageAlonePref, CoreRes.string.reader_first_alone, CoreRes.string.reader_first_alone_hint)
                    WorkToggle(prefs, chapter, SplitWidePagesPref, CoreRes.string.reader_split_wide, CoreRes.string.reader_split_wide_hint)
                    WorkToggle(prefs, chapter, CropBordersPref, CoreRes.string.reader_crop_borders, CoreRes.string.reader_crop_borders_hint)
                }

                ReaderTab.DISPLAY -> {
                    WorkChoice(prefs, chapter, ReaderBackgroundPref, CoreRes.string.reader_background, null, ReaderBackground.entries) { it.label }
                    WorkToggle(prefs, chapter, PageChipPref, CoreRes.string.reader_chip_setting, CoreRes.string.reader_chip_setting_hint)
                    WorkToggle(prefs, chapter, GrayscalePref, CoreRes.string.reader_grayscale, CoreRes.string.reader_grayscale_hint)
                    WorkToggle(prefs, chapter, InvertColorsPref, CoreRes.string.reader_invert, CoreRes.string.reader_invert_hint)
                    BrightnessRow(levels, systemBrightness)
                    WorkChoice(prefs, chapter, PageDimPref, CoreRes.string.reader_dim, CoreRes.string.reader_dim_hint, PageDim.entries) { it.label }
                    WorkToggle(prefs, chapter, ReaderFullscreenPref, CoreRes.string.reader_fullscreen, CoreRes.string.reader_fullscreen_hint)
                }
            }
            Text(
                stringResource(if (seriesId != null) ReaderRes.string.reader_saved_for_work else ReaderRes.string.reader_saved_as_default),
                Modifier.padding(top = Spacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (seriesId != null) {
                TextButton(onUseDefaults, Modifier.testTag("reader-use-defaults"), enabled = overridden) {
                    Text(stringResource(ReaderRes.string.reader_use_defaults))
                }
            }
        }
    }
}

/** A choice of [options] for [pref], saved in [prefs] for [chapter]'s work. */
@Composable
fun <T : Any> WorkChoice(prefs: PrefStore, chapter: PlayItem, pref: Pref<T>, title: StringResource, hint: StringResource?, options: List<T>, label: (T) -> StringResource) {
    val state = rememberReaderPref(prefs, pref, chapter)
    Choice(stringResource(title), hint?.let { stringResource(it) }, options, state.value, label, state::set)
}

/** A switch for [pref], saved in [prefs] for [chapter]'s work. */
@Composable
fun WorkToggle(prefs: PrefStore, chapter: PlayItem, pref: Pref<Boolean>, title: StringResource, hint: StringResource) {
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
fun <T> Choice(title: String, hint: String?, options: List<T>, selected: T, label: (T) -> StringResource, onPick: (T) -> Unit) {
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
