package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource) {
    PLAYBACK(Icons.Default.PlayCircle, Res.string.playback_title, Res.string.settings_playback_hint),
    APPEARANCE(Icons.Default.Palette, Res.string.appearance_title, Res.string.settings_appearance_hint),
    INTEGRATIONS(Icons.Default.Hub, Res.string.integrations_title, Res.string.settings_integrations_hint),
    DOWNLOADS(Icons.Default.Download, Res.string.downloads_title, Res.string.settings_downloads_hint),
    EXTENSIONS(Icons.Default.Extension, Res.string.ext_title, Res.string.settings_extensions_hint),
    DATA(Icons.Default.Storage, Res.string.data_title, Res.string.settings_data_hint),
    LANGUAGE(Icons.Default.Language, Res.string.lang_title, Res.string.settings_language_hint),
    ACCESSIBILITY(Icons.Default.AccessibilityNew, Res.string.a11y_title, Res.string.a11y_settings_hint),
    ABOUT(Icons.Default.Info, Res.string.about_title, Res.string.settings_about_hint);

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

/** One block of a category: its own page in a wide window, a headed part of the category's page on a phone. */
internal enum class SettingsSection(val category: SettingsCategory, val title: StringResource) {
    QUALITY(SettingsCategory.PLAYBACK, Res.string.player_quality),
    AUDIO(SettingsCategory.PLAYBACK, Res.string.player_audio_language),
    CAPTIONS(SettingsCategory.PLAYBACK, Res.string.player_subtitles),
    HISTORY(SettingsCategory.PLAYBACK, Res.string.history_title),
    GESTURES(SettingsCategory.PLAYBACK, Res.string.gestures_title),
    THEME(SettingsCategory.APPEARANCE, Res.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, Res.string.appearance_layout),
    SPONSORBLOCK(SettingsCategory.INTEGRATIONS, Res.string.sponsorblock_title),
    DEARROW(SettingsCategory.INTEGRATIONS, Res.string.dearrow_title),
    RYD(SettingsCategory.INTEGRATIONS, Res.string.ryd_title),
    ARCHIVE(SettingsCategory.DOWNLOADS, Res.string.downloads_section_archive),
    MANUAL(SettingsCategory.DOWNLOADS, Res.string.downloads_section_manual),
    LOCATION(SettingsCategory.DOWNLOADS, Res.string.dlset_location),
    REPOS(SettingsCategory.EXTENSIONS, Res.string.ext_repos_title),
    INSTALLED(SettingsCategory.EXTENSIONS, Res.string.ext_installed_title),
    SEARCH_KEYS(SettingsCategory.EXTENSIONS, Res.string.search_keys_title),
    AVAILABLE(SettingsCategory.EXTENSIONS, Res.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.EXTENSIONS, Res.string.ext_manual_section),
    SUBSCRIPTIONS(SettingsCategory.DATA, Res.string.data_section_subscriptions),
    BACKUP(SettingsCategory.DATA, Res.string.data_section_backup),
    LANGUAGE(SettingsCategory.LANGUAGE, Res.string.lang_title),
    ACCESSIBILITY(SettingsCategory.ACCESSIBILITY, Res.string.a11y_title),
    ABOUT(SettingsCategory.ABOUT, Res.string.about_title),
}

/** [section]'s rows: under a header when the whole category is [shown] (null), alone when it is the one shown. */
@Composable
internal fun Section(section: SettingsSection, shown: SettingsSection?, content: @Composable () -> Unit) {
    if (shown == null) {
        SectionHeader(stringResource(section.title))
        content()
    } else if (shown == section) content()
}

@Composable
private fun CategoryContent(library: Library, category: SettingsCategory, shown: SettingsSection?) = when (category) {
    SettingsCategory.PLAYBACK -> PlaybackSettings(library, shown)
    SettingsCategory.APPEARANCE -> AppearanceSettings(library, shown)
    SettingsCategory.INTEGRATIONS -> IntegrationsSettings(library, shown)
    SettingsCategory.DOWNLOADS -> DownloadSettings(library, shown)
    SettingsCategory.EXTENSIONS -> ExtensionSettings(library, shown)
    SettingsCategory.DATA -> DataSettings(library, shown)
    SettingsCategory.LANGUAGE -> LanguageSettings(library, shown)
    SettingsCategory.ACCESSIBILITY -> AccessibilitySettings(library, shown)
    SettingsCategory.ABOUT -> AboutSettings(shown)
}

/** [section] null: a phone lists the categories; a wide window shows the first section. A phone shows [section]'s whole category. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SettingsScreen(library: Library, section: SettingsSection?, onSection: (SettingsSection?) -> Unit, onBack: (() -> Unit)?) {
    val title = stringResource(Res.string.nav_settings)
    Column(Modifier.fillMaxSize()) {
        when {
            LocalShell.current.wide -> {
                val shown = section ?: SettingsSection.entries.first()
                AppBar(title, onBack)
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.width(Sizes.settingsNav).fillMaxHeight().verticalScroll(rememberScrollState()).padding(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        SettingsCategory.entries.forEach { c ->
                            val open = c == shown.category
                            val tint = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            NavigationDrawerItem(
                                label = { Text(stringResource(c.title), color = if (open) tint else Color.Unspecified) }, selected = false,
                                onClick = { if (!open) onSection(c.sections.first()) }, icon = { Icon(c.icon, null, tint = tint) },
                                modifier = Modifier.semantics { selected = open },
                            )
                            // why: only the open category's sections show, so the rail stays a short list of categories; a lone section would only repeat the category
                            if (open && c.sections.size > 1) c.sections.forEach { s ->
                                NavigationDrawerItem(
                                    label = { Text(stringResource(s.title)) }, selected = s == shown, onClick = { onSection(s) },
                                    modifier = Modifier.padding(start = SubEntryInset),
                                )
                            }
                        }
                    }
                    VerticalDivider()
                    SettingsPage(stringResource(shown.title)) { CategoryContent(library, shown.category, shown) }
                }
            }
            section == null -> {
                AppBar(title, onBack)
                SettingsPage {
                    SettingsCategory.entries.forEach { c ->
                        SettingRow(
                            stringResource(c.title), stringResource(c.hint), onClick = { onSection(c.sections.first()) },
                            leading = { Icon(c.icon, null, tint = MaterialTheme.colorScheme.primary) },
                        )
                    }
                }
            }
            else -> {
                BackHandler { onSection(null) }
                AppBar(stringResource(section.category.title), { onSection(null) })
                SettingsPage { CategoryContent(library, section.category, null) }
            }
        }
    }
}

// why: a section's label lines up with its category's label, past the 24dp icon and the item's 12dp gap
private val SubEntryInset = 36.dp

// why: controls that stretch across a 1400px window are hard to scan, so every settings page is one capped column, centred in the space it has
@Composable
internal fun SettingsPage(heading: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(vertical = Spacing.sm)) {
            if (heading != null) Text(
                heading, Modifier.semantics { heading() }.padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.xs),
                style = MaterialTheme.typography.titleLarge,
            )
            content()
        }
    }
}

@Composable
internal fun SettingRow(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(enabled, role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Box(Modifier.padding(end = Spacing.lg)) { leading() }
        Column(Modifier.weight(1f).padding(end = Spacing.lg)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

// why: an icon button pads its glyph by 12dp, so it shifts out to put the glyph on the gutter, where a text button's edge sits
internal val TrailingIcon = Modifier.offset(x = Spacing.md)

@Composable
internal fun SettingNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs), style = MaterialTheme.typography.bodyMedium, color = color)

@Composable
internal fun SwitchRow(title: String, hint: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(title, hint, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)) { Switch(checked, null) }

@Composable
internal fun <T> ChoiceRow(title: String, hint: String? = null, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, hint, onClick = { open = true }) {
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(options.firstOrNull { it.first == selected }?.second.orEmpty(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ScrollMenu(open, { open = false }, options.indexOfFirst { it.first == selected }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        { Text(label) }, { open = false; onPick(value) }, Modifier.semantics { this.selected = value == selected },
                        leadingIcon = { if (value == selected) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ActionRow(
    title: String,
    hint: String? = null,
    action: String,
    enabled: Boolean = true,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    onClick: () -> Unit,
) = SettingRow(title, hint) {
    if (secondary != null) TextButton(onSecondary, enabled = enabled) { Text(secondary) }
    OutlinedButton(onClick, enabled = enabled) { Text(action) }
}
