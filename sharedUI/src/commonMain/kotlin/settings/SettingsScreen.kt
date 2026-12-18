package io.gitlab.marcosfariasdev.tyba.sharedui.settings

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InnerPage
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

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
    val title = stringResource(CoreRes.string.nav_settings)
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
