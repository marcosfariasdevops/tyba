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
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImagePrefs
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.imagePrefs
import io.gitlab.marcosfariasdev.tyba.core.extension.setImageQuality
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_MAX_GRID
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_MAX_LIST
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.core.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.setUiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.uiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.highContrast
import io.gitlab.marcosfariasdev.tyba.core.library.setThemeMode
import io.gitlab.marcosfariasdev.tyba.core.library.setThemePalette
import io.gitlab.marcosfariasdev.tyba.core.library.themeMode
import io.gitlab.marcosfariasdev.tyba.core.library.themePalette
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
        SettingNote(stringResource(Res.string.appearance_layout_hint))
        LayoutScreen.entries.forEach { LayoutRow(library, it) }
    }
    Section(SettingsSection.IMAGES, shown) { ImageRows(library) }
}

private val ImageKind.title: StringResource
    get() = when (this) {
        ImageKind.THUMBNAIL -> Res.string.appearance_images_thumbnails
        ImageKind.AVATAR -> Res.string.appearance_images_avatars
        ImageKind.BANNER -> Res.string.appearance_images_banners
    }

@Composable
private fun ImageRows(library: Library) {
    val prefs by remember { library.imagePrefs() }.collectAsState(ImagePrefs())
    val scope = rememberCoroutineScope()
    SettingNote(stringResource(Res.string.appearance_images_hint))
    val labels = listOf(
        ImageQuality.LOW to stringResource(Res.string.appearance_quality_low),
        ImageQuality.MEDIUM to stringResource(Res.string.appearance_quality_medium),
        ImageQuality.HIGH to stringResource(Res.string.appearance_quality_high),
        ImageQuality.ORIGINAL to stringResource(Res.string.appearance_quality_original),
    )
    ImageKind.entries.forEach { kind ->
        Box(Modifier.testTag("image-quality-${kind.name}")) {
            ChoiceRow(stringResource(kind.title), null, labels, prefs[kind]) { scope.launch { library.setImageQuality(kind, it) } }
        }
    }
}

@Composable
private fun ThemeRows(library: Library) {
    val palette by remember { library.themePalette() }.collectAsState(ThemePalette.DYNAMIC)
    val mode by remember { library.themeMode() }.collectAsState(ThemeMode.SYSTEM)
    val highContrast by remember { library.highContrast() }.collectAsState(false)
    val scope = rememberCoroutineScope()
    if (highContrast) SettingNote(stringResource(Res.string.appearance_high_contrast_on))
    Box(Modifier.testTag("theme-palette")) {
        ChoiceRow(
            stringResource(Res.string.appearance_palette), stringResource(Res.string.appearance_palette_hint),
            listOf(ThemePalette.DYNAMIC to stringResource(Res.string.appearance_palette_dynamic), ThemePalette.TYBA to stringResource(Res.string.appearance_palette_tyba)),
            palette,
        ) { scope.launch { library.setThemePalette(it) } }
    }
    Box(Modifier.testTag("theme-mode")) {
        ChoiceRow(
            stringResource(Res.string.appearance_mode), null,
            listOf(
                ThemeMode.SYSTEM to stringResource(Res.string.appearance_mode_system),
                ThemeMode.LIGHT to stringResource(Res.string.appearance_mode_light),
                ThemeMode.DARK to stringResource(Res.string.appearance_mode_dark),
            ),
            mode,
        ) { scope.launch { library.setThemeMode(it) } }
    }
}

@Composable
private fun InterfaceRow(library: Library) {
    val layout by remember { library.uiLayout() }.collectAsState(UiLayout.AUTO)
    val scope = rememberCoroutineScope()
    Box(Modifier.testTag("ui-layout")) {
        ChoiceRow(
            stringResource(Res.string.appearance_interface), stringResource(Res.string.appearance_interface_hint),
            listOf(
                UiLayout.AUTO to stringResource(Res.string.appearance_interface_auto),
                UiLayout.DESKTOP to stringResource(Res.string.appearance_interface_desktop),
                UiLayout.TABLET to stringResource(Res.string.appearance_interface_tablet),
                UiLayout.PHONE to stringResource(Res.string.appearance_interface_phone),
            ),
            layout,
        ) { scope.launch { library.setUiLayout(it) } }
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
