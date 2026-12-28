package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_hidden
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_remove_exclusion
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_changed
import org.jetbrains.compose.resources.stringResource

/** One choice [T] that narrows a list, as a chip: [id] tells it from the others and ends its test tag, [name] is what it picks or, [excluded], leaves out. */
@Immutable
class AppliedFilter<out T>(val choice: T, val id: String, val name: String, val excluded: Boolean) {
    /** What the chip says: an exclusion says that it is one in words, never by colour or an icon alone. */
    @Composable
    fun label(): String = if (excluded) stringResource(CoreRes.string.filter_excluded, name) else name
}

/**
 * What narrows a list as removable chips (docs/ui.md): nothing while [filters] is empty, else one Material 3 [InputChip] per choice in a horizontally scrolling
 * row, followed by a Clear filters button. [view] is the saved view the list shows, for a list whose view is named nowhere else: it comes first, and removing it
 * goes back to the default. While SFW mode is on, its chip leads the row and turns it off; Clear filters leaves it. [tag] names the list in the test tags.
 */
@Composable
fun <T> AppliedFilters(filters: List<AppliedFilter<T>>, tag: String, onRemove: (T) -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier, view: SavedViewsPicker? = null) {
    val active = view?.views?.active
    val sfw = LocalSfwSwitch.current
    val sfwOn = sfw.toggle.offered && sfw.toggle.on
    if (filters.isEmpty() && active == null && !sfwOn) return
    val state = rememberLazyListState()
    val clearLabel = stringResource(CoreRes.string.filter_clear)
    HorizontalScrollFrame(state, modifier.testTag("$tag-active-filters")) {
        LazyRow(
            Modifier.fillMaxWidth(),
            state = state,
            contentPadding = PaddingValues(horizontal = LocalGridMargin.current),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sfwOn) {
                item(key = "sfw") {
                    AppliedFilterChip(AppliedFilter(Unit, "sfw", stringResource(CoreRes.string.sfw_mode), excluded = false), tag) { sfw.set(false) }
                }
            }
            if (view != null && active != null) {
                item(key = "view") {
                    val name = if (view.views.changed) stringResource(CoreRes.string.views_changed, active.name) else active.name
                    AppliedFilterChip(AppliedFilter(active, "view", name, excluded = false), tag) { view.events.open(null) }
                }
            }
            items(filters, key = { it.id }) { filter -> AppliedFilterChip(filter, tag) { onRemove(filter.choice) } }
            // why: a view alone goes with its own chip
            if (filters.isNotEmpty()) {
                item(key = "clear") {
                    TextButton(onClick = onClear, modifier = Modifier.testTag("$tag-active-clear")) {
                        Text(clearLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppliedFilterChip(filter: AppliedFilter<*>, tag: String, onRemove: () -> Unit) {
    val removeLabel = stringResource(if (filter.excluded) CoreRes.string.filter_remove_exclusion else CoreRes.string.filter_remove, filter.name)
    val excludedLabel = if (filter.excluded) stringResource(CoreRes.string.filter_hidden) else null
    val label = filter.label()
    val content = if (filter.excluded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    InputChip(
        selected = false,
        onClick = onRemove,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("$tag-active-${filter.id}")
            .onPreviewKeyEvent { event ->
                val remove = event.type == KeyEventType.KeyDown && (event.key == Key.Backspace || event.key == Key.Delete)
                if (remove) onRemove()
                remove
            }
            .minimumInteractiveComponentSize()
            .semantics {
                contentDescription = removeLabel
                if (excludedLabel != null) stateDescription = excludedLabel
            },
        colors = InputChipDefaults.inputChipColors(
            containerColor = if (filter.excluded) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
            labelColor = content,
            trailingIconColor = content,
        ),
        border = null,
        trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(18.dp)) },
    )
}
