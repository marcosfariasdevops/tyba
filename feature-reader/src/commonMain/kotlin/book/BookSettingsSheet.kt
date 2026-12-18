package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_alignment_justified
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_alignment_left
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_column_narrow
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_column_normal
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_column_wide
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_flow_paged
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_flow_scroll
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_atkinson
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_custom_missing
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_import
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_import_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_inter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_lexend
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_literata
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_remove
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_sans
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_serif
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_font_source_serif
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_margins_narrow
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_margins_normal
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_margins_wide
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_settings
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_size_decrease
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_size_increase
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_spacing_loose
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_spacing_normal
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_spacing_tight
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_tab_text
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_app
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_black
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_cream
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_dark
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_light
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_sepia
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_theme_slate
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_saved_as_default
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_saved_for_work
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_settings_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_use_defaults
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_MIN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_STEP
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignmentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookHyphenationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookStatusBarPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.stepBookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ShowTapZonesButton
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.WorkChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.WorkToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.label
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberReaderPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_alignment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_column_width
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_flow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_hyphenation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_hyphenation_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_line_spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_margins
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_paragraph_spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_size
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_size_sp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_status_bar
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_status_bar_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_theme
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val SwatchSize = 22.dp
private const val SWATCH_BORDER_ALPHA = 0.25f

val BookFlow.label: StringResource get() = when (this) {
    BookFlow.PAGED -> ReaderRes.string.book_flow_paged
    BookFlow.SCROLL -> ReaderRes.string.book_flow_scroll
}

val BookFont.label: StringResource get() = when (this) {
    BookFont.SERIF -> ReaderRes.string.book_font_serif
    BookFont.SANS -> ReaderRes.string.book_font_sans
    BookFont.LITERATA -> ReaderRes.string.book_font_literata
    BookFont.SOURCE_SERIF -> ReaderRes.string.book_font_source_serif
    BookFont.INTER -> ReaderRes.string.book_font_inter
    BookFont.ATKINSON -> ReaderRes.string.book_font_atkinson
    BookFont.LEXEND -> ReaderRes.string.book_font_lexend
}

val BookAlignment.label: StringResource get() = when (this) {
    BookAlignment.LEFT -> ReaderRes.string.book_alignment_left
    BookAlignment.JUSTIFIED -> ReaderRes.string.book_alignment_justified
}

val BookLineSpacing.label: StringResource get() = when (this) {
    BookLineSpacing.TIGHT -> ReaderRes.string.book_spacing_tight
    BookLineSpacing.NORMAL -> ReaderRes.string.book_spacing_normal
    BookLineSpacing.LOOSE -> ReaderRes.string.book_spacing_loose
}

val BookParagraphSpacing.label: StringResource get() = when (this) {
    BookParagraphSpacing.TIGHT -> ReaderRes.string.book_spacing_tight
    BookParagraphSpacing.NORMAL -> ReaderRes.string.book_spacing_normal
    BookParagraphSpacing.LOOSE -> ReaderRes.string.book_spacing_loose
}

val BookMargins.label: StringResource get() = when (this) {
    BookMargins.NARROW -> ReaderRes.string.book_margins_narrow
    BookMargins.NORMAL -> ReaderRes.string.book_margins_normal
    BookMargins.WIDE -> ReaderRes.string.book_margins_wide
}

val BookColumnWidth.label: StringResource get() = when (this) {
    BookColumnWidth.NARROW -> ReaderRes.string.book_column_narrow
    BookColumnWidth.NORMAL -> ReaderRes.string.book_column_normal
    BookColumnWidth.WIDE -> ReaderRes.string.book_column_wide
}

val BookTheme.label: StringResource get() = when (this) {
    BookTheme.APP -> ReaderRes.string.book_theme_app
    BookTheme.LIGHT -> ReaderRes.string.book_theme_light
    BookTheme.CREAM -> ReaderRes.string.book_theme_cream
    BookTheme.SEPIA -> ReaderRes.string.book_theme_sepia
    BookTheme.SLATE -> ReaderRes.string.book_theme_slate
    BookTheme.DARK -> ReaderRes.string.book_theme_dark
    BookTheme.BLACK -> ReaderRes.string.book_theme_black
}

private enum class BookSettingsTab(val title: StringResource) {
    TEXT(ReaderRes.string.book_tab_text),
    LAYOUT(CoreRes.string.reader_tab_layout),
    READING(CoreRes.string.reader_tab_reading),
}

/**
 * The book reader's settings (docs/reader.md, docs/reader.md): every change is saved in [prefs] for this work, and Use defaults ([onUseDefaults], enabled
 * while the work has settings of its own, [overridden]) drops them (docs/reader.md). [books] holds the imported fonts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSettingsSheet(
    item: PlayItem,
    prefs: PrefStore,
    books: LocalBookRepository,
    overridden: Boolean,
    onUseDefaults: () -> Unit,
    onShowZones: () -> Unit,
    sessionPaged: Boolean = false,
    onDismiss: () -> Unit,
) {
    val seriesId = item.entry?.seriesId
    var tab by rememberSaveable { mutableStateOf(BookSettingsTab.TEXT) }
    val flow = rememberReaderPref(prefs, BookFlowPref, item).value
    // why: half open, the sheet hides most of a tab
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    // why: a desktop sheet has no back gesture, so it gets its own close button
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismiss, sheetState = sheet, modifier = Modifier.testTag("book-settings")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(ReaderRes.string.book_settings), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            IconAction(Icons.Default.Close, stringResource(ReaderRes.string.reader_settings_close), close)
        }
        SecondaryTabRow(tab.ordinal) {
            BookSettingsTab.entries.forEach { t ->
                Tab(t == tab, { tab = t }, Modifier.testTag("book-tab-${t.name}"), text = { Text(stringResource(t.title), maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            when (tab) {
                BookSettingsTab.TEXT -> {
                    FontPicker(prefs, books, item)
                    TextSize(prefs, item)
                    WorkChoice(prefs, item, BookAlignmentPref, CoreRes.string.book_alignment, null, BookAlignment.entries) { it.label }
                    if (hyphenationSupported) WorkToggle(prefs, item, BookHyphenationPref, CoreRes.string.book_hyphenation, CoreRes.string.book_hyphenation_hint)
                    WorkChoice(prefs, item, BookLineSpacingPref, CoreRes.string.book_line_spacing, null, BookLineSpacing.entries) { it.label }
                    WorkChoice(prefs, item, BookParagraphSpacingPref, CoreRes.string.book_paragraph_spacing, null, BookParagraphSpacing.entries) { it.label }
                }

                BookSettingsTab.LAYOUT -> {
                    if (!sessionPaged) WorkChoice(prefs, item, BookFlowPref, CoreRes.string.book_flow, null, BookFlow.entries) { it.label }
                    if (sessionPaged || flow == BookFlow.PAGED) {
                        WorkChoice(prefs, item, BookPagesPerScreenPref, CoreRes.string.reader_per_screen, null, PagesPerScreen.entries) { it.label }
                    }
                    WorkChoice(prefs, item, BookMarginsPref, CoreRes.string.book_margins, null, BookMargins.entries) { it.label }
                    WorkChoice(prefs, item, BookColumnWidthPref, CoreRes.string.book_column_width, null, BookColumnWidth.entries) { it.label }
                }

                BookSettingsTab.READING -> {
                    ThemePicker(prefs, item)
                    WorkToggle(prefs, item, BookStatusBarPref, CoreRes.string.book_status_bar, CoreRes.string.book_status_bar_hint)
                    WorkToggle(prefs, item, ReaderFullscreenPref, CoreRes.string.reader_fullscreen, CoreRes.string.reader_fullscreen_hint)
                    WorkChoice(prefs, item, TapZonesPref, CoreRes.string.reader_tap_zones, CoreRes.string.reader_tap_zones_hint, TapZones.entries) { it.label }
                    ShowTapZonesButton {
                        onShowZones()
                        close()
                    }
                    if (!LocalDesktop.current) {
                        WorkChoice(prefs, item, VolumeKeysPref, CoreRes.string.reader_volume_keys, CoreRes.string.reader_volume_keys_hint, VolumeKeys.entries) { it.label }
                        WorkChoice(prefs, item, ReaderOrientationPref, CoreRes.string.reader_orientation, CoreRes.string.reader_orientation_hint, ReaderOrientation.entries) { it.label }
                    }
                }
            }
            Text(
                stringResource(if (seriesId != null) ReaderRes.string.reader_saved_for_work else ReaderRes.string.reader_saved_as_default),
                Modifier.padding(top = Spacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (seriesId != null) {
                TextButton(onUseDefaults, Modifier.testTag("book-use-defaults"), enabled = overridden) {
                    Text(stringResource(ReaderRes.string.reader_use_defaults))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontPicker(prefs: PrefStore, books: LocalBookRepository, item: PlayItem) {
    val state = rememberReaderPref(prefs, BookFontPref, item)
    val customPref = rememberReaderPref(prefs, BookCustomFontPref, item)
    val custom = rememberCustomFont(books, customPref.value)
    var importFailed by remember { mutableStateOf(false) }
    val import = rememberFontImporter(books) { ref ->
        importFailed = ref == null
        if (ref != null) customPref.set(ref)
    }
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(stringResource(CoreRes.string.book_font), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            BookFont.entries.forEach { font ->
                FilterChip(
                    selected = font == state.value && custom == CustomFont.None,
                    onClick = {
                        state.set(font)
                        if (custom != CustomFont.None) customPref.set("")
                    },
                    label = { Text(stringResource(font.label), fontFamily = font.toFontFamily()) },
                    modifier = Modifier.testTag("book-font-${font.name}"),
                )
            }
            if (custom is CustomFont.Ready) {
                // why: tapping the chip, or its close icon, removes the imported font; the copy stays on disk
                InputChip(
                    selected = true,
                    onClick = { customPref.set("") },
                    label = { Text(stringResource(CoreRes.string.book_font_custom), fontFamily = custom.family) },
                    modifier = Modifier.testTag("book-font-custom"),
                    trailingIcon = { Icon(Icons.Default.Close, stringResource(ReaderRes.string.book_font_remove), Modifier.size(InputChipDefaults.IconSize)) },
                )
            }
            AssistChip(import, { Text(stringResource(ReaderRes.string.book_font_import)) }, Modifier.testTag("book-font-import"))
        }
        val note = when {
            importFailed -> ReaderRes.string.book_font_import_failed
            custom == CustomFont.Missing -> ReaderRes.string.book_font_custom_missing
            else -> null
        }
        if (note != null) {
            Text(
                stringResource(note),
                Modifier.padding(top = Spacing.xs).testTag("book-font-note"),
                style = MaterialTheme.typography.bodySmall,
                color = if (importFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(prefs: PrefStore, item: PlayItem) {
    val state = rememberReaderPref(prefs, BookThemePref, item)
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(stringResource(CoreRes.string.book_theme), style = MaterialTheme.typography.titleSmall)
        FlowRow(
            Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            BookTheme.entries.forEach { theme ->
                val (paper, ink) = bookThemeColors(theme)?.let { it.first to it.second } ?: (scheme.surface to scheme.onSurface)
                FilterChip(
                    selected = theme == state.value,
                    onClick = { state.set(theme) },
                    label = { Text(stringResource(theme.label)) },
                    leadingIcon = {
                        Surface(
                            Modifier.size(SwatchSize),
                            shape = CircleShape,
                            color = paper,
                            contentColor = ink,
                            border = BorderStroke(1.dp, scheme.outline.copy(alpha = SWATCH_BORDER_ALPHA)),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Aa", fontSize = 10.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    },
                    modifier = Modifier.testTag("book-theme-${theme.name}"),
                )
            }
        }
    }
}

@Composable
private fun TextSize(prefs: PrefStore, item: PlayItem) {
    val state = rememberReaderPref(prefs, BookTextSizePref, item)
    val label = stringResource(CoreRes.string.book_size_sp, state.value)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreRes.string.book_size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction(
                Icons.Default.Remove,
                stringResource(ReaderRes.string.book_size_decrease),
                { state.set(stepBookTextSize(state.value, -BOOK_TEXT_SIZE_STEP)) },
                Modifier.testTag("book-size-minus"),
                enabled = state.value > BOOK_TEXT_SIZE_MIN,
            )
            Slider(
                value = state.value.toFloat(),
                onValueChange = { v ->
                    v.roundToInt().coerceIn(BOOK_TEXT_SIZE_MIN, BOOK_TEXT_SIZE_MAX).takeIf { it != state.value }?.let(state::set)
                },
                valueRange = BOOK_TEXT_SIZE_MIN.toFloat()..BOOK_TEXT_SIZE_MAX.toFloat(),
                steps = BOOK_TEXT_SIZE_MAX - BOOK_TEXT_SIZE_MIN - 1,
                modifier = Modifier.weight(1f).semantics { contentDescription = label }.testTag("book-size"),
            )
            IconAction(
                Icons.Default.Add,
                stringResource(ReaderRes.string.book_size_increase),
                { state.set(stepBookTextSize(state.value, BOOK_TEXT_SIZE_STEP)) },
                Modifier.testTag("book-size-plus"),
                enabled = state.value < BOOK_TEXT_SIZE_MAX,
            )
        }
    }
}
