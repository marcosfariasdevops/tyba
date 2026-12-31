package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListSearchAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListSearchField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAction
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailPageState
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailTab
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_order_own
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_order_reversed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_order_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_tools
import org.jetbrains.compose.resources.stringResource

/** The order a playlist's page lists its items in; the playlist keeps its own, which is also the one it plays in. */
internal enum class PlaylistOrder { OWN, REVERSED, TITLE }

/** What a playlist's page shows of its items: the ones whose title or creator holds every word of [query], in [order]. */
@Immutable
internal data class PlaylistView(val query: String = "", val order: PlaylistOrder = PlaylistOrder.OWN) {
    /** The list is not the playlist as it is. */
    val changes: Boolean get() = query.isNotBlank() || order != PlaylistOrder.OWN
}

private val BLANKS = Regex("\\s+")

/** These rows as [view] shows them, each standing for its [item]. */
internal fun <T> List<T>.viewed(view: PlaylistView, item: (T) -> PlayItem): List<T> {
    if (!view.changes) return this
    val words = view.query.trim().split(BLANKS).filter { it.isNotEmpty() }
    val found = if (words.isEmpty()) {
        this
    } else {
        filter { row -> item(row).let { i -> words.all { i.title.contains(it, ignoreCase = true) || i.creatorName?.contains(it, ignoreCase = true) == true } } }
    }
    return when (view.order) {
        PlaylistOrder.OWN -> found
        PlaylistOrder.REVERSED -> found.asReversed()
        PlaylistOrder.TITLE -> found.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { item(it).title })
    }
}

/** How a playlist's page lists its items ([view]) and whether the search shows ([open]). Kept across a resize and process death. */
@Stable
internal class PlaylistTools(view: PlaylistView = PlaylistView(), open: Boolean = false) {
    var view by mutableStateOf(view)
    var open by mutableStateOf(open)
    private var focuses = false

    /** Looks for [query]; the field stays while it is typed in, also once it is empty. */
    fun search(query: String) {
        view = view.copy(query = query)
        open = true
    }

    /** Opens the search, ready to type in, or closes it; what it leaves out stays so. */
    fun toggle(): Boolean {
        open = !open
        focuses = open
        return open
    }

    /** [toggle] where only this row shows what is on: a search or an order that changes the list stays in view, so no item looks deleted. */
    fun toggleRow(): Boolean {
        if (view.changes) open = false
        return toggle()
    }

    fun takeFocus(): Boolean = focuses.also { focuses = false }

    companion object {
        val Saver: Saver<PlaylistTools, Any> = listSaver<PlaylistTools, Any>(
            save = { listOf(it.view.query, it.view.order.name, it.open) },
            restore = { PlaylistTools(PlaylistView(it[0] as String, PlaylistOrder.valueOf(it[1] as String)), it[2] as Boolean) },
        )
    }
}

@Composable
internal fun rememberPlaylistTools(): PlaylistTools = rememberSaveable(saver = PlaylistTools.Saver) { PlaylistTools() }

@Composable
private fun PlaylistSort(tools: PlaylistTools, onReveal: () -> Unit) = SortAction(
    listOf(
        SortChoice(PlaylistOrder.OWN, stringResource(Res.string.playlists_order_own), "playlist-order-own"),
        SortChoice(PlaylistOrder.REVERSED, stringResource(Res.string.playlists_order_reversed), "playlist-order-reversed"),
        SortChoice(PlaylistOrder.TITLE, stringResource(Res.string.playlists_order_title), "playlist-order-title"),
    ),
    tools.view.order,
) {
    tools.view = tools.view.copy(order = it)
    onReveal()
}

/** The search and the order in the bar of a page whose header is beside its items. */
@Composable
internal fun PlaylistBarTools(tools: PlaylistTools, onReveal: () -> Unit) {
    ListSearchAction(tools.view.query.isNotBlank(), tools::toggle, onReveal)
    PlaylistSort(tools, onReveal)
}

/** The way to the search and the order from the menu of a page in one column, whose bar has no room for them. */
@Composable
internal fun playlistToolsAction(tools: PlaylistTools, page: DetailPageState): DetailAction = DetailAction(stringResource(Res.string.playlists_tools), Icons.Default.Search) {
    if (tools.toggleRow()) {
        page.select(DetailTab.CONTENTS)
        // why: the header and the tabs come before the items here, and the field belongs under the bar
        page.contentsGrid.requestScrollToItem(ONE_COLUMN_LEAD)
    }
}

private const val ONE_COLUMN_LEAD = 1

/**
 * The search field over the items while it is open, the room above them while it is not, with the order beside it where the bar has no place for it ([sort]);
 * there it also stays while either changes the list, since nothing else on the page says so.
 */
internal fun LazyGridScope.playlistTools(tools: PlaylistTools, layout: GridLayout, sort: Boolean) {
    // why: rows right under the page's tabs would touch their line
    if (!tools.open && !(sort && tools.view.changes)) {
        if (sort) item(key = "playlist-top", span = { GridItemSpan(maxLineSpan) }, contentType = "space") { Spacer(Modifier.height(Spacing.sm)) }
        return
    }
    item(key = "playlist-tools", span = { GridItemSpan(maxLineSpan) }, contentType = "tools") {
        Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset).padding(top = Spacing.sm, bottom = Spacing.xs).testTag("playlist-tools"), verticalAlignment = Alignment.CenterVertically) {
            ListSearchField(tools.view.query, tools::search, stringResource(Res.string.playlists_search), tools::takeFocus, Modifier.weight(1f, fill = false))
            // why: a row in view only for what it changes would go away under the finger that takes the change back
            if (sort) PlaylistSort(tools) { tools.open = true }
        }
    }
}
