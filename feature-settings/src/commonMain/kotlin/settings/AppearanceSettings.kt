package io.gitlab.marcosfariasdev.tyba.sharedui.settings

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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_high_contrast_on
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_interface_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_interface_desktop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_interface_phone
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_interface_tablet
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_dark
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_light
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_mode_system
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_palette_dynamic
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_palette_tyba
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.close_minimizes_tray_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FEED_MAX_GRID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FEED_MAX_LIST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EpisodeBlockPresets
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupSizeRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalTray
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.columnCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_layout_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.close_minimizes_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_grid
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_list
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// why: named apart from LayoutScreen.setting, the pref key: a member beats an extension of the same name, so a `setting` here was never called and each row took the key as its title
private val LayoutScreen.catalogueEntry: Setting
    get() = when (this) {
        LayoutScreen.FEED -> Setting.appearanceScreenFeed
        LayoutScreen.FEED_COMICS -> Setting.appearanceScreenFeedComics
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

/** Appearance & accessibility › Theme. */
@Composable
fun ThemeSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.THEME, shown) { ThemeRows(model) }

/** Appearance & accessibility › Layout: the interface, the start section, closing the window, and each screen's layout. */
@Composable
fun LayoutSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.LAYOUT, shown) {
    InterfaceRow(model)
    LibraryStartRow(model)
    if (LocalDesktop.current) CloseRow(model)
    GroupSizeRow(Setting.seriesEpisodesPerGroup, model.prefs, EpisodeBlockPresets)
    SettingNote(stringResource(CoreRes.string.appearance_layout_hint))
    LayoutScreen.entries.forEach { LayoutRow(model, it) }
}

@Composable
private fun ThemeRows(model: SettingsModel) {
    val highContrast = rememberPref(model.prefs, HighContrastPref).value
    if (highContrast) SettingNote(stringResource(SettingsRes.string.appearance_high_contrast_on))
    Box(Modifier.testTag("theme-palette")) {
        ChoiceRow(
            Setting.appearancePalette,
            model.prefs,
            listOf(ThemePalette.DYNAMIC to stringResource(SettingsRes.string.appearance_palette_dynamic), ThemePalette.TYBA to stringResource(SettingsRes.string.appearance_palette_tyba)),
        )
    }
    Box(Modifier.testTag("theme-mode")) {
        ChoiceRow(
            Setting.appearanceMode,
            model.prefs,
            listOf(
                ThemeMode.SYSTEM to stringResource(SettingsRes.string.appearance_mode_system),
                ThemeMode.LIGHT to stringResource(SettingsRes.string.appearance_mode_light),
                ThemeMode.DARK to stringResource(SettingsRes.string.appearance_mode_dark),
            ),
        )
    }
}

@Composable
private fun CloseRow(model: SettingsModel) {
    val hint = if (LocalTray.current) SettingsRes.string.close_minimizes_tray_hint else CoreRes.string.close_minimizes_hint
    Box(Modifier.testTag("close-minimizes")) { SwitchRow(Setting.closeMinimizes, model.prefs, hint = stringResource(hint)) }
}

@Composable
private fun LibraryStartRow(model: SettingsModel) {
    Box(Modifier.testTag("library-start")) {
        ChoiceRow(
            Setting.libraryStart,
            model.prefs,
            LibrarySection.entries.map { it to stringResource(it.label) },
        )
    }
}

@Composable
private fun InterfaceRow(model: SettingsModel) {
    Box(Modifier.testTag("ui-layout")) {
        ChoiceRow(
            Setting.appearanceInterface,
            model.prefs,
            listOf(
                UiLayout.AUTO to stringResource(SettingsRes.string.appearance_interface_auto),
                UiLayout.DESKTOP to stringResource(SettingsRes.string.appearance_interface_desktop),
                UiLayout.TABLET to stringResource(SettingsRes.string.appearance_interface_tablet),
                UiLayout.PHONE to stringResource(SettingsRes.string.appearance_interface_phone),
            ),
        )
    }
}

@Composable
private fun LayoutRow(model: SettingsModel, screen: LayoutScreen) {
    val d = rememberDensity(model.prefs, screen)
    val scope = rememberCoroutineScope()
    val set: (FeedDensity) -> Unit = { n -> scope.launch { model.prefs.set(screen.pref, n) } }
    // why: no window-width cap here (grill assumption); columnsFor already clamps a stored count that does not fit
    val counts = listOf<Int?>(null) + (1..(if (d.list) FEED_MAX_LIST else FEED_MAX_GRID))
    SettingRow(screen.catalogueEntry, modifier = Modifier.testTag("layout-row-${screen.name}")) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            InlinePicker(
                "layout-mode-${screen.name}",
                listOf(false to stringResource(CoreRes.string.layout_grid), true to stringResource(CoreRes.string.layout_list)),
                d.list,
                { if (it) "list" else "grid" },
            ) { if (it != d.list) set(FeedDensity(list = it, columns = null)) }
            InlinePicker(
                "layout-columns-${screen.name}",
                counts.map { it to (if (it == null) stringResource(CoreRes.string.layout_auto) else columnCount(it)) },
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
