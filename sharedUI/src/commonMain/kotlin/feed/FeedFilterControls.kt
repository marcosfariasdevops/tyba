package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_exclude
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_excluded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_included
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filters_applied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_media_custom
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_media_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_include
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_audiobooks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_podcasts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What narrows the feed besides the chips of [LibraryScope]: the sources it comes from, their icons, and Hide finished (docs/ui.md),
 * which the [inbox] leaves out, since it lists what is pending.
 */
internal class FeedNarrowing(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val picked: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val onHideWatched: (Boolean) -> Unit,
    val icons: Map<String, ByteArray> = emptyMap(),
    val inbox: Boolean = false,
)

/**
 * The Feed's one quick row (docs/ui.md): single-select media chips (All, the families the feed holds, and Custom while the editor's media picks
 * or a highlight's scope fit none of them), with the Filters button fixed at the trailing end. The families that do not fit wait in the menu of a
 * More chip; the selected one is always in the row. The button is a tonal icon button on compact windows and a
 * labelled tonal button from medium width; it stays selected while the editor shows and takes the focus back when it closes.
 */
@Composable
internal fun FeedQuickRow(
    choices: List<MediaChoice>,
    chip: MediaChipState,
    onPickMedia: (FeedKind?) -> Unit,
    applied: Int,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
) {
    // why: a picked family the feed holds nothing of any more still narrows the list, so its chip stays until another is picked
    val families = (choices.mapNotNull { it.family } + listOfNotNull((chip as? MediaChipState.Single)?.family)).distinct()
    val chips = buildList {
        add(RowChip("all", chip == MediaChipState.All, pinned = true) { MediaChip(stringResource(CoreRes.string.feed_kind_all), chip == MediaChipState.All, "feed-media-all") { onPickMedia(null) } })
        for (family in families) {
            val on = chip == MediaChipState.Single(family)
            add(RowChip(family, on) { MediaChip(stringResource(family.label), on, "feed-media-${family.name}") { onPickMedia(family) } })
        }
        // why: a mix of media must not read as All; the chip leads to the editor
        if (chip == MediaChipState.Custom) add(RowChip("custom", selected = true, pinned = true) { MediaChip(stringResource(Res.string.feed_media_custom), true, "feed-media-custom", onToggleFilters) })
    }
    Row(Modifier.fillMaxWidth().padding(end = LocalGridMargin.current), verticalAlignment = Alignment.CenterVertically) {
        OverflowChipRow(
            listOf(ChipSegment(chips, collapseRank = 0)),
            Modifier.weight(1f),
            more = { hidden -> MoreMediaChip(hidden.filterIsInstance<FeedKind>(), onPickMedia) },
        )
        FilterAction(applied, filtersOpen, onToggleFilters)
    }
}

/** The media families the quick row has no room for, in a menu. */
@Composable
private fun MoreMediaChip(hidden: List<FeedKind>, onPickMedia: (FeedKind?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(Res.string.feed_media_more)
    val expansion = stringResource(if (open) Res.string.common_expanded else Res.string.common_collapsed)
    Box {
        // why: it opens a menu and holds no pick of its own, so it is an action and not an unchecked filter
        AssistChip(
            { open = true },
            { Text(stringResource(CoreRes.string.common_more), maxLines = 1, softWrap = false) },
            Modifier.testTag("feed-media-more").semantics {
                role = Role.DropdownList
                contentDescription = description
                stateDescription = expansion
            },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(AssistChipDefaults.IconSize)) },
        )
        DropdownMenu(open, { open = false }) {
            hidden.forEach { family ->
                DropdownMenuItem(
                    { Text(stringResource(family.label)) },
                    {
                        open = false
                        onPickMedia(family)
                    },
                    Modifier.testTag("feed-media-${family.name}"),
                    leadingIcon = { Icon(family.itemIcon, null) },
                )
            }
        }
    }
}

/** What the media chips call this kind. */
internal val FeedKind.label: StringResource
    get() = when (this) {
        FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> CoreRes.string.feed_kind_all
        FeedKind.VIDEOS -> CoreRes.string.feed_kind_videos
        FeedKind.SERIES -> CoreRes.string.feed_kind_series
        FeedKind.COMICS -> CoreRes.string.feed_kind_comics
        FeedKind.MUSIC -> CoreRes.string.feed_kind_music
        FeedKind.PODCASTS -> CoreRes.string.feed_kind_podcasts
        FeedKind.BOOKS -> CoreRes.string.feed_kind_books
        FeedKind.AUDIOBOOKS -> CoreRes.string.feed_kind_audiobooks
    }

/** A single-select chip of a media family, with a check while it is [on]. */
@Composable
internal fun MediaChip(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        on,
        onClick,
        { Text(label, maxLines = 1, softWrap = false) },
        Modifier.testTag(tag),
        leadingIcon = if (on) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

@Composable
private fun FilterAction(applied: Int, filtersOpen: Boolean, onToggleFilters: () -> Unit) {
    val filterLabel = stringResource(Res.string.feed_filter)
    val appliedLabel = if (applied > 0) pluralStringResource(Res.plurals.feed_filters_applied, applied, applied) else null
    val labelled = LocalShell.current.window.atLeastMedium
    val focus = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(filtersOpen) }
    SideEffect(filtersOpen) {
        if (wasOpen && !filtersOpen) focus.requestFocus()
        wasOpen = filtersOpen
    }
    val modifier = Modifier.testTag("feed-filter-action").semantics {
        selected = filtersOpen
        if (appliedLabel != null) contentDescription = appliedLabel
    }.focusRequester(focus)
    val container = if (filtersOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (filtersOpen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    if (labelled) {
        FilledTonalButton(
            onClick = onToggleFilters,
            modifier = modifier,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = container, contentColor = content),
        ) {
            Icon(Icons.Default.FilterList, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(filterLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (applied > 0) {
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Badge { Text(badgeText(applied)) }
            }
        }
    } else {
        Tip(filterLabel) {
            FilledTonalIconButton(
                onClick = onToggleFilters,
                modifier = modifier,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = container, contentColor = content),
            ) {
                if (applied > 0) {
                    BadgedBox(badge = { Badge { Text(badgeText(applied)) } }) {
                        Icon(Icons.Default.FilterList, null)
                    }
                } else {
                    Icon(Icons.Default.FilterList, filterLabel)
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(title: String, help: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (help != null) HelpButton(title, help, Modifier.padding(start = Spacing.xs))
    }
}

/** One value of a facet with its explicit Include and Exclude choices; neither checked leaves the value out of the filter. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TagRow(label: String, state: TagState, testTag: String, inspect: ChipInspect, onInspect: (ChipInspect) -> Unit, onSet: (TagState) -> Unit) {
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    // why: a long name or a large font leaves no room beside the buttons, so they drop under it instead of being cut
    FlowRow(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .chipInspectable(inspect, inspectLabel) { onInspect(inspect) }
            .testTag(testTag)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
        MultiChoiceSegmentedButtonRow {
            val includeDescription = stringResource(Res.string.feed_filter_included, label)
            val excludeDescription = stringResource(Res.string.feed_filter_excluded, label)
            SegmentedButton(
                checked = state == TagState.INCLUDED,
                onCheckedChange = { onSet(if (it) TagState.INCLUDED else TagState.OFF) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("$testTag-include").semantics { contentDescription = includeDescription },
            ) { Text(stringResource(CoreRes.string.common_include), maxLines = 1) }
            SegmentedButton(
                checked = state == TagState.EXCLUDED,
                onCheckedChange = { onSet(if (it) TagState.EXCLUDED else TagState.OFF) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("$testTag-exclude").semantics { contentDescription = excludeDescription },
            ) { Text(stringResource(Res.string.feed_filter_exclude), maxLines = 1) }
        }
    }
}

@Composable
private fun SourceRow(narrowing: FeedNarrowing, source: String) {
    val on = source in narrowing.picked
    val label = sourceLabel(source, narrowing.installed)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { narrowing.onToggleSource(source) }
            .testTag("feed-filter-source-$source")
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, null)
        Box(Modifier.padding(start = Spacing.sm)) {
            ExtensionIcon(label, narrowing.icons[source], 20.dp, label = true)
        }
        Text(label, Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The switch that hides finished items in this view alone. */
@Composable
private fun HideFinishedRow(narrowing: FeedNarrowing) {
    val label = stringResource(Res.string.feed_hide_watched)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).toggleable(narrowing.hideWatched, role = Role.Switch) { narrowing.onHideWatched(it) }
                .testTag("feed-filter-hide-watched")
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(narrowing.hideWatched, null)
        }
        HelpButton(label, stringResource(Res.string.feed_hide_watched_help), Modifier.padding(start = Spacing.xs, end = Spacing.md))
    }
}

/**
 * The Feed filter editor's body: offered groups, types (unless the picked type feed already fixes them, [showTypes] false), sources, Hide
 * finished outside the Inbox, frequencies and categories. Every change edits the staged draft.
 */
@Composable
internal fun FeedFilterPanel(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    showTypes: Boolean,
    frequencies: List<UploadFrequency>,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
) {
    val groups = scope.groups.orEmpty()
    if (groups.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_title))
        groups.forEach { g ->
            val tag = ScopeTag.Group(g.id)
            TagRow(g.name, scope.tagState(tag), "feed-filter-group-${g.id}", ChipInspect.UserGroup(g), onInspect) { onChange(scope.withTag(tag, it)) }
        }
    }
    if (showTypes) {
        PanelHeader(stringResource(CoreRes.string.groups_content_types))
        ContentType.entries.forEach { t ->
            val tag = ScopeTag.Type(t)
            TagRow(stringResource(typeLabel(t)), scope.tagState(tag), "feed-filter-type-${t.name}", ChipInspect.Type(t), onInspect) { onChange(scope.withTag(tag, it)) }
            // why: a series' videos and lives are a family of their own, so its row follows the two types it is split from
            if (t == ContentType.LIVE) {
                TagRow(stringResource(FeedKind.SERIES.itemLabel), scope.tagState(ScopeTag.Series), "feed-filter-type-SERIES", ChipInspect.Series, onInspect) { onChange(scope.withTag(ScopeTag.Series, it)) }
            }
        }
    }
    if (narrowing.sources.size > 1 || narrowing.picked.isNotEmpty()) {
        PanelHeader(stringResource(Res.string.feed_sources))
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    if (!narrowing.inbox) HideFinishedRow(narrowing)
    PanelHeader(stringResource(Res.string.feed_frequency), stringResource(Res.string.feed_frequency_help))
    frequencies.forEach { f ->
        val tag = ScopeTag.Frequency(f)
        TagRow(stringResource(f.label), scope.tagState(tag), "feed-filter-frequency-${f.name}", ChipInspect.Frequency(f), onInspect) { onChange(scope.withTag(tag, it)) }
    }
    if (scope.categories.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_categories))
        scope.categories.forEach { c ->
            val tag = ScopeTag.Category(c)
            TagRow(categoryLabelOrSourceName(c), scope.tagState(tag), "feed-filter-category-$c", ChipInspect.AutoCategory(c), onInspect) { onChange(scope.withTag(tag, it)) }
        }
    }
}
