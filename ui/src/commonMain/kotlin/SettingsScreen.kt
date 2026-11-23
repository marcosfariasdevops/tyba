package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The named heading a run of categories sits under, on the phone overview and in the wide side list; [ABOUT] has none, its category says it. */
internal enum class CategoryGroup(val title: StringResource?) {
    WATCHING(Res.string.settings_group_watching),
    LIBRARY(Res.string.settings_group_library),
    APP(Res.string.settings_group_app),
    ABOUT(null),
}

// why: the overview shows the categories in rounded groups, as Android 16's settings does; entries keep group order so the wide list matches
internal enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource, val group: CategoryGroup, val desktopOnly: Boolean = false) {
    PLAYBACK(Icons.Default.PlayCircle, Res.string.playback_title, Res.string.settings_playback_hint, CategoryGroup.WATCHING),
    LANGUAGE(Icons.Default.Translate, Res.string.lang_title, Res.string.settings_language_hint, CategoryGroup.WATCHING),
    DISTRACTIONS(Icons.Default.DoNotDisturbOn, Res.string.distractions_title, Res.string.settings_distractions_hint, CategoryGroup.WATCHING),
    INTEGRATIONS(Icons.Default.Hub, Res.string.integrations_title, Res.string.settings_integrations_hint, CategoryGroup.WATCHING),
    DATA(Icons.Default.Storage, Res.string.data_title, Res.string.settings_data_hint, CategoryGroup.LIBRARY),
    DOWNLOADS(Icons.Default.Download, Res.string.downloads_title, Res.string.settings_downloads_hint, CategoryGroup.LIBRARY),
    UPDATES(Icons.Default.Update, Res.string.updates_title, Res.string.settings_updates_hint, CategoryGroup.LIBRARY),
    EXTENSIONS(Icons.Default.Extension, Res.string.ext_title, Res.string.settings_extensions_hint, CategoryGroup.LIBRARY),
    APPEARANCE(Icons.Default.Palette, Res.string.appearance_title, Res.string.settings_appearance_hint, CategoryGroup.APP),
    ACCESSIBILITY(Icons.Default.AccessibilityNew, Res.string.a11y_title, Res.string.a11y_settings_hint, CategoryGroup.APP),
    DATA_SAVER(Icons.Default.DataSaverOn, Res.string.datasaver_title, Res.string.settings_datasaver_hint, CategoryGroup.APP),
    PRIVACY(Icons.Default.Lock, Res.string.privacy_title, Res.string.settings_privacy_hint, CategoryGroup.APP),
    DEVICES(Icons.Default.Devices, Res.string.devices_title, Res.string.settings_devices_hint, CategoryGroup.APP),
    SHORTCUTS(Icons.Default.Keyboard, Res.string.shortcuts_title, Res.string.settings_shortcuts_hint, CategoryGroup.APP, desktopOnly = true),
    ABOUT(Icons.Default.Info, Res.string.about_title, Res.string.settings_about_hint, CategoryGroup.ABOUT);

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

internal enum class SettingsSection(val category: SettingsCategory, val title: StringResource) {
    QUALITY(SettingsCategory.PLAYBACK, Res.string.player_quality),
    HISTORY(SettingsCategory.PLAYBACK, Res.string.history_title),
    GESTURES(SettingsCategory.PLAYBACK, Res.string.gestures_title),
    LINKS(SettingsCategory.PLAYBACK, Res.string.links_title),
    DISTRACTIONS(SettingsCategory.DISTRACTIONS, Res.string.distractions_title),
    THEME(SettingsCategory.APPEARANCE, Res.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, Res.string.appearance_layout),
    IMAGES(SettingsCategory.DATA_SAVER, Res.string.appearance_images),
    METERED(SettingsCategory.DATA_SAVER, Res.string.datasaver_metered),
    NOTIFICATIONS(SettingsCategory.UPDATES, Res.string.notify_section),
    UPDATES_SMART(SettingsCategory.UPDATES, Res.string.updates_section_smart),
    AUTOLOAD(SettingsCategory.UPDATES, Res.string.autoload_title),
    UPDATES_SOURCES(SettingsCategory.UPDATES, Res.string.updates_section_sources),
    SPONSORBLOCK(SettingsCategory.INTEGRATIONS, Res.string.sponsorblock_title),
    DEARROW(SettingsCategory.INTEGRATIONS, Res.string.dearrow_title),
    RYD(SettingsCategory.INTEGRATIONS, Res.string.ryd_title),
    ARCHIVE(SettingsCategory.DOWNLOADS, Res.string.downloads_section_archive),
    MANUAL(SettingsCategory.DOWNLOADS, Res.string.downloads_section_manual),
    LOCATION(SettingsCategory.DOWNLOADS, Res.string.dlset_location),
    // why: the first section of a category is the page that opens with it, so the entry page (the search trigger) comes first and each sub-page after it
    SEARCH_KEYS(SettingsCategory.EXTENSIONS, Res.string.search_keys_title),
    INSTALLED(SettingsCategory.EXTENSIONS, Res.string.ext_installed_title),
    SOURCE_ORDER(SettingsCategory.EXTENSIONS, Res.string.source_order_title),
    REPOS(SettingsCategory.EXTENSIONS, Res.string.ext_repos_title),
    AVAILABLE(SettingsCategory.EXTENSIONS, Res.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.EXTENSIONS, Res.string.ext_manual_section),
    SUBSCRIPTIONS(SettingsCategory.DATA, Res.string.data_section_subscriptions),
    BACKUP(SettingsCategory.DATA, Res.string.data_section_backup),
    THIS_DEVICE(SettingsCategory.DEVICES, Res.string.devices_section_this),
    PAIRED_DEVICES(SettingsCategory.DEVICES, Res.string.devices_section_paired),
    SYNC_DATA(SettingsCategory.DEVICES, Res.string.devices_section_data),
    CONNECTION(SettingsCategory.DEVICES, Res.string.devices_section_connection),
    APP_LOCK(SettingsCategory.PRIVACY, Res.string.lock_section),
    SEARCH_PRIVACY(SettingsCategory.PRIVACY, Res.string.privacy_search_section),
    NETWORK(SettingsCategory.PRIVACY, Res.string.net_section),
    LANGUAGE(SettingsCategory.LANGUAGE, Res.string.lang_title),
    AUDIO(SettingsCategory.LANGUAGE, Res.string.player_audio_language),
    CAPTIONS(SettingsCategory.LANGUAGE, Res.string.player_subtitles),
    TITLES(SettingsCategory.LANGUAGE, Res.string.lang_titles_section),
    ACCESSIBILITY(SettingsCategory.ACCESSIBILITY, Res.string.a11y_title),
    SHORTCUTS(SettingsCategory.SHORTCUTS, Res.string.shortcuts_title),
    ABOUT(SettingsCategory.ABOUT, Res.string.about_title),
}

/**
 * The page a category opens inside itself (an extension's page, a list under Extensions). On one pane the app bar shows its [title] and takes its back arrow, so the page leaves its own out; on two panes the page draws both.
 * why: the app bar's Back would otherwise leave the whole category from a page one level down.
 */
@Stable
internal class InnerPage {
    var title by mutableStateOf<String?>(null)
    var back by mutableStateOf<(() -> Unit)?>(null)
    var inAppBar by mutableStateOf(false)
}

internal val LocalInnerPage = staticCompositionLocalOf<InnerPage?> { null }

/** [section]'s rows: under a header when the whole category is [shown] (null), alone when it is the one shown. */
@Composable
internal fun Section(section: SettingsSection, shown: SettingsSection?, content: @Composable () -> Unit) {
    if (shown == null) {
        // why: a category with one section would only repeat the page's title
        if (section.category.sections.size > 1) SectionHeader(stringResource(section.title), GroupInset + Spacing.gutter, Setting.header(section)?.help?.let { stringResource(it) })
        SettingsGroup { content() }
    } else if (shown == section) SettingsGroup { content() }
}

private val LocalInGroup = staticCompositionLocalOf { false }
private val LocalGroupTiles = staticCompositionLocalOf<GroupTiles?> { null }

/** Where each tile of a [SettingsGroup] sits, so a tile knows whether it is the first, a middle one, the last or the only one. */
private class GroupTiles {
    val tops = mutableStateMapOf<Any, Float>()
}

/** Material's segmented shape: the group's outer corners large, the corners between tiles small; read when drawn, so it follows the tile's place. */
private class TileShape(val tiles: GroupTiles?, val key: Any, val outer: CornerBasedShape, val inner: CornerBasedShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val top = tiles?.tops?.get(key)
        val first = top != null && tiles.tops.values.none { it < top - 0.5f }
        val last = top != null && tiles.tops.values.none { it > top + 0.5f }
        val up = if (first) outer else inner
        val down = if (last) outer else inner
        return inner.copy(topStart = up.topStart, topEnd = up.topEnd, bottomStart = down.bottomStart, bottomEnd = down.bottomEnd).createOutline(size, layoutDirection, density)
    }
}

/** The segmented shape of this tile and the modifier that reports its place; outside a group a tile keeps the small corners and reports nothing. */
@Composable
private fun rememberTileShape(): Pair<Shape, Modifier> {
    val tiles = LocalGroupTiles.current
    val key = remember { Any() }
    val shapes = MaterialTheme.shapes
    val shape = remember(tiles, shapes) { TileShape(tiles, key, shapes.large, shapes.extraSmall) }
    if (tiles == null) return shapes.extraSmall to Modifier
    DisposableEffect(tiles, key) { onDispose { tiles.tops.remove(key) } }
    return shape to Modifier.onGloballyPositioned { tiles.tops[key] = it.positionInRoot().y }
}

// why: Android 16's settings (Material 3 Expressive segmented lists) put a group's rows in one rounded container, each row its own tile split by a 2dp gap
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).clip(MaterialTheme.shapes.large),
    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
) { CompositionLocalProvider(LocalInGroup provides true, LocalGroupTiles provides remember { GroupTiles() }) { content() } }

// why: the group clips the outer corners, so a tile rounds only its inner ones a little; outside a group a row stays flat
@Composable
internal fun Modifier.groupTile(): Modifier {
    if (!LocalInGroup.current) return this
    val (shape, place) = rememberTileShape()
    return fillMaxWidth().then(place).clip(shape).background(MaterialTheme.colorScheme.surfaceContainer, shape)
}

internal val GroupInset = Spacing.lg

@Composable
private fun CategoryContent(library: Library, category: SettingsCategory, shown: SettingsSection?, section: SettingsSection? = null) = when (category) {
    SettingsCategory.PLAYBACK -> PlaybackSettings(library, shown)
    SettingsCategory.DISTRACTIONS -> DistractionsSettings(library, shown)
    SettingsCategory.APPEARANCE -> AppearanceSettings(library, shown)
    SettingsCategory.DATA_SAVER -> DataSaverSettings(library, shown)
    SettingsCategory.UPDATES -> UpdatesSettings(library, shown)
    SettingsCategory.INTEGRATIONS -> IntegrationsSettings(library, shown)
    SettingsCategory.DOWNLOADS -> DownloadSettings(library, shown)
    SettingsCategory.EXTENSIONS -> ExtensionSettings(library, section)
    SettingsCategory.DATA -> DataSettings(library, shown)
    SettingsCategory.DEVICES -> DevicesSettings(library, shown)
    SettingsCategory.SHORTCUTS -> ShortcutsSettings(library, shown)
    SettingsCategory.PRIVACY -> PrivacySettings(library, shown)
    SettingsCategory.LANGUAGE -> LanguageSettings(library, shown)
    SettingsCategory.ACCESSIBILITY -> AccessibilitySettings(library, shown)
    SettingsCategory.ABOUT -> AboutSettings(shown)
}

// why: ADR 0046, Material's list-detail layout: the categories are the list pane and the picked category's page the detail pane; a one-pane window shows one of them and Back returns from the page to the list
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SettingsScreen(library: Library, section: SettingsSection?, onSection: (SettingsSection?) -> Unit, onBack: (() -> Unit)?) {
    val title = stringResource(Res.string.nav_settings)
    val search = rememberBarSearch()
    val scroll = rememberBarScroll(BarKind.Search)
    val window = LocalShell.current.window
    val margin = window.windowMargin
    val focus = remember { SettingFocus() }
    val inner = remember { InnerPage() }
    // why: remapping keys is a desktop feature, so a phone neither lists the category nor finds its rows
    val desktop = LocalDesktop.current
    val categories = SettingsCategory.entries.filter { desktop || !it.desktopOnly }
    val pick = { hit: SettingText ->
        search.close()
        focus.target = hit.setting
        onSection(hit.setting.section)
    }
    // why: a result whose row is not on the page (a section with no row of its own) would keep the target until the next page that has a row of that title
    focus.target?.let { target -> LaunchedEffect(target) { delay(4_000); if (focus.target === target) focus.target = null } }

    val searchSpec = search.spec(stringResource(Res.string.settings_search), fieldModifier = Modifier.testTag("settings-search"), clearOnCollapse = true) {
        // why: the results are this view's content, a list of rows to pick from, so it scrolls like a page
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = (margin - GroupInset).coerceAtLeast(0.dp), vertical = Spacing.sm)) {
            SettingsSearchResults(search.query, pick)
        }
    }
    val directive = calculatePaneScaffoldDirective(window)
    val multiPane = directive.maxHorizontalPartitions > 1
    inner.inAppBar = !multiPane
    val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>(scaffoldDirective = directive)
    val scope = rememberCoroutineScope()
    val pageBack: () -> Unit = { scope.launch { navigator.navigateBack() } }
    // why: the page being left stays on screen while its pane animates out, instead of flashing the first category
    val lastSection = remember { mutableStateOf(SettingsSection.entries.first()) }
    if (section != null) lastSection.value = section
    // why: with no category chosen yet two panes show the first one, as Android's own settings do, rather than an empty page; one pane shows the list
    val category = (section ?: if (multiPane) SettingsSection.entries.first() else lastSection.value).category
    // why: the app owns which category is open (deep links, restore), so the navigator follows it, and a Back that Material handles is passed on to it
    LaunchedEffect(section != null) {
        val onPage = navigator.currentDestination?.pane == ListDetailPaneScaffoldRole.Detail
        if (section != null && !onPage) navigator.navigateTo(ListDetailPaneScaffoldRole.Detail)
        else if (section == null && onPage) navigator.navigateBack()
    }
    LaunchedEffect(navigator) {
        var was = navigator.currentDestination?.pane
        snapshotFlow { navigator.currentDestination?.pane }.collect { now ->
            if (was == ListDetailPaneScaffoldRole.Detail && now == ListDetailPaneScaffoldRole.List) onSection(null)
            was = now
        }
    }
    BackHandler(enabled = navigator.canNavigateBack()) { pageBack() }

    CompositionLocalProvider(LocalSettingFocus provides focus, LocalInnerPage provides inner) { Column(Modifier.fillMaxSize().barScroll(scroll)) {
        // why: on two panes the bar spans both, holding the search whose results open over the page; on one pane the list pane has the bar
        if (multiPane) AppBar(title, onBack, search = searchSpec, scroll = scroll)
        ListDetailPaneScaffold(
            directive = directive,
            scaffoldState = navigator.scaffoldState,
            listPane = {
                AnimatedPane(
                    Modifier.testTag("settings-list-pane").then(if (multiPane) Modifier.preferredWidth(Sizes.settingsNav) else Modifier),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        if (!multiPane) AppBar(title, onBack, search = searchSpec, scroll = scroll)
                        if (multiPane) CategoryList(categories, category, Modifier.padding(start = margin - Spacing.md, end = Spacing.sm)) { c ->
                            if (c != category) onSection(c.sections.first())
                        } else SettingsPage {
                            CategoryGroup.entries.forEach { group ->
                                group.title?.let { SectionHeader(stringResource(it), GroupInset + Spacing.gutter) }
                                SettingsGroup(Modifier.padding(vertical = Spacing.sm)) {
                                    categories.filter { it.group == group }.forEach { c ->
                                        SettingRow(stringResource(c.title), stringResource(c.hint), onClick = { onSection(c.sections.first()) }, leading = { CategoryIcon(c.icon) })
                                    }
                                }
                            }
                        }
                    }
                }
            },
            detailPane = {
                AnimatedPane(Modifier.testTag("settings-detail-pane")) {
                    if (multiPane) {
                        // why: the page sits in its own rounded pane, as Android 16's and Mihon's list-detail settings do
                        Box(
                            Modifier.fillMaxSize().padding(end = margin, bottom = Spacing.md)
                                .clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            SettingsPage(stringResource(category.title)) { CategoryContent(library, category, null, section) }
                        }
                    } else Column(Modifier.fillMaxSize()) {
                        AppBar(inner.title ?: stringResource(category.title), inner.back ?: pageBack)
                        SettingsPage { CategoryContent(library, category, null, section) }
                    }
                }
            },
            paneExpansionState = rememberPaneExpansionState(keyProvider = navigator.scaffoldValue, anchors = SettingsPaneAnchors),
            paneExpansionDragHandle = { state ->
                val interaction = remember { MutableInteractionSource() }
                VerticalDragHandle(
                    Modifier.paneExpansionDraggable(state, LocalMinimumInteractiveComponentSize.current, interaction).testTag("settings-pane-handle"),
                    interactionSource = interaction,
                )
            },
        )
    } }
}

// why: the list pane's width snaps to narrow, its default, or wide
private val SettingsPaneAnchors = listOf(
    PaneExpansionAnchor.Offset.fromStart(Sizes.settingsNav - 60.dp),
    PaneExpansionAnchor.Offset.fromStart(Sizes.settingsNav),
    PaneExpansionAnchor.Offset.fromStart(Sizes.settingsNav + 80.dp),
)

@Composable
private fun CategoryList(categories: List<SettingsCategory>, picked: SettingsCategory, modifier: Modifier, onPick: (SettingsCategory) -> Unit) = Column(
    modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = Spacing.lg).selectableGroup(),
) {
    CategoryGroup.entries.forEach { group ->
        // why: not a heading, so a screen reader meets the categories, not four extra headings, in the list
        group.title?.let {
            Text(
                stringResource(it), Modifier.padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.xs),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
        }
        categories.filter { it.group == group }.forEach { c -> CategoryItem(c, c == picked, hintLines = 2) { onPick(c) } }
    }
}

// why: Android 16's settings overview sets each category's icon in a tonal circle; the picked one in the side list fills it with the primary colour
@Composable
private fun CategoryIcon(icon: ImageVector, selected: Boolean = false) = Box(
    Modifier.size(40.dp).background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer, CircleShape),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer) }

// why: the hint under each category says what it holds, so a setting is found from the list without opening every category
@Composable
private fun CategoryItem(category: SettingsCategory, selected: Boolean, hintLines: Int, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(stringResource(category.title)) },
    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).selectable(selected, role = Role.Tab, onClick = onClick),
    supportingContent = { Text(stringResource(category.hint), maxLines = hintLines, overflow = TextOverflow.Ellipsis) },
    leadingContent = { CategoryIcon(category.icon, selected) },
    colors = ListItemDefaults.colors(containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
)

// why: controls that stretch across a 1400px window are hard to scan, so every settings page is one capped column, centred in the space it has
@Composable
internal fun SettingsPage(heading: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        // why: the window's margin (16dp compact, 24dp from medium) is where a group's edge sits; a group already insets itself by GroupInset
        val inset = (LocalShell.current.window.windowMargin - GroupInset).coerceAtLeast(0.dp)
        Column(Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(start = inset, end = inset, top = Spacing.sm, bottom = Spacing.xl)) {
            if (heading != null) Text(
                heading, Modifier.semantics { heading() }.padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.xs),
                style = MaterialTheme.typography.titleLarge,
            )
            content()
        }
    }
}

/** A row for something that is not a setting of its own (an item of a list, a status); a setting's row is written from its [Setting]. */
@Composable
internal fun SettingRow(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, null, modifier, onClick, enabled, leading, trailing)

/** The row of [setting], titled and hinted from it; [hint] replaces its hint where the row shows a value instead. */
@Composable
internal fun SettingRow(
    setting: Setting,
    hint: String? = settingHint(setting),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(stringResource(setting.title), hint, setting, modifier, onClick, enabled, leading, trailing)

private class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit)

@Composable
private fun settingHint(setting: Setting): String? = setting.hint?.let { stringResource(it) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowTile(
    title: String,
    hint: String?,
    setting: Setting?,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    enabled: Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: @Composable RowScope.() -> Unit,
    toggle: Toggle? = null,
) {
    val focus = LocalSettingFocus.current
    val target = focus.target
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val flashColor = MaterialTheme.colorScheme.primary
    // why: a picked search result lands on its row: scrolled into view, then a tint that fades
    if (target != null && target.id == setting?.id) LaunchedEffect(target) {
        requester.bringIntoView()
        flash.snapTo(1f)
        delay(600)
        flash.animateTo(0f, tween(1_200))
        if (focus.target === target) focus.target = null
    }
    val inGroup = LocalInGroup.current
    val (tileShape, place) = rememberTileShape()
    val base = if (inGroup) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
    val colors = ListItemDefaults.colors(containerColor = flashColor.copy(alpha = 0.28f * flash.value).compositeOver(base))
    // why: Material draws disabled content at 38% of its colour; a row with no click of its own has no enabled state to do it, and a switch row is static to Material
    val dim = if (enabled || onClick != null) Modifier else Modifier.alpha(0.38f)
    val headline: @Composable () -> Unit = {
        val help = setting?.help
        if (help == null) Text(title)
        else Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false))
            HelpButton(title, stringResource(help), Modifier.padding(start = Spacing.xs))
        }
    }
    val supporting: (@Composable () -> Unit)? = hint?.let { { Text(it) } }
    val trail: (@Composable () -> Unit)? = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) }
    val lead = leading
    val row = Modifier.bringIntoViewRequester(requester).then(place).then(modifier).fillMaxWidth().then(dim)
    val padding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md)
    val segmented = ListItemDefaults.segmentedColors(containerColor = colors.containerColor)
    val shapes = ListItemDefaults.shapes(shape = tileShape)
    when {
        // why: Material's checked list item announces a checkbox, a settings switch row is a switch
        toggle != null -> ListItem(
            headline, row.then(if (inGroup) Modifier.clip(tileShape) else Modifier)
                .toggleable(toggle.checked, enabled, role = Role.Switch, onValueChange = toggle.onChange),
            supportingContent = supporting, leadingContent = lead, trailingContent = trail, colors = colors,
        )
        onClick != null && inGroup -> SegmentedListItem(onClick, shapes, row, enabled, colors = segmented, leadingContent = lead, trailingContent = trail, supportingContent = supporting, contentPadding = padding, content = headline)
        onClick != null -> ListItem(onClick, row, enabled, shapes = shapes, leadingContent = lead, trailingContent = trail, supportingContent = supporting, colors = colors, contentPadding = padding, content = headline)
        else -> ListItem(headline, row.then(if (inGroup) Modifier.clip(tileShape) else Modifier), supportingContent = supporting, leadingContent = lead, trailingContent = trail, colors = colors)
    }
}

// why: an icon button pads its glyph by 12dp, so it shifts out to put the glyph on the gutter, where a text button's edge sits
internal val TrailingIcon = Modifier.offset(x = Spacing.md)

@Composable
internal fun SettingNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = color)

/** A switch that is not a setting of its own (a field of a dialog or an editor). */
@Composable
internal fun SwitchRow(title: String, hint: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    RowTile(title, hint, null, Modifier, null, enabled, null, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange))

@Composable
internal fun SwitchRow(setting: Setting, checked: Boolean, enabled: Boolean = true, hint: String? = settingHint(setting), onChange: (Boolean) -> Unit) =
    RowTile(stringResource(setting.title), hint, setting, Modifier, null, enabled, null, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange))

/** The switch of a [setting] that carries a boolean [Setting.pref]: it shows the stored value from the first frame and writes it on a toggle. */
@Composable
internal fun SwitchRow(setting: Setting, library: Library, enabled: Boolean = true, hint: String? = settingHint(setting)) {
    val pref = rememberPref(library, setting.prefOf<Boolean>())
    SwitchRow(setting, pref.value, enabled, hint, pref::set)
}

/** The choice of a [setting] that carries a [Setting.pref] of type [T], among [options]. */
@Composable
internal fun <T> ChoiceRow(setting: Setting, library: Library, options: List<Pair<T, String>>, enabled: Boolean = true, hint: String? = settingHint(setting)) {
    val pref = rememberPref(library, setting.prefOf<T>())
    ChoiceRow(setting, options, pref.value, enabled, hint, pref::set)
}

// why: Android's single-choice setting shows the current value as the row's status and offers the choices as radio buttons in a dialog; [hint] explains them there
@Composable
internal fun <T> ChoiceRow(setting: Setting, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, hint: String? = settingHint(setting), onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) ChoiceDialog(stringResource(setting.title), hint, options, selected, { open = false }) { open = false; onPick(it) }
}

/** A choice that is not a setting of its own, one of a list of rows whose titles are computed. */
@Composable
internal fun <T> ChoiceRow(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) ChoiceDialog(title, hint, options, selected, { open = false }) { open = false; onPick(it) }
}

@Composable
private fun <T> ChoiceDialog(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, onDismiss: () -> Unit, onPick: (T) -> Unit) {
    // why: a long list opened at its top hides the current pick; two rows above it stay visible for context
    val list = rememberLazyListState((options.indexOfFirst { it.first == selected } - 2).coerceAtLeast(0))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, Modifier.semantics { heading() }) },
        text = {
            Column {
                if (hint != null) Text(hint, Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.selectableGroup(), list) {
                    items(options) { (value, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).selectable(value == selected, role = Role.RadioButton) { onPick(value) },
                            leadingContent = { RadioButton(value == selected, null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

/** An action that is not a setting of its own, on an item of a list. */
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

@Composable
internal fun ActionRow(
    setting: Setting,
    action: String,
    enabled: Boolean = true,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    hint: String? = settingHint(setting),
    onClick: () -> Unit,
) = SettingRow(setting, hint) {
    if (secondary != null) TextButton(onSecondary, enabled = enabled) { Text(secondary) }
    OutlinedButton(onClick, enabled = enabled) { Text(action) }
}
