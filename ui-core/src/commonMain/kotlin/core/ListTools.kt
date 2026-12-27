package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_load_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_loaded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_no_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_sort
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_tools
import org.jetbrains.compose.resources.stringResource

// why: docs/ui.md, the controls a list inside a page has for itself: a series' entries and a playlist's items use the same ones

/** The search of a list, ready to type in when [takeFocus] says so. */
@Composable
fun ListSearchField(query: String, onQuery: (String) -> Unit, label: String, takeFocus: () -> Boolean, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    SideEffect { if (takeFocus()) focus.requestFocus() }
    OutlinedTextField(
        query,
        onQuery,
        modifier.widthIn(max = Sizes.textMax).fillMaxWidth().focusRequester(focus).testTag("entry-search"),
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = if (query.isEmpty()) null else ({ IconAction(Icons.Default.Close, stringResource(CoreRes.string.search_clear), { onQuery("") }) }),
        singleLine = true,
    )
}

/** Opens or closes a list's search: [toggle] does it and returns whether it is open, then [onReveal] brings it into view. Lit while the search or a filter leaves something out ([active]). */
@Composable
fun ListSearchAction(active: Boolean, toggle: () -> Boolean, onReveal: () -> Unit) {
    val focus = LocalFocusManager.current
    val input = LocalInputModeManager.current
    IconAction(
        Icons.Default.Search,
        stringResource(CoreRes.string.series_entries_tools),
        {
            // why: the focus comes back from the field to this button, whose tooltip then opens and takes the next tap; a keyboard needs it here
            if (toggle()) {
                onReveal()
            } else if (input.inputMode == InputMode.Touch) {
                focus.clearFocus()
            }
        },
        Modifier.testTag("volume-tools"),
        tint = if (active) MaterialTheme.colorScheme.primary else LocalContentColor.current,
    )
}

/** One order a list can have; [tag] names its menu row for tests. */
class SortChoice<T>(val value: T, val label: String, val tag: String)

/** The order of a list, one of [choices]; lit while it is not the first of them, the list's own. */
@Composable
fun <T> SortAction(choices: List<SortChoice<T>>, picked: T, onPick: (T) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(
        Icons.AutoMirrored.Filled.Sort,
        stringResource(CoreRes.string.series_entries_sort),
        { open = true },
        Modifier.testTag("volume-sort"),
        tint = if (picked == choices.first().value) LocalContentColor.current else MaterialTheme.colorScheme.primary,
    )
    DropdownMenu(open, { open = false }) {
        choices.forEach { c ->
            val on = c.value == picked
            DropdownMenuItem(
                { Text(c.label) },
                {
                    open = false
                    if (!on) onPick(c.value)
                },
                // why: exactly one order is on, and a menu row calls itself a button
                Modifier.semantics {
                    role = Role.RadioButton
                    selected = on
                }.testTag(c.tag),
                trailingIcon = if (on) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
    }
}

/** How much of a list its search, filters or order cover while pages of it are left ([loaded], "24 episodes"), with the way to load them; [loading] while they arrive. */
@Composable
fun PartLoadedNote(loaded: String, loading: Boolean, inset: Dp, onLoadAll: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = inset).padding(bottom = Spacing.sm).heightIn(min = Sizes.touchTarget).testTag("entry-part-loaded"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    Text(
        stringResource(CoreRes.string.series_entries_loaded, loaded),
        Modifier.weight(1f, fill = false),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (loading) {
        CircularProgressIndicator(Modifier.size(24.dp).testTag("entry-loading-all"), strokeWidth = 3.dp)
    } else {
        TextButton(onLoadAll, Modifier.testTag("entry-load-all")) { Text(stringResource(CoreRes.string.series_entries_load_all)) }
    }
}

/** What a list shows when its search and filters leave nothing of it; [onClear] takes them off. */
@Composable
fun NoListMatches(onClear: () -> Unit) = EmptyState(
    Icons.Default.FilterList,
    stringResource(CoreRes.string.series_entries_no_match),
    Modifier.heightIn(max = 320.dp),
    actionLabel = stringResource(CoreRes.string.series_entries_clear),
    onAction = onClear,
)
