package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetailPane
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OfferIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SideListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberLazyReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reorderShift
import io.gitlab.marcosfariasdev.tyba.sharedui.core.slots
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_needs_setup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_unpin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_by_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_pinned
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_title
import org.jetbrains.compose.resources.stringResource

/** Whether Browse's list of sources is beside the page (docs/ui.md); a page without it opens the list from a chip and draws its own way back. */
internal val LocalSourcesPane = staticCompositionLocalOf { false }

/** Browse's list of sources as a page shows it: its [rows], the [open] one (null for all of them) and the sources' [icons], with what a row does. */
@Immutable
internal class SourceList(
    val rows: SourceRows,
    val open: String?,
    val icons: Map<String, ByteArray>,
    /** Every stored pin, those of sources that are not listed included. */
    val pins: List<String>,
    val onPick: (String?) -> Unit,
    val onPin: (String) -> Unit,
    val onMove: (String, Int) -> Unit,
) {
    /** Puts the pinned source [from] where the listed pinned source [onto] is. */
    fun drop(from: String, onto: String) {
        val listed = rows.pinned.map { it.key }
        val to = listed.indexOf(onto)
        if (from !in listed || to < 0) return
        reorderBy(pins, (listed - from).toMutableList().apply { add(to, from) })?.let { (key, by) -> onMove(key, by) }
    }
}

/** The list of sources of [ui] while the source [open] shows, null for all of them; [view] says which ones could not load. */
@Composable
internal fun rememberSourceList(session: BrowseViewModel, ui: BrowseUiState, view: CatalogView, open: String?): SourceList {
    val nav = LocalShell.current.nav
    val texts = LocalExtensionTexts.current
    val sources = ui.sources.browseSources.orEmpty()
    val names = sources.associate { it.key to texts.of(it.extensionId, it.name) }
    val rows = sourceRows(sources, view.state, names, ui.sourcePins)
    return SourceList(rows, open, ui.sources.sourceIcons, ui.sourcePins, nav::showBrowseSource, session::toggleSourcePin, session::moveSourcePin)
}

/** The pane beside Browse's pages: the list of sources under its title, with the way to add an extension. [open] is the source whose page shows. */
@Composable
internal fun SourcesPane(session: BrowseViewModel, open: String?, pane: ListDetailPane) {
    val ui by session.uiState.collectAsStateWithLifecycle()
    val view = rememberCatalogView(session, ui.sources.browseSources.orEmpty().feedable())
    val nav = LocalShell.current.nav
    Column(Modifier.fillMaxSize()) {
        // why: the title starts where the icons and headings under it do, as in the Library's pane
        CompositionLocalProvider(LocalGridMargin provides Spacing.xl) {
            AppBar(stringResource(Res.string.browse_sources)) {
                BarAction(Icons.Default.Add, stringResource(CoreRes.string.ext_add_title), { nav.openSettings(SettingsCategory.SOURCES) })
            }
        }
        SourceListRows(rememberSourceList(session, ui, view, open), session.sourcesList, PaddingValues(end = maxOf(Sizes.listGutter, pane.handleReach) - Spacing.sm, bottom = Spacing.lg))
    }
}

/** The rows of the list of sources: All sources with their number, the pinned ones in the user's order, then the rest by name. A pinned row moves by a long press and drag, by Alt+Up and Alt+Down, and by an action of the row. */
@Composable
internal fun SourceListRows(list: SourceList, state: LazyListState, padding: PaddingValues, modifier: Modifier = Modifier) {
    val pinned = list.rows.pinned
    val reorder = rememberLazyReorder(state::slots) { from, onto -> list.drop(from as String, onto as String) }
    Box(modifier) {
        LazyColumn(Modifier.fillMaxWidth().selectableGroup().testTag("browse-sources"), state, padding) {
            item(key = ALL_KEY, contentType = "source") {
                SourceItem(
                    stringResource(Res.string.browse_sources_all),
                    list.open == null,
                    { list.onPick(null) },
                    icon = { Icon(Icons.Default.GridView, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailing = { Text(list.rows.count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                )
            }
            if (pinned.isNotEmpty()) {
                item(key = PINNED_KEY, contentType = "heading") { SectionHeader(stringResource(Res.string.browse_sources_pinned), inset = Spacing.xl) }
                itemsIndexed(pinned, key = { _, s -> s.key }, contentType = { _, _ -> "source" }) { i, source ->
                    val move = { by: Int -> pinned.getOrNull(i + by)?.let { list.drop(source.key, it.key) } ?: Unit }
                    SourceItem(
                        source,
                        list,
                        Modifier.animateItem().reorderShift(reorder, source.key).moveKeys(i > 0, i < pinned.lastIndex, move).longPressReorder(reorder, source.key),
                        pinned = true,
                        moves = moveActions(i > 0, i < pinned.lastIndex, move),
                    )
                }
            }
            if (list.rows.others.isNotEmpty()) {
                item(key = OTHERS_KEY, contentType = "heading") { SectionHeader(stringResource(Res.string.browse_sources_by_name), inset = Spacing.xl) }
                items(list.rows.others, key = { it.key }, contentType = { "source" }) { source -> SourceItem(source, list, Modifier.animateItem(), pinned = false) }
            }
        }
        SideListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

// why: a source's key is an extension id, which never starts with a slash
private const val ALL_KEY = "/all"
private const val PINNED_KEY = "/pinned"
private const val OTHERS_KEY = "/others"

/** Drags the row [key] of [reorder] up and down once it is pressed for long, which leaves a plain press to open it and a swipe to scroll the list. */
private fun Modifier.longPressReorder(reorder: LazyReorder, key: Any): Modifier = pointerInput(reorder, key) {
    detectDragGesturesAfterLongPress(
        onDragStart = { reorder.start(key) },
        onDragEnd = reorder::end,
        onDragCancel = reorder::cancel,
    ) { change, delta ->
        change.consume()
        reorder.dragBy(Offset(0f, delta.y))
    }
}

/** A source's row; [moves] are its reorder actions while it is [pinned]. */
@Composable
private fun SourceItem(source: SourceRow, list: SourceList, modifier: Modifier, pinned: Boolean, moves: List<CustomAccessibilityAction> = emptyList()) {
    val pin = stringResource(if (pinned) Res.string.browse_source_unpin else Res.string.browse_source_pin)
    SourceItem(
        source.name,
        list.open == source.key,
        { list.onPick(source.key) },
        modifier.semantics { customActions = moves + CustomAccessibilityAction(pin) { list.onPin(source.key).let { true } } }.testTag("browse-source-${source.key}"),
        icon = { ExtensionIcon(source.name, list.icons[source.key], OfferIcon) },
        trouble = source.trouble,
        trailing = { if (pinned) Icon(Icons.Default.PushPin, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}

@Composable
private fun SourceItem(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trouble: SourceTrouble? = null,
    icon: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(horizontal = Spacing.sm).clip(CircleShape)
            .background(if (selected) c.secondaryContainer else Color.Transparent)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = Spacing.md, end = Spacing.lg).heightIn(min = Sizes.touchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(OfferIcon), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f).padding(vertical = Spacing.xs)) {
            Text(name, style = MaterialTheme.typography.labelLarge, color = if (selected) c.onSecondaryContainer else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (trouble != null) TroubleLine(trouble)
        }
        trailing()
    }
}

/** Why a source shows nothing, in a line of its row. */
@Composable
private fun TroubleLine(trouble: SourceTrouble) = when (trouble) {
    SourceTrouble.SETUP -> Text(stringResource(Res.string.browse_source_needs_setup), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    SourceTrouble.FAILED -> Text(stringResource(Res.string.browse_source_unavailable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

/** The chip that stands for the list where it has no pane: it says what is open, [label], and opens the list in a bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourcesChip(list: SourceList, label: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    // why: a source that is not listed is hidden or gone, and its logo tells which one as its name does
    val icon = list.icons[list.open].takeIf { (list.rows.pinned + list.rows.others).any { it.key == list.open } }
    MenuChip(label, open, selected = list.open != null, "browse-sources-chip", icon = list.open?.let { { ExtensionIcon(label, icon, FilterChipDefaults.IconSize) } }) { open = true }
    if (open) {
        val title = stringResource(Res.string.browse_sources)
        val picking = SourceList(
            list.rows,
            list.open,
            list.icons,
            list.pins,
            onPick = {
                open = false
                list.onPick(it)
            },
            list.onPin,
            list.onMove,
        )
        ModalBottomSheet({ open = false }, Modifier.testTag("browse-sources-sheet").semantics { paneTitle = title }) {
            // why: only the desktop draws a bar in the gutter
            val gutter = if (LocalDesktop.current) Sizes.listGutter - Spacing.sm else 0.dp
            SourceListRows(picking, rememberLazyListState(), PaddingValues(end = gutter, bottom = Spacing.xl))
        }
    }
}

/** The chip that says which type, or which of the [joint] entries, is [picked] and opens a menu of the [types] the sources offer and of those entries. */
@Composable
internal fun BrowseTypeChip(types: List<ContentType>, picked: ContentType?, joint: JointEntries = JointEntries(), onPick: (ContentType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        MenuChip(joint.picked?.let { joint.names[it] } ?: picked?.let { browseTypeName(it) }.orEmpty(), open, selected = true, "browse-type-chip") { open = true }
        DropdownMenu(open, { open = false }) {
            TypeItems(types, picked) {
                open = false
                onPick(it)
            }
            joint.names.forEach { (source, name) ->
                EntryItem(name, Icons.Default.Forum, source == joint.picked) {
                    open = false
                    joint.onPick(source)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TypeItems(types: List<ContentType>, picked: ContentType?, onPick: (ContentType) -> Unit) = types.forEach { t -> EntryItem(browseTypeName(t), typeIcon(t), t == picked) { onPick(t) } }

@Composable
private fun EntryItem(label: String, icon: ImageVector, picked: Boolean, onPick: () -> Unit) = DropdownMenuItem(
    { Text(label) },
    onPick,
    leadingIcon = { Icon(icon, null) },
    trailingIcon = if (picked) ({ Icon(Icons.Default.Check, null) }) else null,
    modifier = Modifier.semantics { selected = picked },
)

/** A chip whose pick is made in what it opens. */
@Composable
private fun MenuChip(label: String, open: Boolean, selected: Boolean, tag: String, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val expansion = stringResource(if (open) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    FilterChip(
        selected,
        onClick,
        { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        Modifier.testTag(tag).semantics {
            role = Role.DropdownList
            stateDescription = expansion
        },
        leadingIcon = icon,
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
}
