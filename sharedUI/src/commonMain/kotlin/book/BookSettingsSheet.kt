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
import androidx.compose.runtime.collectAsState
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.stepBookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resetWorkReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderOverridden
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ShowTapZonesButton
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.WorkChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.WorkToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.label
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_alignment
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_alignment_justified
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_alignment_left
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_column_narrow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_column_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_column_wide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_column_width
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow_paged
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow_scroll
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_atkinson
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_import_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_inter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_lexend
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_literata
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_sans
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_serif
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_source_serif
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_line_spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_narrow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_wide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_paragraph_spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_decrease
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_increase
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_sp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_loose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_tight
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_status_bar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_status_bar_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_tab_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_black
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_cream
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_dark
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_light
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_sepia
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_slate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_as_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_for_work
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_settings_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_use_defaults
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_hint
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val SwatchSize = 22.dp
private const val SWATCH_BORDER_ALPHA = 0.25f

internal val BookFlow.label: StringResource get() = when (this) {
    BookFlow.PAGED -> Res.string.book_flow_paged
    BookFlow.SCROLL -> Res.string.book_flow_scroll
}

internal val BookFont.label: StringResource get() = when (this) {
    BookFont.SERIF -> Res.string.book_font_serif
    BookFont.SANS -> Res.string.book_font_sans
    BookFont.LITERATA -> Res.string.book_font_literata
    BookFont.SOURCE_SERIF -> Res.string.book_font_source_serif
    BookFont.INTER -> Res.string.book_font_inter
    BookFont.ATKINSON -> Res.string.book_font_atkinson
    BookFont.LEXEND -> Res.string.book_font_lexend
}

internal val BookAlignment.label: StringResource get() = when (this) {
    BookAlignment.LEFT -> Res.string.book_alignment_left
    BookAlignment.JUSTIFIED -> Res.string.book_alignment_justified
}

internal val BookLineSpacing.label: StringResource get() = when (this) {
    BookLineSpacing.TIGHT -> Res.string.book_spacing_tight
    BookLineSpacing.NORMAL -> Res.string.book_spacing_normal
    BookLineSpacing.LOOSE -> Res.string.book_spacing_loose
}

internal val BookParagraphSpacing.label: StringResource get() = when (this) {
    BookParagraphSpacing.TIGHT -> Res.string.book_spacing_tight
    BookParagraphSpacing.NORMAL -> Res.string.book_spacing_normal
    BookParagraphSpacing.LOOSE -> Res.string.book_spacing_loose
}

internal val BookMargins.label: StringResource get() = when (this) {
    BookMargins.NARROW -> Res.string.book_margins_narrow
    BookMargins.NORMAL -> Res.string.book_margins_normal
    BookMargins.WIDE -> Res.string.book_margins_wide
}

internal val BookColumnWidth.label: StringResource get() = when (this) {
    BookColumnWidth.NARROW -> Res.string.book_column_narrow
    BookColumnWidth.NORMAL -> Res.string.book_column_normal
    BookColumnWidth.WIDE -> Res.string.book_column_wide
}

internal val BookTheme.label: StringResource get() = when (this) {
    BookTheme.APP -> Res.string.book_theme_app
    BookTheme.LIGHT -> Res.string.book_theme_light
    BookTheme.CREAM -> Res.string.book_theme_cream
    BookTheme.SEPIA -> Res.string.book_theme_sepia
    BookTheme.SLATE -> Res.string.book_theme_slate
    BookTheme.DARK -> Res.string.book_theme_dark
    BookTheme.BLACK -> Res.string.book_theme_black
}

private enum class BookSettingsTab(val title: StringResource) {
    TEXT(Res.string.book_tab_text),
    LAYOUT(Res.string.reader_tab_layout),
    READING(Res.string.reader_tab_reading),
}

/** The book reader's settings (docs/reader.md, docs/reader.md): every change is saved for this work, and Use defaults drops them (docs/reader.md). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookSettingsSheet(
    library: Library,
    item: PlayItem,
    onShowZones: () -> Unit,
    sessionPaged: Boolean = false,
    onDismiss: () -> Unit,
) {
    val seriesId = item.entry?.seriesId
    val overridden by remember(seriesId) { seriesId?.let { library.workReaderOverridden(item.source, it) } ?: flowOf(false) }.collectAsState(false)
    var tab by rememberSaveable { mutableStateOf(BookSettingsTab.TEXT) }
    val flow = rememberReaderPref(library, BookFlowPref, item).value
    // why: half open, the sheet hides most of a tab
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    // why: a desktop sheet has no back gesture, so it gets its own close button
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismiss, sheetState = sheet, modifier = Modifier.testTag("book-settings")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.book_settings), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            IconAction(Icons.Default.Close, stringResource(Res.string.reader_settings_close), close)
        }
        SecondaryTabRow(tab.ordinal) {
            BookSettingsTab.entries.forEach { t ->
                Tab(t == tab, { tab = t }, Modifier.testTag("book-tab-${t.name}"), text = { Text(stringResource(t.title), maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            when (tab) {
                BookSettingsTab.TEXT -> {
                    FontPicker(library, item)
                    TextSize(library, item)
                    WorkChoice(library, item, BookAlignmentPref, Res.string.book_alignment, null, BookAlignment.entries) { it.label }
                    if (hyphenationSupported) WorkToggle(library, item, BookHyphenationPref, Res.string.book_hyphenation, Res.string.book_hyphenation_hint)
                    WorkChoice(library, item, BookLineSpacingPref, Res.string.book_line_spacing, null, BookLineSpacing.entries) { it.label }
                    WorkChoice(library, item, BookParagraphSpacingPref, Res.string.book_paragraph_spacing, null, BookParagraphSpacing.entries) { it.label }
                }

                BookSettingsTab.LAYOUT -> {
                    if (!sessionPaged) WorkChoice(library, item, BookFlowPref, Res.string.book_flow, null, BookFlow.entries) { it.label }
                    if (sessionPaged || flow == BookFlow.PAGED) {
                        WorkChoice(library, item, BookPagesPerScreenPref, Res.string.reader_per_screen, null, PagesPerScreen.entries) { it.label }
                    }
                    WorkChoice(library, item, BookMarginsPref, Res.string.book_margins, null, BookMargins.entries) { it.label }
                    WorkChoice(library, item, BookColumnWidthPref, Res.string.book_column_width, null, BookColumnWidth.entries) { it.label }
                }

                BookSettingsTab.READING -> {
                    ThemePicker(library, item)
                    WorkToggle(library, item, BookStatusBarPref, Res.string.book_status_bar, Res.string.book_status_bar_hint)
                    WorkToggle(library, item, ReaderFullscreenPref, Res.string.reader_fullscreen, Res.string.reader_fullscreen_hint)
                    WorkChoice(library, item, TapZonesPref, Res.string.reader_tap_zones, Res.string.reader_tap_zones_hint, TapZones.entries) { it.label }
                    ShowTapZonesButton {
                        onShowZones()
                        close()
                    }
                    if (!LocalDesktop.current) {
                        WorkChoice(library, item, VolumeKeysPref, Res.string.reader_volume_keys, Res.string.reader_volume_keys_hint, VolumeKeys.entries) { it.label }
                        WorkChoice(library, item, ReaderOrientationPref, Res.string.reader_orientation, Res.string.reader_orientation_hint, ReaderOrientation.entries) { it.label }
                    }
                }
            }
            Text(
                stringResource(if (seriesId != null) Res.string.reader_saved_for_work else Res.string.reader_saved_as_default),
                Modifier.padding(top = Spacing.xl),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (seriesId != null) {
                TextButton({ scope.launch { library.resetWorkReader(item.source, seriesId) } }, Modifier.testTag("book-use-defaults"), enabled = overridden) {
                    Text(stringResource(Res.string.reader_use_defaults))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontPicker(library: Library, item: PlayItem) {
    val state = rememberReaderPref(library, BookFontPref, item)
    val customPref = rememberReaderPref(library, BookCustomFontPref, item)
    val custom = rememberCustomFont(library, customPref.value)
    var importFailed by remember { mutableStateOf(false) }
    val import = rememberFontImporter(library) { ref ->
        importFailed = ref == null
        if (ref != null) customPref.set(ref)
    }
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(stringResource(Res.string.book_font), style = MaterialTheme.typography.titleSmall)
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
                    label = { Text(stringResource(Res.string.book_font_custom), fontFamily = custom.family) },
                    modifier = Modifier.testTag("book-font-custom"),
                    trailingIcon = { Icon(Icons.Default.Close, stringResource(Res.string.book_font_remove), Modifier.size(InputChipDefaults.IconSize)) },
                )
            }
            AssistChip(import, { Text(stringResource(Res.string.book_font_import)) }, Modifier.testTag("book-font-import"))
        }
        val note = when {
            importFailed -> Res.string.book_font_import_failed
            custom == CustomFont.Missing -> Res.string.book_font_custom_missing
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
private fun ThemePicker(library: Library, item: PlayItem) {
    val state = rememberReaderPref(library, BookThemePref, item)
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(stringResource(Res.string.book_theme), style = MaterialTheme.typography.titleSmall)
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
private fun TextSize(library: Library, item: PlayItem) {
    val state = rememberReaderPref(library, BookTextSizePref, item)
    val label = stringResource(Res.string.book_size_sp, state.value)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.book_size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction(
                Icons.Default.Remove,
                stringResource(Res.string.book_size_decrease),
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
                stringResource(Res.string.book_size_increase),
                { state.set(stepBookTextSize(state.value, BOOK_TEXT_SIZE_STEP)) },
                Modifier.testTag("book-size-plus"),
                enabled = state.value < BOOK_TEXT_SIZE_MAX,
            )
        }
    }
}
