package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.langrows_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_default
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_oldest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_reversed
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

/** The search field of the entries of [b], which come in [languages], and, with [filters], the [EntryChips] under it (docs/ui.md). */
@Composable
internal fun EntryToolsPanel(b: SeriesBody, languages: List<String>, inset: Dp, filters: Boolean) {
    val tools = b.tools
    Column(Modifier.fillMaxWidth().padding(horizontal = inset).padding(bottom = Spacing.xs).testTag("entry-tools"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ListSearchField(tools.view.query, { tools.view = tools.view.copy(query = it) }, stringResource(CoreRes.string.series_entries_search), tools::takeFocus)
        if (filters) EntryChips(b, languages)
    }
}

/** The filters of the entries of [b], which [EntryTools.view] holds wherever they are drawn; one of them picks among [languages]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntryChips(b: SeriesBody, languages: List<String>, modifier: Modifier = Modifier) = FlowRow(modifier.testTag("entry-chips"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    val tools = b.tools
    val view = tools.view
    ToolChip(stringResource(b.unfinishedLabel), view.unfinished, "entry-unfinished") { tools.view = view.copy(unfinished = !view.unfinished) }
    ToolChip(stringResource(CoreRes.string.dlmenu_badge), view.downloaded, "entry-downloaded") { tools.view = view.copy(downloaded = !view.downloaded) }
    // why: nothing waits in the Inbox for most works, so the filter shows only where it can find something
    if (b.pending.isNotEmpty() || view.pending) ToolChip(stringResource(CoreRes.string.series_entry_new), view.pending, "entry-pending") { tools.view = view.copy(pending = !view.pending) }
    LanguageChip(languages, view.language) { tools.view = view.copy(language = it) }
}

/** The languages the entries of [ShelfVolume] come in, each once. */
internal val ShelfVolume.languages: List<String> get() = entries.flatMap { it.languages }.distinctBy { it.lowercase() }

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

/** What a list of entries shows when [EntryTools.view] leaves none of the loaded ones. */
@Composable
internal fun NoEntryMatches(tools: EntryTools) = NoListMatches { tools.view = EntryView(order = tools.view.order) }

/** The search and the order of the entries of [b]; [onReveal] brings the top of the contents into view, where the search opens and a new order starts. */
@Composable
internal fun EntryListTools(b: SeriesBody, onReveal: () -> Unit) {
    val tools = b.tools
    ListSearchAction(
        tools.view.filters,
        {
            tools.toggle()
            tools.open
        },
        onReveal,
    )
    val turned = when {
        // why: an own volume lists its entries as the person put them, which says nothing of their age
        b.shelfState?.open?.custom != null -> CoreRes.string.series_entries_reversed

        b.newestFirst -> CoreRes.string.series_entries_oldest

        else -> CoreRes.string.series_entries_newest
    }
    val choices = listOf(
        SortChoice(EntryOrder.READING, stringResource(CoreRes.string.series_entries_default), "entry-default"),
        SortChoice(EntryOrder.NEWEST_FIRST, stringResource(turned), "entry-newest"),
    )
    SortAction(choices, tools.view.order) {
        tools.view = tools.view.copy(order = it)
        onReveal()
    }
}
