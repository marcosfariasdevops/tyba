package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.listDetailTwoPane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.DevicesEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.DevicesSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.DevicesUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.DevicesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.PairingViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionSettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.lock.LockUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_backup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_metered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_connection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_location
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section_archive
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section_manual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_available_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_reading_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_titles_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_wireguard_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_section_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_display
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_about_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_appearance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_appearance_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_content_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_data_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_devices
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_library_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_privacy_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_reading_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_sources_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_watching
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_watching_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_devices_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_pages_integrations
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_app_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_rating
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_shortcuts_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_section_smart
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The rounded groups the categories sit in, on the phone overview and in the wide side list; docs/ui.md: they have no titles, each category names its intent. */
internal enum class CategoryGroup { CONTENT, DATA, APP, ABOUT }

// why: docs/ui.md, one category per thing the user wants to do; entries keep list order, so the overview and the side list match. [pagesTitle] heads the tiles of the sections that are pages of their own
internal enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource, val group: CategoryGroup, val pagesTitle: StringResource? = null) {
    WATCHING(Icons.Default.PlayCircle, Res.string.settings_cat_watching, Res.string.settings_cat_watching_hint, CategoryGroup.CONTENT, Res.string.settings_pages_integrations),
    READING(Icons.AutoMirrored.Filled.MenuBook, Res.string.settings_cat_reading, Res.string.settings_cat_reading_hint, CategoryGroup.CONTENT),
    LIBRARY(Icons.Default.VideoLibrary, Res.string.settings_cat_library, Res.string.settings_cat_library_hint, CategoryGroup.CONTENT),
    CONTENT(Icons.Default.FilterAlt, Res.string.settings_cat_content, Res.string.settings_cat_content_hint, CategoryGroup.CONTENT),
    DATA(Icons.Default.Download, Res.string.settings_cat_data, Res.string.settings_cat_data_hint, CategoryGroup.DATA),
    SOURCES(Icons.Default.Extension, Res.string.settings_cat_sources, Res.string.settings_cat_sources_hint, CategoryGroup.DATA),
    DEVICES(Icons.Default.Devices, Res.string.settings_cat_devices, Res.string.settings_devices_hint, CategoryGroup.DATA),
    PRIVACY(Icons.Default.Lock, Res.string.settings_cat_privacy, Res.string.settings_cat_privacy_hint, CategoryGroup.APP),
    APPEARANCE(Icons.Default.Palette, Res.string.settings_cat_appearance, Res.string.settings_cat_appearance_hint, CategoryGroup.APP),
    ABOUT(Icons.Default.Info, Res.string.about_title, Res.string.settings_about_hint, CategoryGroup.ABOUT),
    ;

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

/** What makes a section a page of its own: the [icon] and [hint] of the tile on its category's page that opens it (docs/ui.md). */
internal class SectionPage(val icon: ImageVector, val hint: StringResource)

/**
 * A run of rows under a header on its category's page, or with a [page] a tile there that opens it in place. A [desktopOnly] section is neither drawn nor searched on Android.
 * why: the open section is saved by its name (App), so a section keeps its name when it moves to another category.
 */
internal enum class SettingsSection(val category: SettingsCategory, val title: StringResource, val page: SectionPage? = null, val desktopOnly: Boolean = false) {
    QUALITY(SettingsCategory.WATCHING, Res.string.playback_title),
    AUDIO(SettingsCategory.WATCHING, Res.string.player_audio_language),
    CAPTIONS(SettingsCategory.WATCHING, Res.string.player_subtitles),
    GESTURES(SettingsCategory.WATCHING, Res.string.gestures_title),
    LINKS(SettingsCategory.WATCHING, Res.string.links_title),
    SPONSORBLOCK(SettingsCategory.WATCHING, Res.string.sponsorblock_title, SectionPage(Icons.Default.FastForward, Res.string.sponsorblock_enable_hint)),
    DEARROW(SettingsCategory.WATCHING, Res.string.dearrow_title, SectionPage(Icons.Default.AutoFixHigh, Res.string.dearrow_enable_hint)),
    RYD(SettingsCategory.WATCHING, Res.string.ryd_title, SectionPage(Icons.Default.ThumbDown, Res.string.ryd_enable_hint)),
    ANISKIP(SettingsCategory.WATCHING, Res.string.aniskip_title, SectionPage(Icons.Default.SkipNext, Res.string.aniskip_enable_hint)),
    READER_READING(SettingsCategory.READING, Res.string.reader_tab_reading),
    READER_LAYOUT(SettingsCategory.READING, Res.string.reader_tab_layout),
    READER_DISPLAY(SettingsCategory.READING, Res.string.reader_tab_display),
    READER_BOOKS(SettingsCategory.READING, Res.string.reader_section_books),
    SUBSCRIPTIONS(SettingsCategory.LIBRARY, Res.string.data_section_subscriptions),
    FEED(SettingsCategory.LIBRARY, Res.string.nav_feed),
    NOTIFICATIONS(SettingsCategory.LIBRARY, Res.string.notify_section),
    UPDATES_SMART(SettingsCategory.LIBRARY, Res.string.updates_section_smart),
    AUTOLOAD(SettingsCategory.LIBRARY, Res.string.autoload_title),
    HISTORY(SettingsCategory.LIBRARY, Res.string.history_title),
    TRACKERS(SettingsCategory.LIBRARY, Res.string.tracking_title),
    RATING(SettingsCategory.CONTENT, Res.string.settings_section_rating),
    READING(SettingsCategory.CONTENT, Res.string.lang_reading_section),
    TITLES(SettingsCategory.CONTENT, Res.string.lang_titles_section),
    DISTRACTIONS(SettingsCategory.CONTENT, Res.string.settings_section_hide),
    ARCHIVE(SettingsCategory.DATA, Res.string.downloads_section_archive),
    MANUAL(SettingsCategory.DATA, Res.string.downloads_section_manual),
    CHAPTERS(SettingsCategory.DATA, Res.string.dlset_chapters),
    LOCATION(SettingsCategory.DATA, Res.string.dlset_location),
    IMAGES(SettingsCategory.DATA, Res.string.appearance_images),
    METERED(SettingsCategory.DATA, Res.string.datasaver_metered),
    BACKUP(SettingsCategory.DATA, Res.string.data_section_backup),

    // why: the first section of a category is the page that opens with it, so the entry page (the search trigger) comes first and each sub-page after it
    SEARCH_KEYS(SettingsCategory.SOURCES, Res.string.search_keys_title),
    INSTALLED(SettingsCategory.SOURCES, Res.string.ext_installed_title),
    SOURCE_ORDER(SettingsCategory.SOURCES, Res.string.source_order_title),
    REPOS(SettingsCategory.SOURCES, Res.string.ext_repos_title),
    AVAILABLE(SettingsCategory.SOURCES, Res.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.SOURCES, Res.string.ext_manual_section),
    THIS_DEVICE(SettingsCategory.DEVICES, Res.string.devices_section_this),
    PAIRED_DEVICES(SettingsCategory.DEVICES, Res.string.devices_section_paired),
    SYNC_DATA(SettingsCategory.DEVICES, Res.string.devices_section_data),
    CONNECTION(SettingsCategory.DEVICES, Res.string.devices_section_connection),
    APP_LOCK(SettingsCategory.PRIVACY, Res.string.lock_section),
    SEARCH_PRIVACY(SettingsCategory.PRIVACY, Res.string.privacy_search_section),
    NETWORK(SettingsCategory.PRIVACY, Res.string.net_section),
    WIREGUARD(SettingsCategory.PRIVACY, Res.string.net_wireguard_title),
    THEME(SettingsCategory.APPEARANCE, Res.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, Res.string.appearance_layout),
    LANGUAGE(SettingsCategory.APPEARANCE, Res.string.settings_section_app_language),
    ACCESSIBILITY(SettingsCategory.APPEARANCE, Res.string.a11y_title),
    SHORTCUTS(SettingsCategory.APPEARANCE, Res.string.shortcuts_title, SectionPage(Icons.Default.Keyboard, Res.string.settings_shortcuts_hint), desktopOnly = true),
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
    if (shown != null && shown != section) return
    if (shown == null) {
        val focus = LocalSettingFocus.current
        val requester = remember { BringIntoViewRequester() }
        // why: a link that names this section (Navigator.openSettings) lands on its header, scrolled to the top of the page
        if (focus.section == section) {
            LaunchedEffect(section) {
                requester.bringIntoView(Rect(0f, 0f, 1f, LAND_HEIGHT))
                focus.section = null
            }
        }
        Box(Modifier.bringIntoViewRequester(requester)) {
            // why: a category with one section would only repeat the page's title
            if (section.category.sections.size > 1) SectionHeader(stringResource(section.title), GroupInset + Spacing.gutter, Setting.header(section)?.help?.let { stringResource(it) })
        }
    }
    SettingsGroup { content() }
}

// why: a rectangle taller than any page, so bringing it into view puts its top at the top of the page rather than its bottom at the bottom
private const val LAND_HEIGHT = 100_000f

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

// why: a category whose sections share one page of state (the reader defaults, Sources, Devices, Privacy, About) draws itself; the others are a run of sections (docs/ui.md)
@Composable
private fun CategoryContent(
    model: SettingsModel,
    category: SettingsCategory,
    section: SettingsSection?,
    lock: LockUi?,
    devices: DevicesUiState,
    devicesEvents: DevicesEvents,
    pairing: @Composable () -> PairingUiState,
    pairingEvents: PairingEvents,
) = when (category) {
    SettingsCategory.READING -> ReaderDefaultsSettings(model, null)
    SettingsCategory.SOURCES -> ExtensionSettingsScreen(section)
    SettingsCategory.DEVICES -> DevicesSettings(devices, devicesEvents, pairing, pairingEvents, null)
    SettingsCategory.PRIVACY -> PrivacySettings(model, lock, null, section)
    SettingsCategory.ABOUT -> AboutSettings(null)
    SettingsCategory.WATCHING, SettingsCategory.LIBRARY, SettingsCategory.CONTENT, SettingsCategory.DATA, SettingsCategory.APPEARANCE -> SectionsPage(model, category, section)
}

// why: ADR 0014, Material's list-detail layout: the categories are the list pane and the picked category's page the detail pane; a one-pane window shows one of them and Back returns from the page to the list
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    section: SettingsSection?,
    onSection: (SettingsSection?) -> Unit,
    onBack: (() -> Unit)?,
    lock: LockUi?,
    onJoinWatch: () -> Unit,
    settingsViewModel: SettingsViewModel = koinViewModel(),
    devicesViewModel: DevicesViewModel = koinViewModel(),
    pairingViewModel: PairingViewModel = koinViewModel(),
) {
    val model = settingsViewModel.model
    val title = stringResource(Res.string.nav_settings)
    val devices by devicesViewModel.uiState.collectAsStateWithLifecycle()
    // why: collected by the dialog that reads it, so nothing runs for the pairing flow while no dialog is open
    val pairing: @Composable () -> PairingUiState = { pairingViewModel.uiState.collectAsStateWithLifecycle().value }
    val devicesEvents = remember(devicesViewModel, onJoinWatch) {
        DevicesEvents(
            devicesViewModel::setSyncOn,
            devicesViewModel::setPaused,
            devicesViewModel::rename,
            devicesViewModel::syncNow,
            devicesViewModel::setReachable,
            devicesViewModel::setPolicy,
            devicesViewModel::setWifiNetworks,
            devicesViewModel::setVpn,
            devicesViewModel::setRelay,
            devicesViewModel::setSyncType,
            devicesViewModel::openDevice,
            devicesViewModel::closeDevice,
            devicesViewModel::checkDevice,
            devicesViewModel::setAddress,
            devicesViewModel::removeDevice,
            devicesViewModel::restore,
            devicesViewModel::discard,
            onJoinWatch,
        )
    }
    val search = rememberBarSearch()
    var armed by remember { mutableStateOf(false) }
    val searchOpen = search.state.targetValue == SearchBarValue.Expanded
    DisposableEffect(searchOpen) {
        if (!searchOpen) armed = false
        onDispose {}
    }
    // why: Android hands focus to the first focusable node when the screen appears, which is this field; only a tap (or the expanded view) may focus it
    val searchField = Modifier.testTag("settings-search")
        .focusProperties { canFocus = armed || searchOpen }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                armed = true
            }
        }
    val scroll = rememberBarScroll(BarKind.Search)
    val window = LocalShell.current.window
    val margin = window.windowMargin
    val focus = remember { SettingFocus() }
    val inner = remember { InnerPage() }
    // why: a link that names a section other than its category's first (Navigator.openSettings(section)) lands on its header; a search hit lands on its row instead
    LaunchedEffect(section) {
        if (section != null && focus.target == null && section.page == null && section != section.category.sections.first()) {
            focus.section = section
            delay(4_000)
            if (focus.section == section) focus.section = null
        }
    }
    val categories = SettingsCategory.entries
    val pick = { hit: SettingText ->
        search.close()
        focus.target = hit.setting
        onSection(hit.setting.section)
    }
    // why: a result whose row is not on the page (a section with no row of its own) would keep the target until the next page that has a row of that title
    focus.target?.let { target ->
        LaunchedEffect(target) {
            delay(4_000)
            if (focus.target === target) focus.target = null
        }
    }

    val searchSpec = search.spec(stringResource(Res.string.settings_search), fieldModifier = searchField, clearOnCollapse = true) {
        // why: the results are this view's content, a list of rows to pick from, so it scrolls like a page
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = (margin - GroupInset).coerceAtLeast(0.dp), vertical = Spacing.sm)) {
            SettingsSearchResults(search.query, pick)
        }
    }
    val multiPane = listDetailTwoPane(window)
    inner.inAppBar = !multiPane

    CompositionLocalProvider(LocalSettingFocus provides focus, LocalInnerPage provides inner) {
        // why: on one pane the search bar is only in the list pane, so only that pane drives its scroll; a page above it would hand the bar every drag it never laid out to absorb
        Column(Modifier.fillMaxSize().barScroll(scroll.takeIf { multiPane })) {
            // why: on two panes the bar spans both, holding the search whose results open over the page; on one pane the list pane has the bar
            if (multiPane) {
                AppBar(title, onBack, search = searchSpec, scroll = scroll)
                // why: the panes start as far under the search bar as the Feed's chips do (12dp with the bar's own 4dp)
                Spacer(Modifier.height(Spacing.sm))
            }
            ListDetail(
                selected = section,
                // why: the app owns which category is open (deep links, restore)
                onSelect = { onSection(it) },
                tag = "settings",
                listWidth = Sizes.settingsNav,
                anchors = SettingsPaneAnchors,
                info = window,
                list = {
                    Column(Modifier.fillMaxSize().barScroll(scroll.takeIf { !multiPane })) {
                        if (!multiPane) AppBar(title, onBack, search = searchSpec, scroll = scroll)
                        // why: with no category chosen yet two panes show the first one, as Android's own settings do, rather than an empty page; one pane shows the list
                        val category = (section ?: SettingsSection.entries.first()).category
                        if (multiPane) {
                            CategoryList(categories, category, Modifier.padding(start = margin - Spacing.md, end = Spacing.sm)) { c ->
                                if (c != category) onSection(c.sections.first())
                            }
                        } else {
                            SettingsPage {
                                CategoryGroup.entries.forEach { group ->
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
                detail = { key, pane ->
                    val category = (key ?: SettingsSection.entries.first()).category
                    if (multiPane) {
                        // why: the page sits in its own rounded pane, as Android 16's and Mihon's list-detail settings do
                        Box(
                            Modifier.fillMaxSize().padding(end = margin, bottom = Spacing.md)
                                .clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            SettingsPage(stringResource(category.title)) { CategoryContent(model, category, section, lock, devices, devicesEvents, pairing, pairingViewModel.events) }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            AppBar(inner.title ?: stringResource(category.title), inner.back ?: pane.back)
                            SettingsPage { CategoryContent(model, category, section, lock, devices, devicesEvents, pairing, pairingViewModel.events) }
                        }
                    }
                },
            )
        }
    }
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
        // why: docs/ui.md, the groups have no titles; a gap sets each run apart, as the overview's rounded groups do
        if (group != CategoryGroup.entries.first()) Spacer(Modifier.height(Spacing.md))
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
            if (heading != null) {
                Text(
                    heading,
                    Modifier.semantics { heading() }.padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = Spacing.xs),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            content()
        }
    }
}

/** A row for something that is not a setting of its own (an item of a list, a status); a setting's row is written from its [Setting]. */
// why: the hint follows the title positionally at most of the 60 calls, which a modifier before it would break
@Suppress("ModifierParameter")
@Composable
internal fun SettingRow(
    title: String,
    hint: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, null, modifier, onClick, enabled, leading, trailing, supportingContent = supporting)

/** The row of [setting], titled and hinted from it; [hint] replaces its hint, and [title] its title, where the row shows a value instead. */
// why: the hint follows the setting positionally at many calls, which a modifier before it would break
@Suppress("ModifierParameter")
@Composable
internal fun SettingRow(
    setting: Setting,
    hint: String? = settingHint(setting),
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    title: String = stringResource(setting.title),
    supporting: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) = RowTile(title, hint, setting, modifier, onClick, enabled, leading, trailing, supportingContent = supporting)

private class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit)

@Composable
internal fun settingHint(setting: Setting): String? = setting.hint?.let { stringResource(it) }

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
    supportingContent: (@Composable () -> Unit)? = null,
) {
    val focus = LocalSettingFocus.current
    val target = focus.target
    val requester = remember { BringIntoViewRequester() }
    val flash = remember { Animatable(0f) }
    val flashColor = MaterialTheme.colorScheme.primary
    // why: a picked search result lands on its row: scrolled into view, then a tint that fades
    if (target != null && target.id == setting?.id) {
        LaunchedEffect(target) {
            requester.bringIntoView()
            flash.snapTo(1f)
            delay(600)
            flash.animateTo(0f, tween(1_200))
            if (focus.target === target) focus.target = null
        }
    }
    val inGroup = LocalInGroup.current
    val (tileShape, place) = rememberTileShape()
    val base = if (inGroup) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent
    val colors = ListItemDefaults.colors(containerColor = flashColor.copy(alpha = 0.28f * flash.value).compositeOver(base))
    // why: Material draws disabled content at 38% of its colour; a row with no click of its own has no enabled state to do it, and a switch row is static to Material
    val dim = if (enabled || onClick != null) Modifier else Modifier.alpha(0.38f)
    val headline: @Composable () -> Unit = {
        val help = setting?.help
        if (help == null) {
            Text(title)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false))
                HelpButton(title, stringResource(help), Modifier.padding(start = Spacing.xs))
            }
        }
    }
    val supporting: (@Composable () -> Unit)? = when {
        hint != null && supportingContent != null -> {
            val hintText = hint
            val extra = supportingContent
            {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(hintText)
                    extra()
                }
            }
        }

        supportingContent != null -> supportingContent

        hint != null -> {
            val hintText = hint
            { Text(hintText) }
        }

        else -> null
    }
    val trail: (@Composable () -> Unit)? = { Row(verticalAlignment = Alignment.CenterVertically, content = trailing) }
    val lead = leading
    val row = modifier.bringIntoViewRequester(requester).then(place).fillMaxWidth().then(dim)
    val padding = PaddingValues(horizontal = Spacing.gutter, vertical = Spacing.md)
    val segmented = ListItemDefaults.segmentedColors(containerColor = colors.containerColor)
    val shapes = ListItemDefaults.shapes(shape = tileShape)
    when {
        // why: Material's checked list item announces a checkbox, a settings switch row is a switch
        toggle != null -> ListItem(
            headline,
            row.then(if (inGroup) Modifier.clip(tileShape) else Modifier)
                .toggleable(toggle.checked, enabled, role = Role.Switch, onValueChange = toggle.onChange),
            supportingContent = supporting,
            leadingContent = lead,
            trailingContent = trail,
            colors = colors,
        )

        onClick != null && inGroup -> SegmentedListItem(onClick, shapes, row, enabled, colors = segmented, leadingContent = lead, trailingContent = trail, supportingContent = supporting, contentPadding = padding, content = headline)

        onClick != null -> ListItem(onClick, row, enabled, shapes = shapes, leadingContent = lead, trailingContent = trail, supportingContent = supporting, colors = colors, contentPadding = padding, content = headline)

        else -> ListItem(headline, row.then(if (inGroup) Modifier.clip(tileShape) else Modifier), supportingContent = supporting, leadingContent = lead, trailingContent = trail, colors = colors)
    }
}

// why: an icon button pads its glyph by 12dp, so it shifts out to put the glyph on the gutter, where a text button's edge sits
internal val TrailingIcon = Modifier.offset(x = Spacing.md)

@Composable
internal fun SettingNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium, color = color)

/** A switch that is not a setting of its own (a field of a dialog or an editor). */
@Composable
internal fun SwitchRow(title: String, hint: String? = null, checked: Boolean, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null, supporting: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) = RowTile(title, hint, null, Modifier, null, enabled, leading, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange), supportingContent = supporting)

@Composable
internal fun SwitchRow(setting: Setting, checked: Boolean, enabled: Boolean = true, hint: String? = settingHint(setting), supporting: (@Composable () -> Unit)? = null, onChange: (Boolean) -> Unit) = RowTile(stringResource(setting.title), hint, setting, Modifier, null, enabled, null, { Switch(checked, null, enabled = enabled) }, Toggle(checked, onChange), supportingContent = supporting)

/** The switch of a [setting] that carries a boolean [Setting.pref]: it shows the stored value from the first frame and writes it on a toggle. */
@Composable
internal fun SwitchRow(setting: Setting, prefs: PrefStore, enabled: Boolean = true, hint: String? = settingHint(setting), supporting: (@Composable () -> Unit)? = null) {
    val pref = rememberPref(prefs, setting.prefOf<Boolean>())
    SwitchRow(setting, pref.value, enabled, hint, supporting, onChange = pref::set)
}

/** The choice of a [setting] that carries a [Setting.pref] of type [T], among [options]. */
@Composable
internal fun <T> ChoiceRow(setting: Setting, prefs: PrefStore, options: List<Pair<T, String>>, enabled: Boolean = true, hint: String? = settingHint(setting)) {
    val pref = rememberPref(prefs, setting.prefOf<T>())
    ChoiceRow(setting, options, pref.value, enabled, hint, onPick = pref::set)
}

// why: Android's single-choice setting shows the current value as the row's status and offers the choices as radio buttons in a dialog; [hint] explains them there
@Composable
internal fun <T> ChoiceRow(setting: Setting, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, hint: String? = settingHint(setting), leading: (@Composable (T) -> Unit)? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) {
        ChoiceDialog(stringResource(setting.title), hint, options, selected, { open = false }, leading) {
            open = false
            onPick(it)
        }
    }
}

/** A choice that is not a setting of its own, one of a list of rows whose titles are computed. */
@Composable
internal fun <T> ChoiceRow(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, enabled: Boolean = true, leading: (@Composable (T) -> Unit)? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) {
        ChoiceDialog(title, hint, options, selected, { open = false }, leading) {
            open = false
            onPick(it)
        }
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, hint: String?, options: List<Pair<T, String>>, selected: T, onDismiss: () -> Unit, leading: (@Composable (T) -> Unit)?, onPick: (T) -> Unit) {
    // why: a long list opened at its top hides the current pick; two rows above it stay visible for context
    val list = rememberLazyListState((options.indexOfFirst { it.first == selected } - 2).coerceAtLeast(0))
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
        tag = "choice-dialog",
        header = { if (hint != null) Text(hint, Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium) },
    ) {
        LazyColumn(Modifier.testTag("choice-list").selectableGroup(), list) {
            items(options) { (value, label) ->
                ListItem(
                    headlineContent = {
                        if (leading == null) {
                            Text(label)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                leading(value)
                                Text(label)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).selectable(value == selected, role = Role.RadioButton) { onPick(value) },
                    leadingContent = { RadioButton(value == selected, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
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
