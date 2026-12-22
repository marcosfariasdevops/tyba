package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRow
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.StringResource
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
    val hideWatchedInSettings: Boolean,
    val onHideWatched: (Boolean) -> Unit,
    val icons: Map<String, ByteArray> = emptyMap(),
    val inbox: Boolean = false,
)

private val FeedNarrowing.hideFinishedSource: StringResource
    get() = when (hideWatched) {
        hideWatchedInSettings -> Res.string.feed_hide_watched_same
        true -> Res.string.feed_hide_watched_here_hides
        false -> Res.string.feed_hide_watched_here_shows
    }

/** The Feed's quick row (docs/ui.md): the media families of [choices], and Custom while the editor's media picks or a highlight's scope fit none of them. */
@Composable
internal fun FeedQuickRow(
    choices: List<MediaChoice>,
    chip: MediaChipState,
    onPickMedia: (FeedKind?) -> Unit,
    applied: Int,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
    views: SavedViewsPicker? = null,
) = FilterQuickRow(
    families = choices.mapNotNull { it.family },
    picked = (chip as? MediaChipState.Single)?.family,
    custom = chip == MediaChipState.Custom,
    applied = applied,
    filtersOpen = filtersOpen,
    tag = "feed",
    onPick = onPickMedia,
    onToggleFilters = onToggleFilters,
    views = views?.let { { SavedViewsButton(it) } },
)

/** The [FacetRow] of a choice of the scope, which also opens the subscriptions it stands for. */
@Composable
private fun TagRow(label: String, state: TagState, testTag: String, inspect: ChipInspect, onInspect: (ChipInspect) -> Unit, onSet: (TagState) -> Unit) {
    val polarity = when (state) {
        TagState.OFF -> null
        TagState.INCLUDED -> Polarity.INCLUDE
        TagState.EXCLUDED -> Polarity.EXCLUDE
    }
    FacetRow(label, polarity, testTag, Modifier.chipInspectable(inspect, stringResource(CoreRes.string.groups_channels)) { onInspect(inspect) }) { picked ->
        onSet(
            when (picked) {
                null -> TagState.OFF
                Polarity.INCLUDE -> TagState.INCLUDED
                Polarity.EXCLUDE -> TagState.EXCLUDED
            },
        )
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

/** The switch that hides finished items in this view alone, which says whether the view or Settings holds. */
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
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(narrowing.hideFinishedSource), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
        FacetHeader(stringResource(CoreRes.string.groups_title))
        groups.forEach { g ->
            val tag = ScopeTag.Group(g.id)
            TagRow(g.name, scope.tagState(tag), "feed-filter-group-${g.id}", ChipInspect.UserGroup(g), onInspect) { onChange(scope.withTag(tag, it)) }
        }
    }
    if (showTypes) {
        FacetHeader(stringResource(CoreRes.string.groups_content_types))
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
        FacetHeader(stringResource(CoreRes.string.filter_sources))
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    if (!narrowing.inbox) HideFinishedRow(narrowing)
    FacetHeader(stringResource(CoreRes.string.feed_frequency), help = stringResource(Res.string.feed_frequency_help))
    frequencies.forEach { f ->
        val tag = ScopeTag.Frequency(f)
        TagRow(stringResource(f.label), scope.tagState(tag), "feed-filter-frequency-${f.name}", ChipInspect.Frequency(f), onInspect) { onChange(scope.withTag(tag, it)) }
    }
    if (scope.categories.isNotEmpty()) {
        FacetHeader(stringResource(CoreRes.string.groups_categories))
        scope.categories.forEach { c ->
            val tag = ScopeTag.Category(c)
            TagRow(categoryLabelOrSourceName(c), scope.tagState(tag), "feed-filter-category-$c", ChipInspect.AutoCategory(c), onInspect) { onChange(scope.withTag(tag, it)) }
        }
    }
}
