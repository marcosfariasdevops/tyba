package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipPopup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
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

@Composable
internal fun FilterBar(scope: LibraryScope, narrowing: FeedNarrowing, kind: FeedKind, frequencies: List<UploadFrequency>, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val filterLabel = stringResource(Res.string.feed_filter)
    FeedTagBar(
        scope,
        onInspect,
        onChange,
        filterAction = {
            Box {
                FilledTonalIconButton(
                    { open = true },
                    Modifier.testTag("feed-filter-action").semantics { selected = open },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (open) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (open) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) { Icon(Icons.Default.FilterList, filterLabel) }
                if (open) ChipPopup({ open = false }) { FeedFilterPanel(scope, narrowing, kind, frequencies, onChange) }
            }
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
