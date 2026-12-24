package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.rememberTooltipState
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalInnerPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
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
    // why: with no category chosen yet two panes show the first one, as Android's own settings do, rather than an empty page; one pane shows the list
    val category = (section ?: SettingsSection.entries.first()).category
    val pick = { hit: SettingText ->
        from = SearchHit(search.query, hit.setting.section)
        search.close()
        focus.seek(hit.setting)
        onSection(hit.setting.section)
    }
    FollowHit(focus)

    val searchSpec = search.spec(stringResource(SettingsRes.string.settings_search), fieldModifier = searchField, clearOnCollapse = true, margin = Spacing.lg) {
        // why: the results are this view's content, a list of rows to pick from, so it scrolls like a page
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (multiPane) 0.dp else (margin - GroupInset).coerceAtLeast(0.dp), vertical = Spacing.sm)) {
            SettingsSearchResults(search.query, pick)
        }
    }
    inner.inAppBar = !multiPane
    // why: on one pane the list leaves the composition while a page shows, so its place is kept here for Back to return to
    val listScroll = rememberScrollState()

    CompositionLocalProvider(LocalSettingFocus provides focus, LocalInnerPage provides inner) {
        Box(Modifier.endsWait(focus)) {
            ListDetail(
                selected = section,
                // why: the app owns which category is open (deep links, restore)
                onSelect = select,
                tag = "settings",
                listWidth = Sizes.settingsNav,
                anchors = SettingsPaneAnchors,
                info = window,
                backOnTwoPanes = from != null,
                cardGap = Spacing.sm,
                list = { pane ->
                    Column(Modifier.fillMaxSize().barScroll(scroll)) {
                        AppBar(title, onBack, search = searchSpec, scroll = scroll, container = MaterialTheme.colorScheme.surface) {
                            // why: the bar leaves its actions half the margin; with none the field ends as far from the edge as it starts
                            Spacer(Modifier.width(Spacing.sm))
                        }
                        CategoryList(category.takeIf { pane.twoPane }, listScroll, maxOf(Spacing.lg, pane.handleReach)) { c ->
                            if (c != category || !pane.twoPane) onSection(c.sections.first())
                        }
                    }
                },
                detail = { picked, pane ->
                    val shown = (picked ?: SettingsSection.entries.first()).category
                    Column(Modifier.fillMaxSize()) {
                        if (!pane.twoPane) AppBar(inner.title ?: stringResource(shown.title), inner.back ?: pane.back)
                        // why: one call for both layouts, so a resize that adds or drops the list pane keeps the open page and its place; another category starts at its top
                        key(shown) {
                            DisposableEffect(focus) {
                                focus.page = shown
                                onDispose { if (focus.page == shown) focus.page = null }
                            }
                            // why: a page opened inside the category draws its own title there, beside its back arrow
                            SettingsPage(stringResource(shown.title).takeIf { pane.twoPane && inner.back == null }) { CategoryContent(model, shown, section, slots, onSection) }
                        }
                    }
                },
            )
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

/** The categories, one segmented group each; only a screen reader hears the groups' names. [picked] is the one beside the list; null when the list has the window to itself. [end] clears the pane's handle. */
@Composable
private fun CategoryList(picked: SettingsCategory?, scroll: ScrollState, end: Dp, onPick: (SettingsCategory) -> Unit) {
    // why: opening the list puts the focus on its first item, which must not lay that item's tooltip over the search bar; a person who moves by keyboard gets it
    var keyboard by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            keyboard = true
            false
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.lg, top = Spacing.sm, end = end, bottom = Spacing.lg), Arrangement.spacedBy(Spacing.md)) {
            CategoryGroup.entries.forEach { group ->
                // why: a radio's place in its group is counted from the node right above it, which is the named group
                SectionGroup(if (picked == null) Modifier else Modifier.selectableGroup(), stringResource(group.title)) {
                    SettingsCategory.entries.filter { it.group == group }.forEach { c ->
                        // why: a list with the window to itself has the room to say what a category holds, so a setting is found without opening them all
                        if (picked == null) SectionButton(stringResource(c.title), c.icon, { onPick(c) }, stringResource(c.hint)) else CategoryItem(c, c == picked, keyboard) { onPick(c) }
                    }
                }
            }
        }
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

// why: beside a page the list shows names alone, so a hover, the keyboard's focus or a long press shows it
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryItem(category: SettingsCategory, open: Boolean, keyboard: Boolean, onClick: () -> Unit) {
    val title = stringResource(category.title)
    val hint = stringResource(category.hint)
    val tip = rememberTooltipState()
    var focused by remember { mutableStateOf(false) }
    var pointed by remember { mutableStateOf(false) }
    // why: the page beside the list shows what the open category holds, and a click leaves the focus on it: its tooltip would stay over its neighbour and take the click meant for it. Turning the box's input off instead builds the item anew in the middle of a press, and the click is lost
    SideEffect(open, tip.isVisible) { if (open || (focused && !keyboard && !pointed)) tip.dismiss() }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(hint) } },
        state = tip,
        modifier = Modifier.onFocusChanged { focused = it.hasFocus }.onPointed { pointed = it },
    ) {
        SectionItem(title, category.icon, open, onClick, description = "$title, $hint")
    }
}

/** Says whether a mouse rests on this or a finger holds it. */
private fun Modifier.onPointed(change: (Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Press -> change(true)
                PointerEventType.Exit -> change(false)
                PointerEventType.Release -> change(event.changes.any { it.type == PointerType.Mouse })
            }
        }
    }
}
