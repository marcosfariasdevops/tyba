package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.EpisodeBlockPresets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FEED_MAX_GRID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FEED_MAX_LIST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_high_contrast_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface_desktop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface_phone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface_tablet
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_layout_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode_dark
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode_light
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette_dynamic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette_tyba
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.close_minimizes_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.close_minimizes_tray_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.layout_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.layout_grid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.layout_list
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: named apart from LayoutScreen.setting, the pref key: a member beats an extension of the same name, so a `setting` here was never called and each row took the key as its title
private val LayoutScreen.catalogueEntry: Setting
    get() = when (this) {
        LayoutScreen.FEED -> Setting.appearanceScreenFeed
        LayoutScreen.HISTORY -> Setting.appearanceScreenHistory
        LayoutScreen.DOWNLOADS -> Setting.appearanceScreenDownloads
        LayoutScreen.BROWSE -> Setting.appearanceScreenBrowse
        LayoutScreen.CHANNEL -> Setting.appearanceScreenChannel
        LayoutScreen.REMOTE_PLAYLIST -> Setting.appearanceScreenRemotePlaylist
        LayoutScreen.PLAYLISTS -> Setting.appearanceScreenPlaylists
        LayoutScreen.PLAYLIST -> Setting.appearanceScreenPlaylist
        LayoutScreen.SUBSCRIPTIONS -> Setting.appearanceScreenSubscriptions
        LayoutScreen.GROUPS -> Setting.appearanceScreenGroups
        LayoutScreen.SERIES -> Setting.appearanceScreenSeries
        LayoutScreen.SEARCH -> Setting.appearanceScreenSearch
    }

@Composable
internal fun AppearanceSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.THEME, shown) { ThemeRows(library) }
    Section(SettingsSection.LAYOUT, shown) {
        InterfaceRow(library)
        LibraryStartRow(library)
        if (LocalDesktop.current) CloseRow(library)
        GroupSizeRow(Setting.seriesEpisodesPerGroup, library, EpisodeBlockPresets)
        SettingNote(stringResource(Res.string.appearance_layout_hint))
        LayoutScreen.entries.forEach { LayoutRow(library, it) }
    }
}

@Composable
private fun ThemeRows(library: Library) {
    val highContrast = rememberPref(library, HighContrastPref).value
    if (highContrast) SettingNote(stringResource(Res.string.appearance_high_contrast_on))
    Box(Modifier.testTag("theme-palette")) {
        ChoiceRow(
            Setting.appearancePalette,
            library,
            listOf(ThemePalette.DYNAMIC to stringResource(Res.string.appearance_palette_dynamic), ThemePalette.TYBA to stringResource(Res.string.appearance_palette_tyba)),
        )
    }
    Box(Modifier.testTag("theme-mode")) {
        ChoiceRow(
            Setting.appearanceMode,
            library,
            listOf(
                ThemeMode.SYSTEM to stringResource(Res.string.appearance_mode_system),
                ThemeMode.LIGHT to stringResource(Res.string.appearance_mode_light),
                ThemeMode.DARK to stringResource(Res.string.appearance_mode_dark),
            ),
        )
    }
}

@Composable
private fun CloseRow(library: Library) {
    val hint = if (LocalTray.current) Res.string.close_minimizes_tray_hint else Res.string.close_minimizes_hint
    Box(Modifier.testTag("close-minimizes")) { SwitchRow(Setting.closeMinimizes, library, hint = stringResource(hint)) }
}

@Composable
private fun LibraryStartRow(library: Library) {
    Box(Modifier.testTag("library-start")) {
        ChoiceRow(
            Setting.libraryStart,
            library,
            LibrarySection.entries.map { it to stringResource(it.label) },
        )
    }
}

@Composable
private fun InterfaceRow(library: Library) {
    Box(Modifier.testTag("ui-layout")) {
        ChoiceRow(
            Setting.appearanceInterface,
            library,
            listOf(
                UiLayout.AUTO to stringResource(Res.string.appearance_interface_auto),
                UiLayout.DESKTOP to stringResource(Res.string.appearance_interface_desktop),
                UiLayout.TABLET to stringResource(Res.string.appearance_interface_tablet),
                UiLayout.PHONE to stringResource(Res.string.appearance_interface_phone),
            ),
        )
    }
}

@Composable
private fun LayoutRow(library: Library, screen: LayoutScreen) {
    val d by remember(screen) { library.density(screen) }.collectAsState(screen.default)
    val scope = rememberCoroutineScope()
    val set: (FeedDensity) -> Unit = { n -> scope.launch { library.setDensity(screen, n) } }
    // why: no window-width cap here (grill assumption); columnsFor already clamps a stored count that does not fit
    val counts = listOf<Int?>(null) + (1..(if (d.list) FEED_MAX_LIST else FEED_MAX_GRID))
    SettingRow(screen.catalogueEntry, modifier = Modifier.testTag("layout-row-${screen.name}")) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            InlinePicker(
                "layout-mode-${screen.name}",
                listOf(false to stringResource(Res.string.layout_grid), true to stringResource(Res.string.layout_list)),
                d.list,
                { if (it) "list" else "grid" },
            ) { if (it != d.list) set(FeedDensity(list = it, columns = null)) }
            InlinePicker(
                "layout-columns-${screen.name}",
                counts.map { it to (if (it == null) stringResource(Res.string.layout_auto) else columnCount(it)) },
                d.columns,
                { it?.toString() ?: "auto" },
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
                    { Text(label) },
                    {
                        open = false
                        onPick(value)
                    },
                    Modifier.testTag("$tag-${key(value)}").semantics { this.selected = value == selected },
                    leadingIcon = { if (value == selected) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                )
            }
        }
    }
}
