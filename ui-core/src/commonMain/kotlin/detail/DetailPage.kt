package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barColour
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.imageActionColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageActionColors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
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
    /**
     * The rows, with their own section tabs, empty and error states and paging. The page draws them also while the content gate blurs it, so
     * every row goes through the gate (`MediaEntry`, `withoutHidden`) with its own rating, or `rating` when it has none: the page's, and the strictest
     * while that one loads ([DetailIdentity.ratingPending]). Until it has loaded draw loading rows: with SFW mode set to hide, unrated rows would drop out and
     * leave the gate's empty state, which is not true yet. Keys starting with "detail-" are the page's.
     */
    val items: LazyGridScope.(layout: GridLayout, rating: ContentRating?) -> Unit,
    /** The contents' own tabs, when their tabs are what the page is about (a creator's Videos and Live, a media link's members); null for contents with none. */
    val sections: DetailSections? = null,
    /** [items] are only the loading rows so far. Once they are the real ones, a page the user comes back to returns to the row it was left at. */
    val loading: Boolean = false,
    /** The contents' own search, when they have one. */
    val search: DetailSearch? = null,
    /** What the page's overflow has first in one column, about the contents: their View, which is a button of the bar over them from expanded. */
    val overflow: List<DetailAction> = emptyList(),
)

/**
 * A search of the contents. [open] is its button, in the header's row of actions while a creator's header shows and else in the bar ([DetailBar.search]).
 * While [query] is not null the screen's bar is the field, and in one column the contents take the page: no header, and no About among their tabs. They
 * start at their first row for each new query and return to where they were with the last.
 */
@Immutable
class DetailSearch(val query: String?, val open: DetailAction)

/**
 * The contents' own tabs, [selected] by key, in one row with About, so a page has no tab row under another. They stay from expanded, where About is
 * in the supporting pane; a single section only names the contents' tab. The rows are always the selected section's. The tabs hold still while the rows
 * scroll, and each section keeps the row it was left at.
 */
@Immutable
class DetailSections(val all: List<DetailSection>, val selected: String, val onSelect: (key: String) -> Unit)

/**
 * One tab of the contents. [description] is read in place of [label] and [mark] where the label alone does not tell two apart; [mark] is drawn
 * before the label (a source's icon). The page draws both also while the content gate blurs it, so a label that names someone comes masked.
 */
@Immutable
class DetailSection(
    val key: String,
    val label: String,
    val description: String? = null,
    val tag: String = "detail-section",
    val mark: (@Composable () -> Unit)? = null,
)

/**
 * A page's tab and scroll positions, kept across a resize, Back and process death. Contents, About and the supporting pane each have their own;
 * a wide page shows everything, whatever [tab] says, and the narrow one comes back to it. [contentsGrid] counts the page's header and tabs
 * before the rows on a narrow page and only the rows on a wide one or while they are searched, so paging counts from its end.
 */
@Stable
class DetailPageState internal constructor(
    private val picked: MutableState<DetailTab>,
    private val bare: MutableState<Boolean?>,
    private val places: MutableState<Map<String, Pair<Int, Int>>>,
    val contentsGrid: LazyGridState,
    val aboutGrid: LazyGridState,
    val paneScroll: ScrollState,
) {
    val tab: DetailTab get() = picked.value

    // why: loading rows are fewer than the real ones, and a grid shorter than its restored place forgets it
    private var left: Pair<Int, Int>? = null
    private var settled = false

    // why: the row a section goes back to once its rows are in, for the same reason; the grid cannot hold it, as what was on screen has gone
    private var awaited: Pair<Int, Int>? = null

    // why: what the contents were at the last arrangement, to tell what changed since
    private var section: String? = null
    private var query: String? = null
    private var arranged = false

    fun select(tab: DetailTab) {
        if (tab == picked.value) return
        val from = gridOf(picked.value)
        val to = gridOf(tab)
        // why: both grids start with the header, so it stays where it is under the tap; once it is scrolled away the other tab starts under its tabs, not at a header again
        if (bare.value != true) {
            if (from.firstVisibleItemIndex == 0) {
                to.requestScrollToItem(0, from.firstVisibleItemScrollOffset)
            } else if (to.firstVisibleItemIndex == 0) {
                to.requestScrollToItem(TABS_INDEX)
            }
        }
        picked.value = tab
    }

    /**
     * Keeps the contents' place as the page changes around them. When it turns [bare], with nothing of its own before the rows, or back, they move to the same
     * row, as the other list has [lead] items of the page (header, tabs) before it: contents at their start show the header again, and a header or tabs at
     * the top give the first row. [cover] is how much of the narrow list its tabs hide once they are stuck to its top. A [section] picked shows the row it was left at under its tabs; one left at its start, a header that shows if there is one. A new [query] starts at the
     * first row, and without one they are back where they were. While the rows are only [loading] ones, a row to go back to waits for [settle].
     */
    // why: a grid left alone holds its place by the first item's key, which hides the header above that row, and a restored grid has only the index
    internal fun arrange(bare: Boolean, lead: Int, cover: Int, section: String?, query: String?, loading: Boolean) {
        val wasBare = this.bare.value ?: bare
        val opened = arranged && this.query == null && query != null
        val closed = arranged && this.query != null && query == null
        // why: the sections are not known until the page's header loads, and the first one known is the one the place is of
        val switched = this.section != null && section != null && this.section != section
        val leaving = this.section.orEmpty()
        val at = awaited ?: row(wasBare, lead, cover)
        if (this.query == null && (switched || opened)) places.value = placed(places.value, leaving, at)
        when {
            closed || (switched && query == null) -> {
                val place = places.value[section.orEmpty()]
                // why: a section shorter than the page brings the header back by itself, so one that shows does not say the others are at their start
                val header = place == null && !bare && !closed && contentsGrid.firstVisibleItemIndex == 0
                if (header) forget() else goTo(place, bare, lead, cover, loading, tabs = switched)
            }

            query != null && (switched || (arranged && query != this.query && !(opened && query.isEmpty()))) -> {
                forget()
                contentsGrid.requestScrollToItem(0)
            }

            // why: contents at their start are a page nobody has scrolled, whose header shows
            wasBare != bare -> goTo(at?.takeUnless { wasBare && it == START }, bare, lead, cover, loading, tabs = false)
        }
        this.bare.value = bare
        this.section = section ?: this.section
        this.query = query
        arranged = true
        if (left == null) left = contentsGrid.firstVisibleItemIndex to contentsGrid.firstVisibleItemScrollOffset
    }

    /** Forgets the row the contents would go back to whenever they are scrolled: whoever scrolls the loading rows has picked another place. */
    // why: a request to scroll, as the page's own are, is not a scroll in progress; a drag, a wheel or a key is
    internal suspend fun settleOnScroll() = snapshotFlow { contentsGrid.isScrollInProgress }.collect { if (it) forget() }

    private fun forget() {
        settled = true
        awaited = null
    }

    /** Puts the contents back at the row the page or their section was left at, once, when their real rows are in; [bare], [lead] and [cover] are [arrange]'s. */
    internal fun settle(bare: Boolean, lead: Int, cover: Int) {
        val row = awaited
        awaited = null
        if (row != null) show(row, bare, lead, cover, tabs = false)
        if (settled) return
        settled = true
        val (index, offset) = left ?: return
        if (index > contentsGrid.firstVisibleItemIndex) contentsGrid.requestScrollToItem(index, offset)
    }

    /** The row at the top of the contents, under any tabs, counted without the page's own [lead] items, and how far into it; null while the header shows. */
    private fun row(bare: Boolean, lead: Int, cover: Int): Pair<Int, Int>? {
        // why: loading rows may be too few to hold the place of a page come back to
        val (first, offset) = left.takeUnless { settled } ?: (contentsGrid.firstVisibleItemIndex to contentsGrid.firstVisibleItemScrollOffset)
        return when {
            bare -> first to offset
            first >= lead -> first - lead to offset + cover
            first == TABS_INDEX && cover > 0 -> 0 to offset
            else -> null
        }
    }

    private fun placed(all: Map<String, Pair<Int, Int>>, section: String, row: Pair<Int, Int>?) = if (row == null) all - section else all + (section to row)

    /** Goes to [row] as [show] does, at once or, while there are only [loading] rows, first to their start and to [row] when [settle] is called. */
    private fun goTo(row: Pair<Int, Int>?, bare: Boolean, lead: Int, cover: Int, loading: Boolean, tabs: Boolean) {
        settled = true
        awaited = row.takeIf { loading }
        show(if (loading && row != null) START else row, bare, lead, cover, tabs)
    }

    /** Goes to [row], or without one to the start: the header, or the [tabs] when it was not in view. */
    private fun show(row: Pair<Int, Int>?, bare: Boolean, lead: Int, cover: Int, tabs: Boolean) = when {
        row == null -> contentsGrid.requestScrollToItem(if (bare || !tabs) 0 else TABS_INDEX)
        bare -> contentsGrid.requestScrollToItem(row.first, row.second)
        else -> contentsGrid.requestScrollToItem(row.first + lead, row.second - cover)
    }

    private fun gridOf(tab: DetailTab) = if (tab == DetailTab.ABOUT) aboutGrid else contentsGrid
}

private const val TABS_INDEX = 1
private val START = 0 to 0

@Composable
fun rememberDetailPageState(): DetailPageState {
    val picked = rememberSaveable { mutableStateOf(DetailTab.CONTENTS) }
    val bare = rememberSaveable { mutableStateOf<Boolean?>(null) }
    val places = rememberSaveable { mutableStateOf(emptyMap<String, Pair<Int, Int>>()) }
    val contents = rememberLazyGridState()
    val about = rememberLazyGridState()
    val pane = rememberScrollState()
    return remember(picked, bare, places, contents, about, pane) { DetailPageState(picked, bare, places, contents, about, pane) }
}

/**
 * The one layout of a detail page (docs/ui.md, "Detail pages"), from its own width:
 * - below expanded, one column: [model]'s header, then primary tabs for [contents] (shown first) and About. With only one of the two there are no tabs.
 * - from expanded, [HeaderBeside]: header and About in the supporting pane, [contents] in the main pane, each with its own scroll and no tabs but the contents' own.
 * Contents with tabs of their own ([DetailContents.sections]) share that one row with About.
 * Without [contents] the page stays one column at every width. A page whose contents are still to load passes them from its first composition, with
 * loading rows and [DetailContents.loading]: null meanwhile, it would show another layout and lose the row it was left at.
 *
 * The cover's colour is behind the top of the page, bar included ([backdropColour]); from expanded it is behind the contents, and tints the pane's header card flat. A creator's banner is in its place over
 * the header, across the page or the pane, and only the contents beside it have the colour ([CreatorBanner]).
 *
 * A screen adopts it by mapping its state to a [DetailModel] and its list to [DetailContents], and drawing its `AppBar` in [bar] with what
 * [DetailBar] gives it. The bar holds Back, View and what is not in the header, and is over the contents alone from expanded; [barScroll]
 * is that bar's scroll behaviour, which follows what scrolls under it. [tag] names the panes for tests ("$tag-header-pane",
 * "$tag-main-pane").
 *
 * The page applies the content gate to the whole model: hidden, only the gate's empty state shows; blurred, the header is masked and About is
 * left out. [onSfwOff] turns SFW mode off. [onRefresh] adds pull to refresh, busy while [refreshing].
 */
@Composable
fun DetailPage(
    model: DetailModel,
    tag: String,
    onSfwOff: () -> Unit,
    bar: @Composable (DetailBar) -> Unit,
    modifier: Modifier = Modifier,
    barScroll: BarScroll? = null,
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
    val searching = contents?.search?.query != null
    // why: with the header beside them or put away for a search, the rows are the whole list and their tabs are over it
    val bare = beside || searching
    val grid = if (about != null && contents != null && !searching && state.tab == DetailTab.ABOUT) state.aboutGrid else state.contentsGrid
    var paneHeader by remember { mutableIntStateOf(0) }
    val headerGone by remember(state, grid, beside) { derivedStateOf { if (beside) paneHeader in 1..state.paneScroll.value else grid.firstVisibleItemIndex > 0 } }
    val ownTabs = contents?.sections.needTabs()
    val lead = TABS_INDEX + (if (contents != null && (about != null || ownTabs)) 1 else 0)
    val cover = if (ownTabs) with(LocalDensity.current) { SectionTabHeight.roundToPx() } else 0
    val section = contents?.sections?.selected?.takeIf { it.isNotEmpty() }
    // why: runs before the grid is measured, so the contents never show at the other layout's place
    SideEffect {
        state.arrange(bare, lead, cover, section, contents?.search?.query, contents?.loading == true)
        if (contents?.loading == false) state.settle(bare, lead, cover)
    }
    LaunchedEffect(state) { state.settleOnScroll() }
    val hidden = visibility == ContentVisibility.HIDE
    var loaded by remember { mutableStateOf<String?>(null) }
    var drawn by remember { mutableStateOf<String?>(null) }
    val onArt = remember { { url: String -> loaded = url } }
    val blurred = visibility == ContentVisibility.BLUR
    val banner = identity.bannered?.banner.takeUnless { hidden }
    val backdrop = backdropColour(identity.art.takeUnless { hidden }, identity.source, blurred, loaded, drawn)
    val title = when {
        hidden || !headerGone -> ""
        blurred -> identity.title.masked()
        else -> identity.title
    }
    val column: @Composable (Dp, Boolean) -> Unit = { columnWidth, headerBeside ->
        Box(Modifier.barScroll(barScroll).fillMaxSize()) {
            when {
                headerBeside -> Backdrop(backdrop, ContentsBackdrop)

                searching -> Unit

                banner != null -> {
                    // why: the header goes up with the rows and with the bar over them, which leaves too
                    val up = Modifier.graphicsLayer { translationY = if (headerGone) -size.height else (barScroll?.top?.state?.heightOffset ?: 0f) - grid.firstVisibleItemScrollOffset }
                    CreatorBanner(banner, identity.source, blurred, columnBannerHeight(columnWidth), backdrop, up) { drawn = it }
                }

                else -> Backdrop(backdrop, ColumnBackdrop, offset = { if (grid.firstVisibleItemIndex > 0) null else grid.firstVisibleItemScrollOffset })
            }
            Column(Modifier.fillMaxSize()) {
                val chrome = barColour()
                val headerShows = headerBeside || (!headerGone && !searching)
                val container by animateColorAsState(if (headerShows) chrome.copy(alpha = 0f) else chrome, MaterialTheme.motionScheme.fastEffectsSpec())
                val overImage = banner != null && !headerBeside && headerShows
                bar(
                    DetailBar(
                        title,
                        container,
                        headerBeside,
                        gate.ratingOf(identity),
                        overImage,
                        search = { if (!overImage && !hidden) contents?.search?.open?.let { BarAction(it.icon, it.label, it.onClick, it.enabled) } },
                        actions = {
                            if (!headerBeside && !hidden) DetailMoreActions(model.actions, round = overImage, contents?.overflow.orEmpty(), if (overImage) imageActionColors() else pageActionColors())
                        },
                    ),
                )
                if (hidden) {
                    Box(Modifier.weight(1f)) { GateOrEmpty(gate.emptiedBy(listOf(identity), { it.source.orEmpty() }, { it.rating }) ?: HiddenBy.AGE_LIMIT, onSfwOff) {} }
                } else {
                    RefreshBox(refreshing, onRefresh ?: {}, enabled = onRefresh != null) {
                        DetailColumn(model, about, contents, columnWidth, headerBeside, chrome.takeIf { headerGone }, state, onSfwOff, onArt)
                    }
                }
            }
        }
    }
    if (contents == null || hidden) {
        column(width, false)
    } else {
        HeaderBeside(
            width,
            tag,
            header = { paneWidth ->
                Box {
                    if (banner != null) CreatorBanner(banner, identity.source, blurred, paneBannerHeight(), backdrop) { drawn = it }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        val measured = Modifier.onSizeChanged { paneHeader = it.height }
                        if (banner == null) {
                            // why: the pane reaches the top of the window, where a bar would keep clear of the system's; the header is gone once that room is scrolled away too
                            HeaderCard(backdrop, measured.windowInsetsPadding(TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Top)).padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm)) {
                                DetailHeader(model, paneWidth - Spacing.sm * 2, Spacing.md, onSfwOff, Modifier.padding(top = Spacing.sm), DetailHeaderPlace.PANE, onArt = onArt)
                            }
                        } else {
                            DetailHeader(model, paneWidth, Spacing.lg, onSfwOff, measured, DetailHeaderPlace.PANE, onArt = onArt)
                        }
                        DetailSourcesSection(model, Modifier.padding(horizontal = Spacing.lg))
                        DetailRelatedSection(model, Modifier.padding(horizontal = Spacing.lg))
                        // why: the user drags the pane to the width they want to read at
                        DetailAboutContent(model, titled = true, Modifier.padding(horizontal = Spacing.sm), maxWidth = Dp.Unspecified, cards = true, related = false)
                    }
                }
            },
            headerScroll = state.paneScroll,
            content = column,
        )
    }
}

/** The pane's header on a card, tinted flat with the cover's [colour]; plain where there is none. */
@Composable
private fun HeaderCard(colour: () -> Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Surface(modifier.fillMaxWidth().testTag("detail-header-card"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        // why: the colour is as strong as the text allows over the surface, so it goes over that and not over the card's container
        Box(Modifier.drawBehind { colour().takeIf { it.alpha > 0f }?.let { drawRect(it.compositeOver(surface)) } }) { content() }
    }
}

/**
 * What a page gives the bar its screen draws: the [title], empty while any of the header shows and then the page's, masked when the gate blurs it; the
 * [container] to pass on to `AppBar`, clear over the backdrop; and [actions], the page's own to put last in the bar, of which there are none while a pane has them.
 * With the header [beside], the bar is over the contents alone and may hold their own controls, whose words go by [rating], as `DetailContents.items` does.
 * [overImage] says a creator's banner is behind the bar, to pass on to `AppBar`; [search] is the button of the contents' search, before their View, while the
 * header does not have it.
 */
@Immutable
class DetailBar(
    val title: String,
    val container: Color,
    val beside: Boolean,
    val rating: ContentRating?,
    val overImage: Boolean,
    val search: @Composable () -> Unit,
    val actions: @Composable () -> Unit,
)

/** The main column: the header unless it is [beside] or put away for a search, the tabs when there is a choice, in [stuck] once the header is gone, then the picked half. */
@Composable
private fun DetailColumn(
    model: DetailModel,
    about: DetailAbout?,
    contents: DetailContents?,
    width: Dp,
    beside: Boolean,
    stuck: Color?,
    state: DetailPageState,
    onSfwOff: () -> Unit,
    onArt: (url: String) -> Unit,
) = Column {
    val searching = contents?.search?.query != null
    val bare = beside || searching
    val inColumn = about != null && !bare
    val sections = contents?.sections?.takeIf { it.needTabs() }
    val tabs = contents != null && !bare && (inColumn || sections != null)
    val showsAbout = inColumn && (contents == null || state.tab == DetailTab.ABOUT)
    val shown = contents.takeUnless { showsAbout }
    val rating = LocalContentGate.current.ratingOf(model.identity)
    val layout = shown?.layout?.invoke(width) ?: gridLayout(FeedDensity(list = true), width, multiColumnList = false)
    if (sections != null && bare) SectionTabs(sections, about = false, state)
    MediaGrid(layout, if (contents != null && showsAbout) state.aboutGrid else state.contentsGrid) {
        if (!bare) {
            item(key = "detail-header", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-header") {
                DetailHeader(model, width, layout.inset, onSfwOff, place = DetailHeaderPlace.COLUMN, search = contents?.search?.open, onArt = onArt)
            }
        }
        if (tabs && sections != null) {
            // why: clear while the header shows, as the backdrop reaches under the tabs
            stickyHeader(key = "detail-tabs", contentType = "detail-tabs") { SectionTabs(sections, about = inColumn, state, Modifier.across(width).then(StuckFocus(stuck != null)).background(stuck ?: Color.Transparent)) }
        } else if (tabs) {
            item(key = "detail-tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-tabs") { ContentsAndAboutTabs(state.tab, contents.sections?.all?.singleOrNull()?.label ?: contents.label, state::select) }
        }
        if (showsAbout) {
            item(key = "detail-about", span = { GridItemSpan(maxLineSpan) }, contentType = "detail-about") {
                DetailAboutContent(model, titled = !tabs, Modifier.padding(horizontal = layout.inset))
            }
        }
        shown?.items?.invoke(this, layout, rating)
    }
}

/** As wide as the page, [width], from inside the grid's own margins, which are the same at both sides. */
private fun Modifier.across(width: Dp) = layout { measurable, constraints ->
    val full = width.roundToPx().coerceAtLeast(constraints.maxWidth)
    val placeable = measurable.measure(constraints.copy(minWidth = full, maxWidth = full))
    layout(constraints.maxWidth, placeable.height) { placeable.place((constraints.maxWidth - full) / 2, 0) }
}

// why: one section is the contents, so it shares two even tabs with About as any other page does, and needs none without it
private fun DetailSections?.needTabs() = this != null && all.size > 1

/**
 * Keeps a tab that takes the focus from scrolling the list while the tabs are [stuck] to its top, where they are always in view: the list takes what is under
 * its stuck header for hidden, the header's own tabs too.
 */
private data class StuckFocus(val stuck: Boolean) : ModifierNodeElement<StuckFocusNode>() {
    override fun create() = StuckFocusNode(stuck)

    override fun update(node: StuckFocusNode) {
        node.stuck = stuck
    }
}

private class StuckFocusNode(var stuck: Boolean) :
    Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) {
        if (stuck) return
        bringIntoView { boundsProvider()?.translate(requireLayoutCoordinates().localPositionOf(childCoordinates)) }
    }
}

/** One row of tabs across the page: the contents' [sections], then About when it is in this column ([about]). */
@Composable
private fun SectionTabs(sections: DetailSections, about: Boolean, state: DetailPageState, modifier: Modifier = Modifier) {
    val showsAbout = about && state.tab == DetailTab.ABOUT
    val open = if (showsAbout) sections.all.size else sections.all.indexOfFirst { it.key == sections.selected }.coerceAtLeast(0)
    PrimaryScrollableTabRow(open, modifier.fillMaxWidth().testTag("detail-sections"), containerColor = Color.Transparent, minTabWidth = 0.dp, edgePadding = (LocalGridMargin.current - Spacing.md).coerceAtLeast(0.dp)) {
        sections.all.forEachIndexed { i, s ->
            val description = s.description
            SectionTab(
                i == open,
                {
                    state.select(DetailTab.CONTENTS)
                    sections.onSelect(s.key)
                },
                if (description == null) Modifier.testTag(s.tag) else Modifier.testTag(s.tag).semantics { contentDescription = description },
            ) {
                // why: the description says what the label and the mark show, so they are not read again
                Row(if (description == null) Modifier else Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    s.mark?.invoke()
                    SectionLabel(s.label)
                }
            }
        }
        if (about) SectionTab(showsAbout, { state.select(DetailTab.ABOUT) }, Modifier.testTag("detail-tab-about")) { SectionLabel(stringResource(CoreRes.string.about_title)) }
    }
}

private val SectionTabHeight = 48.dp

@Composable
private fun SectionTab(selected: Boolean, onClick: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) = Tab(
    selected,
    onClick,
    modifier.height(SectionTabHeight),
    selectedContentColor = MaterialTheme.colorScheme.primary,
    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
) { Box(Modifier.padding(horizontal = Spacing.md)) { content() } }

@Composable
private fun SectionLabel(text: String) = Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)

@Composable
private fun ContentsAndAboutTabs(tab: DetailTab, contentsLabel: String, onPick: (DetailTab) -> Unit) = PrimaryTabRow(tab.ordinal, Modifier.fillMaxWidth().selectableGroup(), containerColor = Color.Transparent) {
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
