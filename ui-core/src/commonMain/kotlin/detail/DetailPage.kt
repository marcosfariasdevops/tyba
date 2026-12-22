package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** The two halves of a detail page on one pane. */
enum class DetailTab { CONTENTS, ABOUT }

/** What the page holds besides itself: its entries, uploads or tracks. */
@Immutable
class DetailContents(
    /** The tab's name, in the object's own words ("Chapters", "Uploads"). */
    val label: String,
    /** The grid for a main column of this width (`gridLayout(density, width)`). */
    val layout: @Composable (width: Dp) -> GridLayout,
    /** [items] are only the loading rows so far. Once they are the real ones, a page the user comes back to returns to the row it was left at. */
    val loading: Boolean = false,
    /**
     * The rows, with their own section tabs, empty and error states and paging. The page draws them also while the content gate blurs it, so
     * every row goes through the gate (`MediaEntry`, `withoutHidden`) with its own rating, or `rating` when it has none: the page's, and the strictest
     * while that one loads ([DetailIdentity.ratingPending]). Until it has loaded draw loading rows: with SFW mode set to hide, unrated rows would drop out and
     * leave the gate's empty state, which is not true yet. Keys starting with "detail-" are the page's.
     */
    val items: LazyGridScope.(layout: GridLayout, rating: ContentRating?) -> Unit,
)

/**
 * A page's tab and scroll positions, kept across a resize, Back and process death. Contents, About and the supporting pane each have their own;
 * a wide page shows everything, whatever [tab] says, and the narrow one comes back to it. [contentsGrid] counts the page's header and tabs
 * before the rows on a narrow page and only the rows on a wide one, so paging counts from its end.
 */
@Stable
class DetailPageState internal constructor(
    private val picked: MutableState<DetailTab>,
    private val wide: MutableState<Boolean?>,
    val contentsGrid: LazyGridState,
    val aboutGrid: LazyGridState,
    val paneScroll: ScrollState,
) {
    val tab: DetailTab get() = picked.value

    // why: loading rows are fewer than the real ones, and a grid shorter than its restored place forgets it
    private var left: Pair<Int, Int>? = null
    private var settled = false

    fun select(tab: DetailTab) {
        if (tab == picked.value) return
        val from = gridOf(picked.value)
        val to = gridOf(tab)
        // why: both grids start with the header, so it stays where it is under the tap; once it is scrolled away the other tab starts under its tabs, not at a header again
        if (wide.value != true) {
            if (from.firstVisibleItemIndex == 0) {
                to.requestScrollToItem(0, from.firstVisibleItemScrollOffset)
            } else if (to.firstVisibleItemIndex == 0) {
                to.requestScrollToItem(TABS_INDEX)
            }
        }
        picked.value = tab
    }

    /**
     * Moves the contents to the same row when the page turns [beside] or back, since only the narrow list has [lead] items of the page (header, tabs)
     * before the rows. Contents at their start show the header again, and a header or tabs at the top give the first row.
     */
    // why: a grid left alone holds its place by the first item's key, which hides the header above that row, and a restored grid has only the index
    internal fun arrange(beside: Boolean, lead: Int) {
        shift(beside, lead)
        if (left == null) left = contentsGrid.firstVisibleItemIndex to contentsGrid.firstVisibleItemScrollOffset
    }

    /** Forgets the row the page was left at once the contents are scrolled: whoever scrolls the loading rows has picked another place. */
    // why: a request to scroll, as the page's own are, is not a scroll in progress; a drag, a wheel or a key is
    internal suspend fun settleOnScroll() {
        snapshotFlow { contentsGrid.isScrollInProgress }.first { it }
        settled = true
    }

    /** Puts the contents back at the row the page was left at, once, when their real rows are in. */
    internal fun settle() {
        if (settled) return
        settled = true
        val (index, offset) = left ?: return
        if (index > contentsGrid.firstVisibleItemIndex) contentsGrid.requestScrollToItem(index, offset)
    }

    private fun shift(beside: Boolean, lead: Int) {
        val was = wide.value
        if (was == beside) return
        wide.value = beside
        if (was == null) return
        val first = contentsGrid.firstVisibleItemIndex
        val offset = contentsGrid.firstVisibleItemScrollOffset
        when {
            beside && first < lead -> contentsGrid.requestScrollToItem(0)
            beside -> contentsGrid.requestScrollToItem(first - lead, offset)
            first == 0 && offset == 0 -> contentsGrid.requestScrollToItem(0)
            else -> contentsGrid.requestScrollToItem(first + lead, offset)
        }
    }

    private fun gridOf(tab: DetailTab) = if (tab == DetailTab.ABOUT) aboutGrid else contentsGrid
}

private const val TABS_INDEX = 1

@Composable
fun rememberDetailPageState(): DetailPageState {
    val picked = rememberSaveable { mutableStateOf(DetailTab.CONTENTS) }
    val wide = rememberSaveable { mutableStateOf<Boolean?>(null) }
    val contents = rememberLazyGridState()
    val about = rememberLazyGridState()
    val pane = rememberScrollState()
    return remember(picked, wide, contents, about, pane) { DetailPageState(picked, wide, contents, about, pane) }
}

/**
 * The one layout of a detail page (docs/ui.md, "Detail pages"), from its own width:
 * - below expanded, one column: [model]'s header, then primary tabs for [contents] (shown first) and About. With only one of the two there are no tabs.
 * - from expanded, [HeaderBeside]: header and About in the supporting pane, [contents] in the main pane, each with its own scroll and no tabs.
 * Without [contents] the page stays one column at every width. A page whose contents are still to load passes them from its first composition, with
 * loading rows and [DetailContents.loading]: null meanwhile, it would show another layout and lose the row it was left at.
 *
 * A screen adopts it by mapping its state to a [DetailModel] and its list to [DetailContents], and drawing its `AppBar` in [bar] with the title
 * it is given: empty while any of the header shows, then the title, masked when the gate blurs it. The bar holds Back, View and what
 * is not in the header; its scroll behaviour goes on [modifier] (`barScroll`). [tag] names the panes for tests ("$tag-header-pane", "$tag-main-pane").
 *
 * The page applies the content gate to the whole model: hidden, only the gate's empty state shows; blurred, the header is masked and About is
 * left out. [onSfwOff] turns SFW mode off. [onRefresh] adds pull to refresh, busy while [refreshing].
 */
@Composable
fun DetailPage(
    model: DetailModel,
    tag: String,
    onSfwOff: () -> Unit,
    bar: @Composable (title: String) -> Unit,
    modifier: Modifier = Modifier,
    state: DetailPageState = rememberDetailPageState(),
    contents: DetailContents? = null,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val width = maxWidth
    val identity = model.identity
    val gate = LocalContentGate.current
    val visibility = identity.visibility()
    val about = model.about.takeIf { visibility == ContentVisibility.SHOW }
    val beside = contents != null && paneSizeClass(width).atLeastExpanded
    val grid = if (about != null && contents != null && state.tab == DetailTab.ABOUT) state.aboutGrid else state.contentsGrid
    var paneHeader by remember { mutableIntStateOf(0) }
    val headerGone by remember(state, grid, beside) { derivedStateOf { if (beside) paneHeader in 1..state.paneScroll.value else grid.firstVisibleItemIndex > 0 } }
    // why: runs before the grid is measured, so the contents never show at the other layout's place
    SideEffect {
        state.arrange(beside, lead = if (about != null && contents != null) TABS_INDEX + 1 else TABS_INDEX)
        if (contents?.loading == false) state.settle()
    }
    LaunchedEffect(state) { state.settleOnScroll() }
    Column(Modifier.fillMaxSize()) {
        bar(
            when {
                visibility == ContentVisibility.HIDE || !headerGone -> ""
                visibility == ContentVisibility.BLUR -> identity.title.masked()
                else -> identity.title
            },
        )
        if (visibility == ContentVisibility.HIDE) {
            Box(Modifier.weight(1f)) { GateOrEmpty(gate.emptiedBy(listOf(identity), { it.source.orEmpty() }, { it.rating }) ?: HiddenBy.AGE_LIMIT, onSfwOff) {} }
        } else {
            val column: @Composable (Dp, Boolean) -> Unit = { columnWidth, headerBeside ->
                RefreshBox(refreshing, onRefresh ?: {}, enabled = onRefresh != null) {
                    DetailColumn(model, about, contents, columnWidth, headerBeside, state, onSfwOff)
                }
            }
            if (contents == null) {
                column(width, false)
            } else {
                HeaderBeside(
                    width,
                    tag,
                    header = { inset, paneWidth ->
                        DetailHeader(model, paneWidth, inset, onSfwOff, Modifier.onSizeChanged { paneHeader = it.height })
                        DetailAboutContent(model, titled = true, Modifier.padding(horizontal = inset))
                    },
                    headerScroll = state.paneScroll,
                    content = column,
                )
            }
        }
    }
}

/** The main column: the header unless it is [beside], the tabs when there is a choice, then the picked half. */
@Composable
private fun DetailColumn(model: DetailModel, about: DetailAbout?, contents: DetailContents?, width: Dp, beside: Boolean, state: DetailPageState, onSfwOff: () -> Unit) {
    val inColumn = about != null && !beside
    val tabs = inColumn && contents != null
    val showsAbout = inColumn && (contents == null || state.tab == DetailTab.ABOUT)
    val shown = contents.takeUnless { showsAbout }
    val rating = LocalContentGate.current.ratingOf(model.identity)
    val layout = shown?.layout?.invoke(width) ?: gridLayout(FeedDensity(list = true), width, multiColumnList = false)
    MediaGrid(layout, if (tabs && showsAbout) state.aboutGrid else state.contentsGrid) {
        if (!beside) item(key = "detail-header", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-header") { DetailHeader(model, width, layout.inset, onSfwOff) }
        if (tabs) item(key = "detail-tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-tabs") { DetailTabs(state.tab, contents.label, state::select) }
        if (showsAbout) {
            item(key = "detail-about", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-about") {
                DetailAboutContent(model, titled = !tabs, Modifier.padding(horizontal = layout.inset))
            }
        }
        shown?.items?.invoke(this, layout, rating)
    }
}

@Composable
private fun DetailTabs(tab: DetailTab, contentsLabel: String, onPick: (DetailTab) -> Unit) = PrimaryTabRow(tab.ordinal, Modifier.fillMaxWidth().selectableGroup()) {
    DetailTab.entries.forEach { t ->
        Tab(
            selected = t == tab,
            onClick = { onPick(t) },
            modifier = Modifier.testTag(if (t == DetailTab.CONTENTS) "detail-tab-contents" else "detail-tab-about"),
            selectedContentColor = MaterialTheme.colorScheme.primary,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text(if (t == DetailTab.CONTENTS) contentsLabel else stringResource(CoreRes.string.about_title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}
