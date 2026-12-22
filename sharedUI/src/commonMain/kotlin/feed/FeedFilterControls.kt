package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HelpButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_include
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What narrows the feed besides the chips of [LibraryScope]: the sources it comes from, their icons, and Hide finished (docs/ui.md).
 * [inbox] leaves the panel with what the Inbox reads: groups, types and sources.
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
 * The Feed's one quick row (docs/ui.md): single-select media chips (All, the followed families, and Custom while the editor's media picks
 * or a highlight's scope fit none of them), with the Filters button fixed at the trailing end. The button is a tonal icon button on compact windows and a
 * labelled tonal button from medium width; it stays selected while the editor shows and takes the focus back when it closes.
 */
@Composable
internal fun FeedQuickRow(
    choices: List<MediaChoice>,
    chip: MediaChipState,
    onPickMedia: (Family?) -> Unit,
    applied: Int,
    filtersOpen: Boolean,
    onToggleFilters: () -> Unit,
) {
    val state = rememberScrollState()
    Row(Modifier.fillMaxWidth().padding(end = LocalGridMargin.current), verticalAlignment = Alignment.CenterVertically) {
        HorizontalScrollFrame(state, Modifier.weight(1f)) {
            // why: a handful of fixed chips; a lazy row would give the Feed a second scroll-to-index container
            Row(
                Modifier.fillMaxWidth().horizontalScroll(state).padding(horizontal = LocalGridMargin.current),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                choices.forEach { choice ->
                    val family = choice.family
                    val on = if (family == null) chip == MediaChipState.All else chip == MediaChipState.Single(family)
                    MediaChip(stringResource(family.label), on, "feed-media-${family?.name ?: "all"}") { onPickMedia(family) }
                }
                if (chip == MediaChipState.Custom) {
                    // why: a mix of media must not read as All; the chip leads to the editor, and it is the row's last, so a narrow window scrolls to it
                    val shown = remember { BringIntoViewRequester() }
                    LaunchedEffect(shown) { shown.bringIntoView() }
                    Box(Modifier.bringIntoViewRequester(shown)) { MediaChip(stringResource(Res.string.feed_media_custom), true, "feed-media-custom", onToggleFilters) }
                }
            }
        }
        FilterAction(applied, filtersOpen, onToggleFilters)
    }
}

internal val Family?.label
    get() = when (this) {
        null -> CoreRes.string.feed_kind_all
        Family.VIDEOS -> CoreRes.string.feed_kind_videos
        Family.COMICS -> CoreRes.string.feed_kind_comics
        Family.MUSIC -> CoreRes.string.feed_kind_music
    }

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

/**
 * The Feed filter editor's body: offered groups, types (unless the picked type feed already fixes them, [showTypes] false), sources, then,
 * outside the Inbox, Hide finished, frequencies and categories. Every change edits the staged draft.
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
        }
    }
    if (narrowing.sources.size > 1) {
        PanelHeader(stringResource(Res.string.feed_sources))
        narrowing.sources.forEach { s -> SourceRow(narrowing, s) }
    }
    if (narrowing.inbox) return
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
