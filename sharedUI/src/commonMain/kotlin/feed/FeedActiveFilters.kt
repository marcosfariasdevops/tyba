package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.sourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_audiobook
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_podcast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_active_remove_exclusion
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_active_remove_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_clear_filters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.local_source_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_rss
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val CLOSE_TARGET = 48

/**
 * The Feed's applied advanced filters as removable chips (docs/ui.md): nothing while [applied] is empty, else one
 * Material 3 [InputChip] per choice in a horizontally scrolling row, followed by a Clear filters button.
 */
@Composable
internal fun FeedActiveFilters(
    applied: List<AppliedChoice>,
    installed: List<InstalledExtension>,
    onRemove: (AppliedChoice) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (applied.isEmpty()) return
    val rssLabel = stringResource(CoreRes.string.source_rss)
    val localLabel = stringResource(CoreRes.string.local_source_name)
    // why: labels follow the applied list, not a lambda that runs whenever the row lays out
    val chips = remember(applied, installed, rssLabel, localLabel) {
        applied.map { choice ->
            when (choice) {
                is AppliedChoice.Source -> ActiveFilterChip(
                    choice = choice,
                    key = "source/${choice.source}",
                    tag = "feed-active-source-${choice.source}",
                    label = FilterLabel.Literal(sourceName(choice.source, installed, rssLabel, choice.source, localLabel)),
                    excluded = false,
                )

                is AppliedChoice.Type -> ActiveFilterChip(
                    choice = choice,
                    key = "type/${choice.type.name}",
                    tag = "feed-active-type-${choice.type.name}",
                    label = FilterLabel.Resource(choice.type.chipLabel),
                    excluded = choice.excluded,
                )

                is AppliedChoice.Frequency -> ActiveFilterChip(
                    choice = choice,
                    key = "frequency/${choice.frequency.name}",
                    tag = "feed-active-frequency-${choice.frequency.name}",
                    label = FilterLabel.Resource(choice.frequency.label),
                    excluded = choice.excluded,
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

@Composable
private fun ActiveFilterChipView(chip: ActiveFilterChip, onRemove: (AppliedChoice) -> Unit) {
    val label = when (val text = chip.label) {
        is FilterLabel.Literal -> text.value
        is FilterLabel.Resource -> stringResource(text.resource)
    }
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
        .semantics {
            contentDescription = removeLabel
            if (excludedLabel != null) stateDescription = excludedLabel
        }
    InputChip(
        selected = false,
        onClick = { onRemove(chip.choice) },
        label = {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (chip.excluded) TextDecoration.LineThrough else null,
            )
        },
        modifier = modifier,
        leadingIcon = if (chip.excluded) {
            { Icon(Icons.Default.Block, null, Modifier.size(18.dp)) }
        } else {
            null
        },
        trailingIcon = {
            Box(
                Modifier.size(CLOSE_TARGET.dp).clickable(role = Role.Button) { onRemove(chip.choice) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, null, Modifier.size(18.dp))
            }
        },
    )
}

private val ContentType.chipLabel: StringResource
    get() = when (this) {
        ContentType.VIDEO -> Res.string.browse_type_video
        ContentType.LIVE -> Res.string.browse_type_live
        ContentType.MUSIC -> Res.string.browse_type_music
        ContentType.PODCAST -> Res.string.browse_type_podcast
        ContentType.COMIC -> Res.string.browse_type_comic
        ContentType.BOOK -> Res.string.browse_type_book
        ContentType.AUDIOBOOK -> Res.string.browse_type_audiobook
    }

private class ActiveFilterChip(val choice: AppliedChoice, val key: String, val tag: String, val label: FilterLabel, val excluded: Boolean)

private sealed interface FilterLabel {
    data class Literal(val value: String) : FilterLabel

    data class Resource(val resource: StringResource) : FilterLabel
}
