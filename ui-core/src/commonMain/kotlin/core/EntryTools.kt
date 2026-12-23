package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_load_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_loaded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_no_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import org.jetbrains.compose.resources.stringResource

/** How a shelf's page lists its entries: the search, filters and order of every volume it opens ([view]) and whether their controls show ([open]). Kept across a resize and process death. */
@Stable
class EntryTools(view: EntryView = EntryView(), open: Boolean = false) {
    var view by mutableStateOf(view)
    var open by mutableStateOf(open)
    private var focuses = false

    /** Opens the search and its filters, ready to type in, or closes them; what they leave out stays so. */
    fun toggle() {
        open = !open
        focuses = open
    }

    /** Whether the search was just opened, once: one that comes back with the page must not open a keyboard. */
    internal fun takeFocus(): Boolean = focuses.also { focuses = false }

    companion object {
        val Saver: Saver<EntryTools, Any> = listSaver<EntryTools, Any>(
            save = { t -> t.view.run { listOf(query, order.name, unfinished, downloaded, pending, language.orEmpty(), t.open) } },
            restore = { s ->
                EntryTools(
                    EntryView(s[0] as String, EntryOrder.valueOf(s[1] as String), s[2] as Boolean, s[3] as Boolean, s[4] as Boolean, (s[5] as String).ifEmpty { null }),
                    s[6] as Boolean,
                )
            },
        )
    }
}

/** The search field of the entries of [v] and, with [filters], the [EntryChips] under it (docs/ui.md). */
@Composable
internal fun EntryToolsPanel(b: SeriesBody, v: ShelfVolume, inset: Dp, filters: Boolean) {
    val tools = b.tools
    val view = tools.view
    val focus = remember { FocusRequester() }
    SideEffect(tools) { if (tools.takeFocus()) focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(horizontal = inset).padding(bottom = Spacing.xs).testTag("entry-tools"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            view.query,
            { tools.view = tools.view.copy(query = it) },
            Modifier.widthIn(max = Sizes.textMax).fillMaxWidth().focusRequester(focus).testTag("entry-search"),
            label = { Text(stringResource(CoreRes.string.series_entries_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = if (view.query.isEmpty()) null else ({ IconAction(Icons.Default.Close, stringResource(CoreRes.string.search_clear), { tools.view = tools.view.copy(query = "") }) }),
            singleLine = true,
        )
        if (filters) EntryChips(b, v)
    }
}

/** The filters of the entries of [v], which [EntryTools.view] holds wherever they are drawn. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryChips(b: SeriesBody, v: ShelfVolume, modifier: Modifier = Modifier) = FlowRow(modifier.testTag("entry-chips"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val tools = b.tools
    val view = tools.view
    ToolChip(stringResource(b.words.pickUnfinished), view.unfinished, "entry-unfinished") { tools.view = view.copy(unfinished = !view.unfinished) }
    ToolChip(stringResource(CoreRes.string.dlmenu_badge), view.downloaded, "entry-downloaded") { tools.view = view.copy(downloaded = !view.downloaded) }
    // why: nothing waits in the Inbox for most works, so the filter shows only where it can find something
    if (b.pending.isNotEmpty() || view.pending) ToolChip(stringResource(CoreRes.string.series_entry_new), view.pending, "entry-pending") { tools.view = view.copy(pending = !view.pending) }
    LanguageChip(v.entries.flatMap { it.languages }.distinctBy { it.lowercase() }, view.language) { tools.view = view.copy(language = it) }
}

/** How much of [v] a search, filter or order covers while pages of it are left, with the way to load them; [loading] while they arrive. */
@Composable
internal fun PartLoadedNote(b: SeriesBody, v: ShelfVolume, loading: Boolean, inset: Dp) = Row(
    Modifier.fillMaxWidth().padding(horizontal = inset).padding(bottom = Spacing.sm).heightIn(min = 48.dp).testTag("entry-part-loaded"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    Text(
        stringResource(CoreRes.string.series_entries_loaded, entryCountText(b.terms.entry, v.entries.size)),
        Modifier.weight(1f, fill = false),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (loading) {
        CircularProgressIndicator(Modifier.size(24.dp).testTag("entry-loading-all"), strokeWidth = 3.dp)
    } else {
        TextButton({ b.shelf?.rest(v.id) }, Modifier.testTag("entry-load-all")) { Text(stringResource(CoreRes.string.series_entries_load_all)) }
    }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) = FilterChip(
    selected,
    onClick,
    { Text(label) },
    Modifier.testTag(tag),
    leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
)

/** The languages the entries come in, one to pick; nothing with a single one to pick from. */
@Composable
private fun LanguageChip(languages: List<String>, picked: String?, onPick: (String?) -> Unit) {
    if (languages.size < 2 && picked == null) return
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            picked != null,
            { open = true },
            { Text(picked?.let(::languageName) ?: stringResource(CoreRes.string.langrows_languages)) },
            Modifier.testTag("entry-language"),
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(open, { open = false }) {
            (listOf(null) + languages).forEach { tag ->
                DropdownMenuItem(
                    { Text(tag?.let(::languageName) ?: stringResource(CoreRes.string.common_all)) },
                    {
                        open = false
                        onPick(tag)
                    },
                    Modifier.testTag("entry-language-pick-${tag ?: "all"}"),
                    trailingIcon = if (tag == picked) ({ Icon(Icons.Default.Check, null) }) else null,
                )
            }
        }
    }
}

/** What a volume lists when [EntryTools.view] leaves none of its loaded entries. */
@Composable
internal fun NoEntryMatches(tools: EntryTools) = EmptyState(
    Icons.Default.FilterList,
    stringResource(CoreRes.string.series_entries_no_match),
    Modifier.heightIn(max = 320.dp),
    actionLabel = stringResource(CoreRes.string.series_entries_clear),
    onAction = { tools.view = EntryView(order = tools.view.order) },
)
