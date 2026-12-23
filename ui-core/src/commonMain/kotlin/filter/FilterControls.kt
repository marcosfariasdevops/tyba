package io.gitlab.marcosfariasdev.tyba.sharedui.filter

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.badgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemIcon
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_applied
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_exclude
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_media_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_media_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title_applied
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The one quick row of a filtered list (docs/ui.md): single-select media chips (All, [families], and Custom while the media picks fit no single one), with the
 * Filters button fixed at the trailing end. [picked] is the family picked, and [showMedia] is false for a list with no media to choose between. The families
 * that do not fit wait in the menu of a More chip; the selected one is always in the row. The button is a tonal icon button on compact windows and a labelled
 * tonal button from medium width, and More drops its label with it, which leaves its room to a family; the button counts what is [applied], stays selected while the editor shows and takes the focus back when it closes. [views], the button
 * of a list that has saved views, stands before it. [tag] names the list in the test tags.
 */
@Composable
fun FilterQuickRow(
    families: List<FeedKind>,
    picked: FeedKind?,
    custom: Boolean,
    applied: Int,
    filtersOpen: Boolean,
    tag: String,
    onPick: (FeedKind?) -> Unit,
    onToggleFilters: () -> Unit,
    modifier: Modifier = Modifier,
    showMedia: Boolean = true,
    views: (@Composable () -> Unit)? = null,
) {
    // why: a picked family the list holds nothing of any more still narrows it, so its chip stays until another is picked
    val offered = (families + listOfNotNull(picked)).distinct()
    val all = picked == null && !custom
    val chips = buildList {
        if (!showMedia) return@buildList
        add(RowChip("all", all, pinned = true) { MediaChip(stringResource(CoreRes.string.feed_kind_all), all, "$tag-media-all") { onPick(null) } })
        for (family in offered) {
            val on = family == picked
            add(RowChip(family, on) { MediaChip(stringResource(family.label), on, "$tag-media-${family.name}") { onPick(family) } })
        }
        // why: a mix of media must not read as All; the chip leads to the editor
        if (custom) add(RowChip("custom", selected = true, pinned = true) { MediaChip(stringResource(CoreRes.string.filter_media_custom), true, "$tag-media-custom", onToggleFilters) })
    }
    Row(modifier.fillMaxWidth().padding(end = LocalGridMargin.current), verticalAlignment = Alignment.CenterVertically) {
        OverflowChipRow(
            listOf(ChipSegment(chips, collapseRank = 0)),
            Modifier.weight(1f),
            // why: the buttons after the chips bring their own inset, and a grid margin before them costs the row a chip
            endMargin = Spacing.xs,
            more = { hidden -> MoreMediaChip(hidden.filterIsInstance<FeedKind>(), tag, onPick) },
        )
        views?.invoke()
        FilterButton(applied, filtersOpen, tag, onToggleFilters)
    }
}

/** The media families the quick row has no room for, in a menu; an icon alone on compact windows, like the Filters button. */
@Composable
private fun MoreMediaChip(hidden: List<FeedKind>, tag: String, onPick: (FeedKind?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(CoreRes.string.filter_media_more)
    val expansion = stringResource(if (open) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    val labelled = LocalShell.current.window.atLeastMedium
    Box {
        Tip(description, show = !labelled) {
            // why: it opens a menu and holds no pick of its own, so it is an action and not an unchecked filter
            AssistChip(
                { open = true },
                {
                    if (labelled) {
                        Text(stringResource(CoreRes.string.common_more), maxLines = 1, softWrap = false)
                    } else {
                        Icon(Icons.Default.MoreHoriz, null, Modifier.size(AssistChipDefaults.IconSize))
                    }
                },
                Modifier.testTag("$tag-media-more").semantics {
                    role = Role.DropdownList
                    contentDescription = description
                    stateDescription = expansion
                },
                trailingIcon = if (labelled) {
                    { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(AssistChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
        DropdownMenu(open, { open = false }) {
            hidden.forEach { family ->
                DropdownMenuItem(
                    { Text(stringResource(family.label)) },
                    {
                        open = false
                        onPick(family)
                    },
                    Modifier.testTag("$tag-media-${family.name}"),
                    leadingIcon = { Icon(family.itemIcon, null) },
                )
            }
        }
    }
}

/** What the media chips call this kind. */
val FeedKind.label: StringResource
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
private fun MediaChip(label: String, on: Boolean, tag: String, onClick: () -> Unit) {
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
private fun FilterButton(applied: Int, filtersOpen: Boolean, tag: String, onToggleFilters: () -> Unit) {
    val filterLabel = stringResource(CoreRes.string.filter_title)
    val appliedLabel = if (applied > 0) pluralStringResource(CoreRes.plurals.filter_applied, applied, applied) else null
    val labelled = LocalShell.current.window.atLeastMedium
    val focus = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(filtersOpen) }
    SideEffect(filtersOpen) {
        if (wasOpen && !filtersOpen) focus.requestFocus()
        wasOpen = filtersOpen
    }
    val modifier = Modifier.testTag("$tag-filter-action").semantics {
        selected = filtersOpen
        if (appliedLabel != null) contentDescription = appliedLabel
    }.focusRequester(focus)
    val container = if (filtersOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val content = if (filtersOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    if (labelled) {
        FilledTonalButton(
            onClick = onToggleFilters,
            modifier = modifier,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = container, contentColor = content),
        ) {
            Icon(Icons.Default.FilterList, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(if (applied > 0) stringResource(CoreRes.string.filter_title_applied, badgeText(applied)) else filterLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** The name of a facet over its rows in the editor, with what it means behind a help button. */
@Composable
fun FacetHeader(title: String, modifier: Modifier = Modifier, help: String? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (help != null) HelpButton(title, help, Modifier.padding(start = Spacing.xs))
    }
}

/** The value [label] of a facet in the editor, with its explicit Include and Exclude choices; neither checked (null) leaves the value out of the filter. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FacetRow(label: String, polarity: Polarity?, testTag: String, modifier: Modifier = Modifier, onSet: (Polarity?) -> Unit) {
    // why: a long name or a large font leaves no room beside the buttons, so they drop under it instead of being cut
    FlowRow(
        modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
        MultiChoiceSegmentedButtonRow {
            val includeDescription = stringResource(CoreRes.string.filter_included, label)
            val excludeDescription = stringResource(CoreRes.string.filter_excluded, label)
            SegmentedButton(
                checked = polarity == Polarity.INCLUDE,
                onCheckedChange = { onSet(if (it) Polarity.INCLUDE else null) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("$testTag-include").semantics { contentDescription = includeDescription },
            ) { Text(stringResource(CoreRes.string.common_include), maxLines = 1) }
            SegmentedButton(
                checked = polarity == Polarity.EXCLUDE,
                onCheckedChange = { onSet(if (it) Polarity.EXCLUDE else null) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("$testTag-exclude").semantics { contentDescription = excludeDescription },
            ) { Text(stringResource(CoreRes.string.filter_exclude), maxLines = 1) }
        }
    }
}
