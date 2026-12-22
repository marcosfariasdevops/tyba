package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_active_remove_exclusion
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_active_remove_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_clear_filters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_excluded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.local_source_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_rss
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's active filters as removable chips (docs/ui.md): nothing while [applied] is empty, else one
 * Material 3 [InputChip] per choice in a horizontally scrolling row, followed by a Clear filters button.
 */
@Composable
internal fun FeedActiveFilters(
    applied: List<AppliedChoice>,
    installed: List<InstalledExtension>,
    groups: List<Group>,
    subscriptions: List<Subscription>,
    onRemove: (AppliedChoice) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (applied.isEmpty()) return
    val chips = rememberChips(applied, installed, groups, subscriptions)
    val state = rememberLazyListState()
    val clearLabel = stringResource(Res.string.feed_clear_filters)
    HorizontalScrollFrame(state, modifier.testTag("feed-active-filters")) {
        LazyRow(
            Modifier.fillMaxWidth(),
            state = state,
            contentPadding = PaddingValues(horizontal = LocalGridMargin.current),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(chips, key = { it.key }) { chip -> ActiveFilterChipView(chip, onRemove) }
            item(key = "clear") {
                TextButton(onClick = onClear, modifier = Modifier.testTag("feed-active-clear")) {
                    Text(clearLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** What the chips of [applied] say, in their order, an exclusion saying that it is one. */
@Composable
internal fun appliedLabels(applied: List<AppliedChoice>, installed: List<InstalledExtension>, groups: List<Group>, subscriptions: List<Subscription>): List<String> = rememberChips(applied, installed, groups, subscriptions).map { chip -> chip.shownLabel() }

@Composable
private fun rememberChips(applied: List<AppliedChoice>, installed: List<InstalledExtension>, groups: List<Group>, subscriptions: List<Subscription>): List<ActiveFilterChip> {
    val rssLabel = stringResource(CoreRes.string.source_rss)
    val localLabel = stringResource(CoreRes.string.local_source_name)
    // why: labels follow the applied list, not a lambda that runs whenever the row lays out
    return remember(applied, installed, groups, subscriptions, rssLabel, localLabel) {
        applied.map { choice ->
            when (choice) {
                is AppliedChoice.Group -> ActiveFilterChip(
                    choice = choice,
                    key = "group/${choice.id}",
                    tag = "feed-active-group-${choice.id}",
                    label = FilterLabel.Literal(groups.firstOrNull { it.id == choice.id }?.name ?: choice.id.toString()),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Source -> ActiveFilterChip(
                    choice = choice,
                    key = "source/${choice.source}",
                    tag = "feed-active-source-${choice.source}",
                    label = FilterLabel.Literal(sourceName(choice.source, installed, rssLabel, choice.source, localLabel)),
                    excluded = false,
                )

                is AppliedChoice.Category -> ActiveFilterChip(
                    choice = choice,
                    key = "category/${choice.category}",
                    tag = "feed-active-category-${choice.category}",
                    label = FilterLabel.Category(choice.category),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Type -> ActiveFilterChip(
                    choice = choice,
                    key = "type/${choice.type.name}",
                    tag = "feed-active-type-${choice.type.name}",
                    label = FilterLabel.Resource(typeLabel(choice.type)),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Series -> ActiveFilterChip(
                    choice = choice,
                    key = "type/SERIES",
                    tag = "feed-active-type-SERIES",
                    label = FilterLabel.Resource(FeedKind.SERIES.itemLabel),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Frequency -> ActiveFilterChip(
                    choice = choice,
                    key = "frequency/${choice.frequency.name}",
                    tag = "feed-active-frequency-${choice.frequency.name}",
                    label = FilterLabel.Resource(choice.frequency.label),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Highlight -> ActiveFilterChip(
                    choice = choice,
                    key = "highlight/${choice.kind.name}",
                    tag = "feed-active-highlight-${choice.kind.name}",
                    label = subscriptions.firstOrNull { it.key == choice.work }?.let { FilterLabel.Literal(it.name) } ?: FilterLabel.Resource(choice.kind.label),
                    excluded = false,
                )

                is AppliedChoice.Channel -> ActiveFilterChip(
                    choice = choice,
                    key = "channel/${choice.key}",
                    tag = "feed-active-channel-${choice.key}",
                    label = FilterLabel.Literal(subscriptions.firstOrNull { "${it.source}/${it.creatorId}" == choice.key }?.name ?: choice.key),
                    excluded = false,
                )

                AppliedChoice.HideWatched -> ActiveFilterChip(
                    choice = choice,
                    key = "hide-watched",
                    tag = "feed-active-hide-watched",
                    label = FilterLabel.Resource(Res.string.feed_hide_watched),
                    excluded = false,
                )
            }
        }
    }
}

@Composable
private fun ActiveFilterChip.name(): String = when (val text = label) {
    is FilterLabel.Category -> categoryLabelOrSourceName(text.category)
    is FilterLabel.Literal -> text.value
    is FilterLabel.Resource -> stringResource(text.resource)
}

// why: an exclusion reads as such in words, never by colour or an icon alone
@Composable
private fun ActiveFilterChip.shownLabel(): String = if (excluded) stringResource(Res.string.feed_filter_excluded, name()) else name()

@Composable
private fun ActiveFilterChipView(chip: ActiveFilterChip, onRemove: (AppliedChoice) -> Unit) {
    val label = chip.name()
    val removeLabel = stringResource(
        if (chip.excluded) Res.string.feed_active_remove_exclusion else Res.string.feed_active_remove_filter,
        label,
    )
    val excludedLabel = if (chip.excluded) stringResource(CoreRes.string.common_excluded) else null
    val modifier = Modifier.testTag(chip.tag)
        .onPreviewKeyEvent { event ->
            val remove = event.type == KeyEventType.KeyDown && (event.key == Key.Backspace || event.key == Key.Delete)
            if (remove) onRemove(chip.choice)
            remove
        }
        .minimumInteractiveComponentSize()
        .semantics {
            contentDescription = removeLabel
            if (excludedLabel != null) stateDescription = excludedLabel
        }
    val shownLabel = chip.shownLabel()
    InputChip(
        selected = false,
        onClick = { onRemove(chip.choice) },
        label = {
            Text(shownLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        modifier = modifier,
        leadingIcon = if (chip.excluded) {
            { Icon(Icons.Default.Block, null, Modifier.size(18.dp).testTag("feed-active-excluded")) }
        } else {
            null
        },
        trailingIcon = {
            Icon(Icons.Default.Close, null, Modifier.size(18.dp))
        },
    )
}

private class ActiveFilterChip(val choice: AppliedChoice, val key: String, val tag: String, val label: FilterLabel, val excluded: Boolean)

private sealed interface FilterLabel {
    data class Literal(val value: String) : FilterLabel

    data class Category(val category: String) : FilterLabel

    data class Resource(val resource: StringResource) : FilterLabel
}
