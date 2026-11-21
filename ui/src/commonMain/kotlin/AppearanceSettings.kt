package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_MAX_GRID
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_MAX_LIST
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.core.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.core.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.core.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.core.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val LayoutScreen.label: StringResource
    get() = when (this) {
        LayoutScreen.FEED -> Res.string.appearance_screen_feed
        LayoutScreen.HISTORY -> Res.string.appearance_screen_history
        LayoutScreen.DOWNLOADS -> Res.string.appearance_screen_downloads
        LayoutScreen.BROWSE -> Res.string.appearance_screen_browse
        LayoutScreen.CHANNEL -> Res.string.appearance_screen_channel
        LayoutScreen.REMOTE_PLAYLIST -> Res.string.appearance_screen_remote_playlist
        LayoutScreen.PLAYLISTS -> Res.string.appearance_screen_playlists
        LayoutScreen.PLAYLIST -> Res.string.appearance_screen_playlist
        LayoutScreen.SUBSCRIPTIONS -> Res.string.appearance_screen_subscriptions
        LayoutScreen.GROUPS -> Res.string.appearance_screen_groups
    }

@Composable
internal fun AppearanceSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.THEME, shown) { ThemeRows(library) }
    Section(SettingsSection.LAYOUT, shown) {
        InterfaceRow(library)
        LibraryStartRow(library)
        if (LocalDesktop.current) CloseRow(library)
        SettingNote(stringResource(Res.string.appearance_layout_hint))
        LayoutScreen.entries.forEach { LayoutRow(library, it) }
    }
}

@Composable
private fun ThemeRows(library: Library) {
    val palette = rememberPref(library, ThemePalettePref)
    val mode = rememberPref(library, ThemeModePref)
    val highContrast = rememberPref(library, HighContrastPref).value
    if (highContrast) SettingNote(stringResource(Res.string.appearance_high_contrast_on))
    Box(Modifier.testTag("theme-palette")) {
        ChoiceRow(
            stringResource(Res.string.appearance_palette), stringResource(Res.string.appearance_palette_hint),
            listOf(ThemePalette.DYNAMIC to stringResource(Res.string.appearance_palette_dynamic), ThemePalette.TYBA to stringResource(Res.string.appearance_palette_tyba)),
            palette.value,
        ) { palette.set(it) }
    }
    Box(Modifier.testTag("theme-mode")) {
        ChoiceRow(
            stringResource(Res.string.appearance_mode), null,
            listOf(
                ThemeMode.SYSTEM to stringResource(Res.string.appearance_mode_system),
                ThemeMode.LIGHT to stringResource(Res.string.appearance_mode_light),
                ThemeMode.DARK to stringResource(Res.string.appearance_mode_dark),
            ),
            mode.value,
        ) { mode.set(it) }
    }
}

@Composable
private fun CloseRow(library: Library) {
    val minimizes = rememberPref(library, CloseMinimizesPref)
    val hint = if (LocalTray.current) Res.string.close_minimizes_tray_hint else Res.string.close_minimizes_hint
    Box(Modifier.testTag("close-minimizes")) { SwitchRow(stringResource(Res.string.close_minimizes), stringResource(hint), minimizes.value, onChange = minimizes::set) }
}

@Composable
private fun LibraryStartRow(library: Library) {
    val start = rememberPref(library, StartSectionPref)
    Box(Modifier.testTag("library-start")) {
        ChoiceRow(
            stringResource(Res.string.library_start), stringResource(Res.string.library_start_hint),
            LibrarySection.entries.map { it to stringResource(it.label) },
            start.value,
        ) { start.set(it) }
    }
}

@Composable
private fun InterfaceRow(library: Library) {
    val layout = rememberPref(library, UiLayoutPref)
    Box(Modifier.testTag("ui-layout")) {
        ChoiceRow(
            stringResource(Res.string.appearance_interface), stringResource(Res.string.appearance_interface_hint),
            listOf(
                UiLayout.AUTO to stringResource(Res.string.appearance_interface_auto),
                UiLayout.DESKTOP to stringResource(Res.string.appearance_interface_desktop),
                UiLayout.TABLET to stringResource(Res.string.appearance_interface_tablet),
                UiLayout.PHONE to stringResource(Res.string.appearance_interface_phone),
            ),
            layout.value,
        ) { layout.set(it) }
    }
}

@Composable
private fun LayoutRow(library: Library, screen: LayoutScreen) {
    val d by remember(screen) { library.density(screen) }.collectAsState(screen.default)
    val scope = rememberCoroutineScope()
    val set: (FeedDensity) -> Unit = { n -> scope.launch { library.setDensity(screen, n) } }
    // why: no window-width cap here (grill assumption); columnsFor already clamps a stored count that does not fit
    val counts = listOf<Int?>(null) + (1..(if (d.list) FEED_MAX_LIST else FEED_MAX_GRID))
    SettingRow(stringResource(screen.label), modifier = Modifier.testTag("layout-row-${screen.name}")) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            InlinePicker(
                "layout-mode-${screen.name}",
                listOf(false to stringResource(Res.string.layout_grid), true to stringResource(Res.string.layout_list)),
                d.list, { if (it) "list" else "grid" },
            ) { if (it != d.list) set(FeedDensity(list = it, columns = null)) }
            InlinePicker(
                "layout-columns-${screen.name}",
                counts.map { it to (if (it == null) stringResource(Res.string.layout_auto) else columnCount(it)) },
                d.columns, { it?.toString() ?: "auto" },
            ) { set(d.copy(columns = it)) }
        }
    }
}

@Composable
private fun <T> InlinePicker(tag: String, options: List<Pair<T, String>>, selected: T, key: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.DropdownList) { open = true }.testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    { Text(label) }, { open = false; onPick(value) },
                    Modifier.testTag("$tag-${key(value)}").semantics { this.selected = value == selected },
                    leadingIcon = { if (value == selected) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                )
            }
        }
    }
}

/** Appearance settings, searched from Settings. */
internal val AppearanceSearch = listOf(
    SettingEntry(SettingsSection.THEME, Res.string.appearance_palette, Res.string.appearance_palette_hint),
    SettingEntry(SettingsSection.THEME, Res.string.appearance_mode),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_interface, Res.string.appearance_interface_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.library_start, Res.string.library_start_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.close_minimizes, Res.string.close_minimizes_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_feed, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_history, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_downloads, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_browse, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_channel, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_remote_playlist, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_playlists, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_playlist, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_subscriptions, Res.string.appearance_layout_hint),
    SettingEntry(SettingsSection.LAYOUT, Res.string.appearance_screen_groups, Res.string.appearance_layout_hint),
)
