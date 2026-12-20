package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.TagState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.rule
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.chipInspectable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_all_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_included
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_has_rule
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's tag bar (docs/ui.md): "All tags", the user groups, a divider, then the automatic categories in one horizontal row that scrolls
 * sideways (wheel, Shift+wheel and edge buttons through [HorizontalScrollFrame]); [filterAction] stays fixed at the trailing end.
 */
@Composable
internal fun FeedTagBar(
    scope: LibraryScope,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
    modifier: Modifier = Modifier,
    filterAction: @Composable () -> Unit,
) {
    val groups = scope.groups.orEmpty()
    val categories = scope.categories
    val selection = scope.selection
    val allSelected = selection.groupId == null && selection.excludedGroups.isEmpty() &&
        selection.categories.isEmpty() && selection.excludedCategories.isEmpty()
    val hasTags = groups.isNotEmpty() || categories.isNotEmpty()
    Row(
        modifier.fillMaxWidth().padding(end = LocalGridMargin.current),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasTags) {
            val state = rememberLazyListState()
            // why: the filter action sits outside the scroll frame, so scrolling the tags never moves it away
            HorizontalScrollFrame(state, Modifier.weight(1f)) {
                LazyRow(
                    Modifier.fillMaxWidth(),
                    state,
                    contentPadding = PaddingValues(horizontal = LocalGridMargin.current),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "all") {
                        FilterChip(
                            allSelected,
                            { onChange(scope.clearTags()) },
                            { Text(stringResource(Res.string.feed_all_tags), maxLines = 1, softWrap = false) },
                            Modifier.testTag("feed-tag-all"),
                            leadingIcon = if (allSelected) {
                                { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                null
                            },
                        )
                    }
                    items(groups, key = { "group/${it.id}" }) { group ->
                        GroupTagChip(group, scope.tagState(ScopeTag.Group(group.id)), scope, onInspect, onChange)
                    }
                    if (categories.isNotEmpty()) {
                        // why: a divider before the categories sets the automatic categories apart from the user's groups
                        item(key = "divider") { VerticalDivider(Modifier.height(Spacing.xl)) }
                        items(categories, key = { "category/$it" }) { category ->
                            CategoryTagChip(category, scope.tagState(ScopeTag.Category(category)), scope, onInspect, onChange)
                        }
                    }
                }
            }
        }
        filterAction()
    }
}

@Composable
private fun GroupTagChip(group: Group, state: TagState, scope: LibraryScope, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val tag = ScopeTag.Group(group.id)
    val excluded = state == TagState.EXCLUDED
    val on = state != TagState.OFF
    val smart = group.rule != null
    val stateLabel = tagStateLabel(state)
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    val modifier = Modifier.chipInspectable("group/${group.id}", inspectLabel) { onInspect(ChipInspect.UserGroup(group)) }
        .then(if (stateLabel == null) Modifier else Modifier.semantics { stateDescription = stateLabel })
        .testTag("feed-tag-group-${group.id}")
    FilterChip(
        on,
        { onChange(scope.tapTag(tag)) },
        { Text(group.name, maxLines = 1, softWrap = false, textDecoration = if (excluded) TextDecoration.LineThrough else null) },
        modifier,
        leadingIcon = when {
            excluded -> {
                { Icon(Icons.Default.Block, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            smart -> {
                // why: a sparkle tells a group that follows a rule (docs/library.md) from one picked by hand
                { Icon(Icons.Default.AutoAwesome, stringResource(CoreRes.string.groups_has_rule), Modifier.size(16.dp)) }
            }

            on -> {
                { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            else -> null
        },
        trailingIcon = if (state == TagState.INCLUDED && smart) {
            { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else {
            null
        },
    )
}

@Composable
private fun CategoryTagChip(category: String, state: TagState, scope: LibraryScope, onInspect: (ChipInspect) -> Unit, onChange: (FeedFilter) -> Unit) {
    val tag = ScopeTag.Category(category)
    val excluded = state == TagState.EXCLUDED
    val on = state != TagState.OFF
    val stateLabel = tagStateLabel(state)
    val inspectLabel = stringResource(CoreRes.string.groups_channels)
    val modifier = Modifier.chipInspectable("category/$category", inspectLabel) { onInspect(ChipInspect.AutoCategory(category)) }
        .then(if (stateLabel == null) Modifier else Modifier.semantics { stateDescription = stateLabel })
        .testTag("feed-tag-category-$category")
    FilterChip(
        on,
        { onChange(scope.tapTag(tag)) },
        { Text(categoryLabelOrSourceName(category), maxLines = 1, softWrap = false, textDecoration = if (excluded) TextDecoration.LineThrough else null) },
        modifier,
        leadingIcon = when {
            excluded -> {
                { Icon(Icons.Default.Block, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            on -> {
                { Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
            }

            else -> {
                { Icon(categoryIcon(category), null, Modifier.size(18.dp)) }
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
