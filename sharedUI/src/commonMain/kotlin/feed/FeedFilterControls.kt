package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filters_applied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What narrows the feed besides the chips of [LibraryScope]: the sources it comes from, their icons, and Hide finished (docs/ui.md). */
internal class FeedNarrowing(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val picked: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val onHideWatched: (Boolean) -> Unit,
    val icons: Map<String, ByteArray> = emptyMap(),
)

/**
 * The Feed tag bar's fixed filter action: a tonal icon button on compact windows and a labelled tonal button from medium width.
 * It toggles the filter panel whose open state [FeedScreen] owns; the action stays selected while the panel shows.
 */
@Composable
internal fun FilterBar(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    kind: FeedKind,
    frequencies: List<UploadFrequency>,
    applied: Int,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
) {
    val filterLabel = stringResource(Res.string.feed_filter)
    val appliedLabel = if (applied > 0) pluralStringResource(Res.plurals.feed_filters_applied, applied, applied) else null
    val labelled = LocalShell.current.window.atLeastMedium
    val focus = remember { FocusRequester() }
    var wasOpen by remember { mutableStateOf(filtersOpen) }
    SideEffect(filtersOpen) {
        if (wasOpen && !filtersOpen) focus.requestFocus()
        wasOpen = filtersOpen
    }
    FeedTagBar(
        scope,
        onInspect,
        onChange,
        filterAction = {
            val modifier = Modifier.testTag("feed-filter-action").semantics {
                selected = filtersOpen
                if (appliedLabel != null) contentDescription = appliedLabel
            }.focusRequester(focus)
            if (labelled) {
                FilledTonalButton(
                    onClick = onToggleFilters,
                    modifier = modifier,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (filtersOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (filtersOpen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Icon(Icons.Default.FilterList, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(filterLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (applied > 0) {
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Badge { Text(filterBadge(applied)) }
                    }
                }
            } else {
                FilledTonalIconButton(
                    onClick = onToggleFilters,
                    modifier = modifier,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (filtersOpen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (filtersOpen) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    if (applied > 0) {
                        BadgedBox(badge = { Badge { Text(filterBadge(applied)) } }) {
                            Icon(Icons.Default.FilterList, null)
                        }
                    } else {
                        Icon(Icons.Default.FilterList, filterLabel)
                    }
                }
            }
        },
    )
}

private fun filterBadge(applied: Int): String = if (applied > 99) "99+" else "$applied"

@Composable
internal fun tagStateLabel(state: TagState): String? = when (state) {
    TagState.INCLUDED -> stringResource(CoreRes.string.common_included)
    TagState.EXCLUDED -> stringResource(CoreRes.string.common_excluded)
    TagState.OFF -> null
}

@Composable
private fun PanelHeader(title: String, help: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (help != null) HelpButton(title, help, Modifier.padding(start = Spacing.xs))
    }
}

@Composable
private fun TagRow(label: String, state: TagState, testTag: String, inspect: ChipInspect, onInspect: (ChipInspect) -> Unit, onSet: (TagState) -> Unit) {
    val next = when (state) {
        TagState.OFF -> TagState.INCLUDED
        TagState.INCLUDED -> TagState.EXCLUDED
        TagState.EXCLUDED -> TagState.OFF
    }
    val checked = when (state) {
        TagState.OFF -> ToggleableState.Off
        TagState.INCLUDED -> ToggleableState.On
        TagState.EXCLUDED -> ToggleableState.Indeterminate
    }
    val described = tagStateLabel(state) ?: stringResource(CoreRes.string.common_off)
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .chipInspectable(inspect, inspectLabel) { onInspect(inspect) }
            .triStateToggleable(state = checked, role = Role.Checkbox) { onSet(next) }
            .semantics { stateDescription = described }
            .testTag(testTag)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TriStateCheckbox(checked, null)
        Text(
            label,
            Modifier.padding(start = Spacing.sm),
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (state == TagState.EXCLUDED) TextDecoration.LineThrough else null,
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

/** The Feed filter panel's body: offered groups, types, sources, Hide finished, frequencies and categories, editable in place. */
@Composable
internal fun FeedFilterPanel(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    kind: FeedKind,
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
    if (kind.types.isEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_content_types))
        ContentType.entries.forEach { t ->
            val tag = ScopeTag.Type(t)
            TagRow(stringResource(typeLabel(t)), scope.tagState(tag), "feed-filter-type-${t.name}", ChipInspect.Type(t), onInspect) { onChange(scope.withTag(tag, it)) }
        }
    }
    if (narrowing.sources.size > 1) {
        PanelHeader(stringResource(Res.string.feed_sources))
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    val hideLabel = stringResource(Res.string.feed_hide_watched)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).toggleable(narrowing.hideWatched, role = Role.Switch) { narrowing.onHideWatched(it) }
                .testTag("feed-filter-hide-watched")
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(hideLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(narrowing.hideWatched, null)
        }
        HelpButton(hideLabel, stringResource(Res.string.feed_hide_watched_help), Modifier.padding(start = Spacing.xs, end = Spacing.md))
    }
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
