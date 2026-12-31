package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import org.jetbrains.compose.resources.stringResource

/** The Feed's active filters as removable chips (docs/ui.md): the saved [view] the Feed shows, which the bar does not name, then one chip per choice and a Clear filters button; nothing with none. */
@Composable
internal fun FeedActiveFilters(
    applied: List<AppliedChoice>,
    installed: List<InstalledExtension>,
    groups: List<Group>,
    subscriptions: List<Subscription>,
    onRemove: (AppliedChoice) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    view: SavedViewsPicker? = null,
) = AppliedFilters(appliedFilters(applied, installed, groups, subscriptions), "feed", onRemove, onClear, modifier, view)

/** What the chips of [applied] say, in their order, an exclusion saying that it is one. */
@Composable
internal fun appliedLabels(applied: List<AppliedChoice>, installed: List<InstalledExtension>, groups: List<Group>, subscriptions: List<Subscription>): List<String> = appliedFilters(applied, installed, groups, subscriptions).map { it.label() }

@Composable
private fun appliedFilters(applied: List<AppliedChoice>, installed: List<InstalledExtension>, groups: List<Group>, subscriptions: List<Subscription>): List<AppliedFilter<AppliedChoice>> {
    val gate = LocalContentGate.current

    // why: a chip is the way to take its choice back, so one of a hidden follow stays, masked
    fun name(of: (Subscription) -> Boolean) = subscriptions.firstOrNull(of)?.let { gate.drawn(it).name }
    return applied.map { choice ->
        when (choice) {
            is AppliedChoice.Group -> AppliedFilter(choice, "group-${choice.id}", groups.firstOrNull { it.id == choice.id }?.name ?: choice.id.toString(), choice.excluded)
            is AppliedChoice.Source -> AppliedFilter(choice, "source-${choice.source}", sourceLabel(choice.source, installed), choice.excluded)
            is AppliedChoice.Category -> AppliedFilter(choice, "category-${choice.category}", categoryLabelOrSourceName(choice.category), choice.excluded)
            is AppliedChoice.Type -> AppliedFilter(choice, "type-${choice.type.name}", stringResource(choice.type.filterLabel), choice.excluded)
            is AppliedChoice.Series -> AppliedFilter(choice, "type-SERIES", stringResource(FeedKind.SERIES.label), choice.excluded)
            is AppliedChoice.Frequency -> AppliedFilter(choice, "frequency-${choice.frequency.name}", stringResource(choice.frequency.label), choice.excluded)
            is AppliedChoice.Highlight -> AppliedFilter(choice, "highlight-${choice.kind.name}", name { it.key == choice.work } ?: stringResource(choice.kind.label), excluded = false)
            is AppliedChoice.Channel -> AppliedFilter(choice, "channel-${choice.key}", name { "${it.source}/${it.creatorId}" == choice.key } ?: choice.key, excluded = false)
            AppliedChoice.HideWatched -> AppliedFilter(choice, "hide-watched", stringResource(Res.string.feed_hide_watched), excluded = false)
        }
    }
}
