package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValueChip
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterQuickRow
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_here_hides
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_here_shows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_same
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_sources_only_shown
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_category
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_type
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What narrows the feed besides the chips of [LibraryScope]: the sources it comes from and Hide finished (docs/ui.md),
 * which the [inbox] leaves out, since it lists what is pending.
 */
internal class FeedNarrowing(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val picked: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val hideWatchedInSettings: Boolean,
    val onHideWatched: (Boolean) -> Unit,
    val inbox: Boolean = false,
)

private val FeedNarrowing.hideFinishedSource: StringResource
    get() = when (hideWatched) {
        hideWatchedInSettings -> Res.string.feed_hide_watched_same
        true -> Res.string.feed_hide_watched_here_hides
        false -> Res.string.feed_hide_watched_here_shows
    }

/** The Feed's quick row (docs/ui.md): the media families of [choices], and the mix the editor's media picks ([shownMedia]) or a highlight's scope make while they fit none of them. */
@Composable
internal fun FeedQuickRow(
    choices: List<MediaChoice>,
    chip: MediaChipState,
    onPickMedia: (FeedKind?) -> Unit,
    applied: Int,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
    shownMedia: Int = 0,
    views: SavedViewsPicker? = null,
) = FilterQuickRow(
    families = choices.mapNotNull { it.family },
    picked = (chip as? MediaChipState.Single)?.family,
    custom = chip == MediaChipState.Custom,
    shownMedia = shownMedia,
    applied = applied,
    filtersOpen = filtersOpen,
    tag = "feed",
    onPick = onPickMedia,
    onToggleFilters = onToggleFilters,
    views = views?.let { { SavedViewsButton(it) } },
)

/** The chip of a choice of the [scope], which also opens the subscriptions it stands for. */
@Composable
private fun TagChip(label: String, tag: ScopeTag, scope: LibraryScope, tap: Polarity, testTag: String, inspect: ChipInspect, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val polarity = when (scope.tagState(tag)) {
        TagState.OFF -> null
        TagState.INCLUDED -> Polarity.INCLUDE
        TagState.EXCLUDED -> Polarity.EXCLUDE
    }
    FacetValueChip(label, polarity, tap, testTag, Modifier.chipInspectable(inspect, stringResource(CoreRes.string.groups_channels)) { onInspect(inspect) }) { picked ->
        val next = when (picked) {
            null -> TagState.OFF
            Polarity.INCLUDE -> TagState.INCLUDED
            Polarity.EXCLUDE -> TagState.EXCLUDED
        }
        onChange(scope.withTag(tag, next))
    }
}

/** What the Feed's filters call the items of this type, as the media families are called. */
internal val ContentType.filterLabel: StringResource get() = FeedKind.entries.firstOrNull { it.types.singleOrNull() == this }?.label ?: if (this == ContentType.VIDEO) FeedKind.VIDEOS.label else typeLabel(this)

/** The switch that hides finished items in this view alone, which says whether the view or Settings holds. */
@Composable
private fun HideFinishedRow(narrowing: FeedNarrowing) {
    val label = stringResource(Res.string.feed_hide_watched)
    Row(
        Modifier.fillMaxWidth().padding(top = Spacing.sm).heightIn(min = 48.dp).toggleable(narrowing.hideWatched, role = Role.Switch) { narrowing.onHideWatched(it) }
            .testTag("feed-filter-hide-watched"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
                HelpButton(label, stringResource(Res.string.feed_hide_watched_help), Modifier.padding(start = Spacing.xs))
            }
            Text(stringResource(narrowing.hideFinishedSource), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(narrowing.hideWatched, null)
    }
}

/**
 * The Feed filter editor's body: types (unless the picked type feed already fixes them, [showTypes] false), offered groups, sources, frequencies, Hide finished
 * outside the Inbox, and last the categories, which can be many. A tap on a chip does what [tap] says; every change edits the staged draft.
 */
@Composable
internal fun FeedFilterPanel(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    tap: Polarity,
    showTypes: Boolean,
    frequencies: List<UploadFrequency>,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
) {
    val chip: @Composable (String, ScopeTag, String, ChipInspect) -> Unit = { label, tag, id, inspect -> TagChip(label, tag, scope, tap, "feed-filter-$id", inspect, onInspect, onChange) }
    if (showTypes) {
        FacetGroup(stringResource(CoreRes.string.filter_type)) {
            ContentType.entries.forEach { t ->
                chip(stringResource(t.filterLabel), ScopeTag.Type(t), "type-${t.name}", ChipInspect.Type(t))
                // why: a series' videos and lives are a family of their own, so its chip follows the two types it is split from
                if (t == ContentType.LIVE) chip(stringResource(FeedKind.SERIES.label), ScopeTag.Series, "type-SERIES", ChipInspect.Series)
            }
        }
    }
    val groups = scope.groups.orEmpty()
    if (groups.isNotEmpty()) {
        FacetGroup(stringResource(CoreRes.string.filter_group)) {
            groups.forEach { g -> chip(g.name, ScopeTag.Group(g.id), "group-${g.id}", ChipInspect.UserGroup(g)) }
        }
    }
    if (narrowing.sources.size > 1 || narrowing.picked.isNotEmpty()) {
        // why: the Feed keeps the sources it is told and cannot leave one out, so while a tap hides, the chips rest and say why
        val shows = tap == Polarity.INCLUDE
        FacetGroup(stringResource(CoreRes.string.filter_source), note = if (shows) null else stringResource(Res.string.feed_sources_only_shown)) {
            narrowing.sources.forEach { s ->
                FacetValueChip(sourceLabel(s, narrowing.installed), Polarity.INCLUDE.takeIf { s in narrowing.picked }, Polarity.INCLUDE, "feed-filter-source-$s", enabled = shows) { narrowing.onToggleSource(s) }
            }
        }
    }
    if (frequencies.isNotEmpty()) {
        FacetGroup(stringResource(CoreRes.string.feed_frequency), help = stringResource(Res.string.feed_frequency_help)) {
            frequencies.forEach { f -> chip(stringResource(f.label), ScopeTag.Frequency(f), "frequency-${f.name}", ChipInspect.Frequency(f)) }
        }
    }
    if (!narrowing.inbox) HideFinishedRow(narrowing)
    if (scope.categories.isNotEmpty()) {
        FacetGroup(stringResource(CoreRes.string.filter_category)) {
            scope.categories.forEach { c -> chip(categoryLabelOrSourceName(c), ScopeTag.Category(c), "category-$c", ChipInspect.AutoCategory(c)) }
        }
    }
}
