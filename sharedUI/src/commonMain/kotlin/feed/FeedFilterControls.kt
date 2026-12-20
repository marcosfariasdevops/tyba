package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_sources_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categorySegment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.stringResource

/** What narrows the feed besides the chips of [LibraryScope]: the sources it comes from and hide watched (docs/ui.md). */
internal class FeedNarrowing(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val picked: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val onHideWatched: (Boolean) -> Unit,
)

/** Material's filter chip with a menu: the sources to show, several at once, the menu staying open as they are ticked. */
@Composable
private fun SourceMenuChip(n: FeedNarrowing) = Box {
    var open by remember { mutableStateOf(false) }
    val picked = n.sources.filter { it in n.picked }
    val label = when (picked.size) {
        0 -> stringResource(Res.string.feed_filter_sources)
        1 -> sourceLabel(picked.single(), n.installed)
        else -> stringResource(Res.string.feed_filter_sources_count, picked.size)
    }
    FilterChip(
        picked.isNotEmpty(),
        { open = true },
        { Text(label) },
        Modifier.testTag("feed-source-chip"),
        leadingIcon = if (picked.isNotEmpty()) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    DropdownMenu(open, { open = false }) {
        n.sources.forEach { s ->
            val on = s in n.picked
            DropdownMenuItem(
                { Text(sourceLabel(s, n.installed)) },
                { n.onToggleSource(s) },
                Modifier.semantics { selected = on }.testTag("feed-source-$s"),
                trailingIcon = { Checkbox(on, null) },
            )
        }
    }
}

@Composable
private fun narrowingSegment(n: FeedNarrowing) = ChipSegment(
    listOfNotNull(
        if (n.sources.size > 1) RowChip("sources", n.picked.isNotEmpty()) { SourceMenuChip(n) } else null,
        RowChip("hide-watched", n.hideWatched) {
            FilterChip(
                n.hideWatched,
                { n.onHideWatched(!n.hideWatched) },
                { Text(stringResource(Res.string.feed_hide_watched)) },
                Modifier.testTag("feed-hide-watched"),
                leadingIcon = if (n.hideWatched) {
                    { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        },
    ),
    collapseRank = 1,
    title = stringResource(Res.string.feed_filter),
    divider = true,
)

// why: on a narrow row, categories and frequencies go behind the filter icon first, then groups, then types
@Composable
internal fun FilterBar(scope: LibraryScope, narrowing: FeedNarrowing, kind: FeedKind, frequencies: List<UploadFrequency>, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val filter = scope.selection
    val groups = scope.groups.orEmpty()
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    val types = ChipSegment(
        ContentType.entries.map { t ->
            val tag = ScopeTag.Type(t)
            val state = scope.tagState(tag)
            RowChip("type/$t", state != TagState.OFF) {
                TagFilterChip(
                    stringResource(typeLabel(t)),
                    state,
                    Modifier.chipInspectable("type/$t", inspectLabel) { onInspect(ChipInspect.Type(t)) }.testTag("feed-chip-type-${t.name}"),
                ) { onChange(scope.tapTag(tag)) }
            }
        },
        // why: types collapse only when nothing else is left to, so the filter icon chip stays on screen on the narrowest phone
        collapseRank = 2,
        title = stringResource(CoreRes.string.groups_content_types),
        divider = true,
    )
    OverflowChipRow(
        listOfNotNull(
            if (groups.isEmpty()) {
                null
            } else {
                groupSegment(
                    groups,
                    filter.groupId,
                    stringResource(CoreRes.string.groups_title),
                    onInspect = { onInspect(ChipInspect.UserGroup(it)) },
                    stateOf = { scope.tagState(ScopeTag.Group(it.id)) },
                    onTap = { onChange(scope.tapTag(ScopeTag.Group(it.id))) },
                ) { onChange(scope.selectGroup(it)) }
            },
            // why: a type feed already narrows the types, so its chips would only repeat the switcher
            if (kind.types.isEmpty()) types else null,
            narrowingSegment(narrowing),
            frequencySegment(frequencies, scope, onInspect) { tag -> onChange(scope.tapTag(tag)) },
            categorySegment(
                scope.categories,
                filter.categories,
                stringResource(CoreRes.string.groups_categories),
                onInspect = { onInspect(ChipInspect.AutoCategory(it)) },
                stateOf = { scope.tagState(ScopeTag.Category(it)) },
                onTap = { onChange(scope.tapTag(ScopeTag.Category(it))) },
            ) { c -> onChange(scope.toggleCategory(c)) },
        ),
        overflow = { FeedFilterPanel(scope, narrowing, kind, frequencies, onChange) },
    )
}

@Composable
private fun frequencySegment(offered: List<UploadFrequency>, scope: LibraryScope, onInspect: (ChipInspect) -> Unit, onTap: (ScopeTag.Frequency) -> Unit) = ChipSegment(
    offered.map { f ->
        val tag = ScopeTag.Frequency(f)
        val state = scope.tagState(tag)
        RowChip("frequency/$f", state != TagState.OFF) {
            val inspectLabel = stringResource(CoreRes.string.groups_channels)
            TagFilterChip(
                stringResource(f.label),
                state,
                Modifier.chipInspectable("frequency/$f", inspectLabel) { onInspect(ChipInspect.Frequency(f)) }.testTag("feed-chip-frequency-${f.name}"),
            ) { onTap(tag) }
        }
    },
    collapseRank = 0,
    title = stringResource(Res.string.feed_frequency),
    divider = true,
    help = stringResource(Res.string.feed_frequency_help),
)

@Composable
private fun TagFilterChip(label: String, state: TagState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val excluded = state == TagState.EXCLUDED
    val on = state != TagState.OFF
    val stateLabel = tagStateLabel(state)
    val described = stateLabel?.let { labelText -> modifier.semantics { stateDescription = labelText } } ?: modifier
    FilterChip(
        on,
        onClick,
        { Text(label, textDecoration = if (excluded) TextDecoration.LineThrough else null) },
        modifier = described,
        leadingIcon = when {
            excluded -> {
                { Icon(Icons.Default.Block, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            on -> {
                { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            else -> null
        },
    )
}

@Composable
private fun tagStateLabel(state: TagState): String? = when (state) {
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
private fun TagRow(label: String, state: TagState, testTag: String, onSet: (TagState) -> Unit) {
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
    Row(
        Modifier.fillMaxWidth().triStateToggleable(state = checked, role = Role.Checkbox) { onSet(next) }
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
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { narrowing.onToggleSource(source) }
            .testTag("feed-filter-source-$source")
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, null)
        Text(sourceLabel(source, narrowing.installed), Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FeedFilterPanel(scope: LibraryScope, narrowing: FeedNarrowing, kind: FeedKind, frequencies: List<UploadFrequency>, onChange: (FeedFilter) -> Unit) {
    val groups = scope.groups.orEmpty()
    if (groups.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_title))
        groups.forEach { g ->
            val tag = ScopeTag.Group(g.id)
            TagRow(g.name, scope.tagState(tag), "feed-filter-group-${g.id}") { onChange(scope.withTag(tag, it)) }
        }
    }
    if (kind.types.isEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_content_types))
        ContentType.entries.forEach { t ->
            val tag = ScopeTag.Type(t)
            TagRow(stringResource(typeLabel(t)), scope.tagState(tag), "feed-filter-type-${t.name}") { onChange(scope.withTag(tag, it)) }
        }
    }
    PanelHeader(stringResource(Res.string.feed_filter))
    if (narrowing.sources.size > 1) {
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    Box(Modifier.testTag("feed-filter-hide-watched")) {
        SwitchRow(stringResource(Res.string.feed_hide_watched), checked = narrowing.hideWatched, onChange = narrowing.onHideWatched)
    }
    PanelHeader(stringResource(Res.string.feed_frequency), stringResource(Res.string.feed_frequency_help))
    frequencies.forEach { f ->
        val tag = ScopeTag.Frequency(f)
        TagRow(stringResource(f.label), scope.tagState(tag), "feed-filter-frequency-${f.name}") { onChange(scope.withTag(tag, it)) }
    }
    if (scope.categories.isNotEmpty()) {
        PanelHeader(stringResource(CoreRes.string.groups_categories))
        scope.categories.forEach { c ->
            val tag = ScopeTag.Category(c)
            TagRow(categoryLabelOrSourceName(c), scope.tagState(tag), "feed-filter-category-$c") { onChange(scope.withTag(tag, it)) }
        }
    }
}
