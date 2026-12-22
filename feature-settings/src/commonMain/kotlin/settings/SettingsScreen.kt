package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InnerPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LandingAnnouncement
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalInnerPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.listDetailTwoPane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// why: a category whose sections share one page of state (the reader defaults, Sources, About) draws itself; the others are a run of sections (docs/ui.md)
@Composable
private fun CategoryContent(model: SettingsModel, category: SettingsCategory, section: SettingsSection?, slots: SettingsSlots, onSection: (SettingsSection) -> Unit) = when (category) {
    SettingsCategory.READING -> slots.readerDefaults(model, null)

    SettingsCategory.SOURCES -> slots.sources(section)

    SettingsCategory.ABOUT -> AboutSettings(null, slots.readAbout)

    SettingsCategory.PRIVACY -> {
        SectionsPage(model, category, section, slots, onSection)
        ContentRatingLink { onSection(SettingsSection.RATING) }
    }

    SettingsCategory.APPEARANCE, SettingsCategory.PLAYBACK, SettingsCategory.LIBRARY, SettingsCategory.CONTENT, SettingsCategory.NOTIFICATIONS,
    SettingsCategory.INTEGRATIONS, SettingsCategory.DOWNLOADS, SettingsCategory.DEVICES, SettingsCategory.NETWORK,
    -> SectionsPage(model, category, section, slots, onSection)
}

// why: ADR 0014, Material's list-detail layout: the categories are the list pane and the picked category's page the detail pane; a one-pane window shows one of them and Back returns from the page to the list
// why: [slots] are the other features' pages and rows, which App builds, so this package imports no other feature
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    section: SettingsSection?,
    onSection: (SettingsSection?) -> Unit,
    onBack: (() -> Unit)?,
    slots: SettingsSlots,
    settingsViewModel: SettingsViewModel = koinViewModel(),
    focus: SettingFocus = remember { SettingFocus() },
) {
    val model = settingsViewModel.model
    val title = stringResource(CoreRes.string.nav_settings)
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
    val inner = remember { InnerPage() }
    val multiPane = listDetailTwoPane(window)
    var from by rememberSaveable(stateSaver = SearchHitSaver) { mutableStateOf<SearchHit?>(null) }
    // why: Back from a hit returns to its results, so a person who opened the wrong one does not type again; on one pane they lie over the list
    val select = { picked: SettingsSection? ->
        val hit = from
        if (picked == null && hit != null) {
            from = null
            focus.target = null
            focus.section = null
            if (!multiPane) onSection(null)
            scroll.show()
            search.reopen(hit.query)
        } else {
            onSection(picked)
        }
    }
    SideEffect {
        focus.toResults = {
            val opened = from != null
            if (opened) select(null)
            opened
        }
    }
    // why: a link that names a section other than its category's first (Navigator.openSettings(section)) lands on its header; a search hit lands on its row instead
    LaunchedEffect(section) {
        // why: the user went elsewhere, so Back no longer returns to the results
        if (from?.section != section) from = null
        // why: the user went elsewhere before the hit landed, so nothing there may take it
        if (focus.target?.section != section) focus.target = null
        val landing = section?.takeIf { focus.target == null && it.landsOnHeader }
        // why: set to null too, so a header that never showed is not landed on once the user has moved to another section
        if (landing == null) focus.section = null else focus.landOnHeader(landing)
    }
    val categories = SettingsCategory.entries
    val pick = { hit: SettingText ->
        from = SearchHit(search.query, hit.setting.section)
        search.close()
        focus.seek(hit.setting)
        onSection(hit.setting.section)
    }
    FollowHit(focus)

    val searchSpec = search.spec(stringResource(SettingsRes.string.settings_search), fieldModifier = searchField, clearOnCollapse = true) {
        // why: the results are this view's content, a list of rows to pick from, so it scrolls like a page
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = (margin - GroupInset).coerceAtLeast(0.dp), vertical = Spacing.sm)) {
            SettingsSearchResults(search.query, pick)
        }
    }
    inner.inAppBar = !multiPane
    // why: on one pane the list leaves the composition while a page shows, so its place is kept here for Back to return to
    val listScroll = rememberScrollState()

    CompositionLocalProvider(LocalSettingFocus provides focus, LocalInnerPage provides inner) {
        Box(Modifier.endsWait(focus)) {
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
                    onSelect = select,
                    tag = "settings",
                    listWidth = Sizes.settingsNav,
                    anchors = SettingsPaneAnchors,
                    info = window,
                    backOnTwoPanes = from != null,
                    list = {
                        Column(Modifier.fillMaxSize().barScroll(scroll.takeIf { !multiPane })) {
                            if (!multiPane) AppBar(title, onBack, search = searchSpec, scroll = scroll)
                            // why: with no category chosen yet two panes show the first one, as Android's own settings do, rather than an empty page; one pane shows the list
                            val category = (section ?: SettingsSection.entries.first()).category
                            if (multiPane) {
                                CategoryList(categories, category, listScroll, Modifier.padding(start = margin - Spacing.md, end = Spacing.sm)) { c ->
                                    if (c != category) onSection(c.sections.first())
                                }
                            } else {
                                SettingsPage(scroll = listScroll) {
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
                    detail = { picked, pane ->
                        val category = (picked ?: SettingsSection.entries.first()).category
                        // why: the page sits in its own rounded pane, as Android 16's and Mihon's list-detail settings do
                        val rounded = if (multiPane) {
                            Modifier.padding(end = margin, bottom = Spacing.md).clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerLow)
                        } else {
                            Modifier
                        }
                        Column(Modifier.fillMaxSize().then(rounded)) {
                            if (!multiPane) AppBar(inner.title ?: stringResource(category.title), inner.back ?: pane.back)
                            // why: one call for both layouts, so a resize that adds or drops the list pane keeps the open page and its place; another category starts at its top
                            key(category) {
                                DisposableEffect(focus) {
                                    focus.page = category
                                    onDispose { if (focus.page == category) focus.page = null }
                                }
                                SettingsPage(stringResource(category.title).takeIf { multiPane }) { CategoryContent(model, category, section, slots, onSection) }
                            }
                        }
                    },
                )
            }
            LandingAnnouncement()
        }
    }
}

/** The search a page was opened from: its [query], and the [section] its hit opened. */
private class SearchHit(val query: String, val section: SettingsSection)

private val SearchHitSaver = listSaver<SearchHit?, String>(
    save = { hit -> if (hit == null) emptyList() else listOf(hit.query, hit.section.name) },
    restore = { (query, name) -> SettingsSection.of(name)?.let { SearchHit(query, it) } },
)

/** Ends the wait of a hit in [focus] on the first press, scroll or key in the page. */
private fun Modifier.endsWait(focus: SettingFocus): Modifier = pointerInput(focus) {
    awaitPointerEventScope {
        while (true) {
            val type = awaitPointerEvent(PointerEventPass.Initial).type
            if (type == PointerEventType.Press || type == PointerEventType.Scroll) focus.giveUp()
        }
    }
}.onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyDown) focus.giveUp()
    false
}

/** Takes a hit whose row does not show now (its switch is off), which is not there to land on, to the setting that shows it, else to the header of its section. */
@Composable
private fun FollowHit(focus: SettingFocus) {
    val target = focus.target ?: return
    LaunchedEffect(target) {
        focus.awaitRow(target)
        if (focus.landed === target) return@LaunchedEffect
        val under = target.under
        if (under != null) {
            focus.seek(under)
        } else {
            if (target.section.landsOnHeader) focus.landOnHeader(target.section)
            if (focus.target === target) focus.target = null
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
private fun CategoryList(categories: List<SettingsCategory>, picked: SettingsCategory, scroll: ScrollState, modifier: Modifier, onPick: (SettingsCategory) -> Unit) = Column(
    modifier.fillMaxHeight().verticalScroll(scroll).padding(bottom = Spacing.lg).selectableGroup(),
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
