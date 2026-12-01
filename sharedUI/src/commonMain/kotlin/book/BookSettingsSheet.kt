package io.gitlab.marcosfariasdev.tyba.sharedui.book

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
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resetWorkReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderOverridden
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ShowTapZonesButton
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.WorkChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.label
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow_paged
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow_scroll
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_sans
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_serif
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_line_spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_narrow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins_wide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_l
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_m
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_s
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_xl
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_xs
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size_xxl
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_loose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_normal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_spacing_tight
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_tab_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_dark
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_light
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme_sepia
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_as_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_saved_for_work
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_settings_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_use_defaults
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal val BookFlow.label: StringResource get() = when (this) {
    BookFlow.PAGED -> Res.string.book_flow_paged
    BookFlow.SCROLL -> Res.string.book_flow_scroll
}

internal val BookFont.label: StringResource get() = when (this) {
    BookFont.SERIF -> Res.string.book_font_serif
    BookFont.SANS -> Res.string.book_font_sans
}

internal val BookTextSize.label: StringResource get() = when (this) {
    BookTextSize.XS -> Res.string.book_size_xs
    BookTextSize.S -> Res.string.book_size_s
    BookTextSize.M -> Res.string.book_size_m
    BookTextSize.L -> Res.string.book_size_l
    BookTextSize.XL -> Res.string.book_size_xl
    BookTextSize.XXL -> Res.string.book_size_xxl
}

internal val BookLineSpacing.label: StringResource get() = when (this) {
    BookLineSpacing.TIGHT -> Res.string.book_spacing_tight
    BookLineSpacing.NORMAL -> Res.string.book_spacing_normal
    BookLineSpacing.LOOSE -> Res.string.book_spacing_loose
}

internal val BookMargins.label: StringResource get() = when (this) {
    BookMargins.NARROW -> Res.string.book_margins_narrow
    BookMargins.NORMAL -> Res.string.book_margins_normal
    BookMargins.WIDE -> Res.string.book_margins_wide
}

internal val BookTheme.label: StringResource get() = when (this) {
    BookTheme.APP -> Res.string.book_theme_app
    BookTheme.LIGHT -> Res.string.book_theme_light
    BookTheme.SEPIA -> Res.string.book_theme_sepia
    BookTheme.DARK -> Res.string.book_theme_dark
}

private enum class BookSettingsTab(val title: StringResource) {
    TEXT(Res.string.book_tab_text),
    READING(Res.string.reader_tab_reading),
}

/** The book reader's settings (ADR 0124): every change is saved for this work, and Use defaults drops them (ADR 0104). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookSettingsSheet(library: Library, item: PlayItem, onShowZones: () -> Unit = {}, onDismiss: () -> Unit) {
    val seriesId = item.entry?.seriesId
    val overridden by remember(seriesId) { seriesId?.let { library.workReaderOverridden(item.source, it) } ?: flowOf(false) }.collectAsState(false)
    var tab by rememberSaveable { mutableStateOf(BookSettingsTab.TEXT) }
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
                    WorkChoice(library, item, BookFontPref, Res.string.book_font, null, BookFont.entries) { it.label }
                    TextSize(library, item)
                    WorkChoice(library, item, BookLineSpacingPref, Res.string.book_line_spacing, null, BookLineSpacing.entries) { it.label }
                    WorkChoice(library, item, BookMarginsPref, Res.string.book_margins, null, BookMargins.entries) { it.label }
                }

                BookSettingsTab.READING -> {
                    WorkChoice(library, item, BookFlowPref, Res.string.book_flow, null, BookFlow.entries) { it.label }
                    WorkChoice(library, item, BookThemePref, Res.string.book_theme, null, BookTheme.entries) { it.label }
                    WorkChoice(library, item, TapZonesPref, Res.string.reader_tap_zones, Res.string.reader_tap_zones_hint, TapZones.entries) { it.label }
                    ShowTapZonesButton {
                        onShowZones()
                        close()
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

// why: six sizes do not fit a segmented row on a phone, so the size is a stepped slider with its name beside the title
@Composable
private fun TextSize(library: Library, item: PlayItem) {
    val state = rememberReaderPref(library, BookTextSizePref, item)
    val sizes = BookTextSize.entries
    val name = stringResource(state.value.label)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.book_size), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = state.value.ordinal.toFloat(),
            onValueChange = { v -> sizes[v.roundToInt().coerceIn(0, sizes.lastIndex)].takeIf { it != state.value }?.let(state::set) },
            valueRange = 0f..sizes.lastIndex.toFloat(),
            steps = sizes.size - 2,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = name }.testTag("book-size"),
        )
    }
}
