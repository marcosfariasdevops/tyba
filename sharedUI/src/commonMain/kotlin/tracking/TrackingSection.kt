package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneMainOnly
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.filmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.viewIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.BlockedViewState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.EditorHeading
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterAction
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorPane
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsChip
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberFilterTap
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberSavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryFirstRun
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_count_by_rules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_delete_body_uncounted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_rules_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_completed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_audiobooks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_films
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_count_works
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_dropped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_listened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_listening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_no_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_plan_listen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_plan_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_plan_watch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_planned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_relistening
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_repeating
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_rereading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_rewatching
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_score
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_updated
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_view_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_current
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_saved
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

internal val TrackStatus.icon: ImageVector get() = when (this) {
    TrackStatus.CURRENT -> Icons.Outlined.PlayArrow
    TrackStatus.PLANNED -> Icons.Outlined.BookmarkBorder
    TrackStatus.COMPLETED -> Icons.Outlined.Check
    TrackStatus.PAUSED -> Icons.Outlined.Pause
    TrackStatus.DROPPED -> Icons.Outlined.Block
    TrackStatus.REPEATING -> Icons.Outlined.Replay
}

/** docs/library.md: a list's name follows the type it holds, and a mixed list (null) takes the generic one. */
internal fun TrackStatus.label(type: ContentType?): StringResource = when (type) {
    null -> when (this) {
        TrackStatus.CURRENT -> CoreRes.string.tracking_current
        TrackStatus.PLANNED -> Res.string.tracking_planned
        TrackStatus.COMPLETED -> Res.string.tracking_completed
        TrackStatus.REPEATING -> Res.string.tracking_repeating
        TrackStatus.PAUSED -> Res.string.tracking_paused
        TrackStatus.DROPPED -> Res.string.tracking_dropped
    }

    ContentType.COMIC, ContentType.BOOK -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_reading
        TrackStatus.PLANNED -> Res.string.tracking_plan_read
        TrackStatus.COMPLETED -> Res.string.tracking_read
        TrackStatus.REPEATING -> Res.string.tracking_rereading
        else -> label(null)
    }

    ContentType.PODCAST, ContentType.MUSIC, ContentType.AUDIOBOOK -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_listening
        TrackStatus.PLANNED -> Res.string.tracking_plan_listen
        TrackStatus.COMPLETED -> Res.string.tracking_listened
        TrackStatus.REPEATING -> Res.string.tracking_relistening
        else -> label(null)
    }

    else -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_watching
        TrackStatus.PLANNED -> Res.string.tracking_plan_watch
        TrackStatus.COMPLETED -> Res.string.tracking_watched
        TrackStatus.REPEATING -> Res.string.tracking_rewatching
        else -> label(null)
    }
}

@Composable
internal fun trackStatusLabel(status: TrackStatus, type: ContentType?): String = stringResource(status.label(type))

/** "3/12", or "3" while the total is not known. */
internal fun TrackedWork.progressText(): String = total?.let { "$progress/$it" } ?: progress.toString()

internal fun scoreText(score: Int, scale: ScoreScale): String = when (scale) {
    ScoreScale.STARS_5 -> "★".repeat(scale.format(score).toInt())
    ScoreScale.FACES_3 -> listOf("☹", "😐", "☺")[scale.format(score).toInt() - 1]
    else -> scale.format(score)
}

/** The type of the rows when they are all of one media family, or null when they mix (the lists then use the generic names). */
internal fun List<TrackedWork>.oneType(): ContentType? = map { it.family }.distinct().singleOrNull()?.let { first().type }

/** The name of a part of the collection's list, over its cards. */
@Composable
internal fun CollectionHeading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

private val TrackSort.label: StringResource get() = when (this) {
    TrackSort.UPDATED -> Res.string.tracking_sort_updated
    TrackSort.TITLE -> Res.string.tracking_sort_title
    TrackSort.SCORE -> Res.string.tracking_sort_score
    TrackSort.ADDED -> Res.string.tracking_sort_added
}

/** The section this list is the page of, or stands in. */
private val CollectionList.section: LibrarySection get() = if (tag != null || rules != null) LibrarySection.LISTS else LibrarySection.entries.firstOrNull { it.family != null && it.family == family } ?: LibrarySection.WORKS

/** What the list is called: its tag, its status in the words of [type], its type of media, or All works. */
@Composable
private fun CollectionList.title(type: ContentType?): String = tag ?: status?.let { trackStatusLabel(it, type) } ?: stringResource(section.label)

/** How many works a list of [family] shows, over its cards. */
@Composable
private fun worksCount(family: FeedKind?, count: Int): String = pluralStringResource(
    when (family) {
        FeedKind.FILMS -> Res.plurals.tracking_count_films
        FeedKind.SERIES -> Res.plurals.tracking_count_series
        FeedKind.COMICS -> Res.plurals.tracking_count_comics
        FeedKind.PODCASTS -> Res.plurals.tracking_count_podcasts
        FeedKind.BOOKS -> Res.plurals.tracking_count_books
        FeedKind.AUDIOBOOKS -> Res.plurals.tracking_count_audiobooks
        else -> Res.plurals.tracking_count_works
    },
    count,
    count,
)

// why: the row is a shortcut to what was open last, not a second list of every work in progress
private const val CONTINUE_ROW_MAX = 20

/** The first [items] to continue as a row (docs/library.md), over what [state] knows of them; an entry goes to [onPlay], and [next] finds the one of a work. The row reaches over a padding of [inset] on each side. */
@Composable
internal fun CollectionContinue(items: List<ContinueItem>, state: TrackingUiState, inset: Dp, onPlay: (PlayItem) -> Unit, next: suspend (TrackedWork) -> PlayItem?) {
    val gate = LocalContentGate.current
    val nav = LocalShell.current.nav
    val runner = rememberActionRunner()
    var opening by remember { mutableStateOf<String?>(null) }
    ContinueRow(items.take(CONTINUE_ROW_MAX), state.covers, { state.visibility(gate, it) == ContentVisibility.BLUR }, { state.workInfo(gate, it) }, opening.takeIf { runner.busy }, inset) { c ->
        val work = c.work
        if (work == null) {
            onPlay(c.last.toPlayItem())
        } else {
            val run = runner.runIfIdle {
                val item = next(work)
                // why: a source that is offline or names no next entry still has the work's page to pick from
                if (item != null) {
                    onPlay(item)
                } else if (!work.isFilm) {
                    nav.openSeries(work.route())
                }
            }
            if (run != null) opening = c.id
        }
    }
}

/**
 * The saved works of [list] (docs/library.md): a Continue row of what was opened last, over a poster grid, both as the content gate leaves them. The search, the filters (media, status, tag and source, each
 * offered when it has something to choose), a sort and Statistics work on the saved works alone. An entry to continue goes to [onPlay]. One of the user's
 * lists, which is a tag, is also pinned, renamed and deleted here; [onTag] moves to the renamed one, or away (null) once it is gone. A list its rules fill finds its works by them, says so under its
 * title, and keeps a sort of its own: it is [rules], as My lists found it in [stored], or null once it is gone. With [startSearch] the list opens on its search, and [onSearchStarted] says it did. With [untouched], nothing kept or played outside the saved works, an empty All works says the library is empty.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun TrackingScreen(list: CollectionList, width: Dp, bar: SectionBar, onPlay: (PlayItem) -> Unit, onTag: (String?) -> Unit, startSearch: Boolean = false, onSearchStarted: () -> Unit = {}, viewModel: TrackingViewModel = koinViewModel(), stored: TrackingUiState = viewModel.uiState.collectAsStateWithLifecycle().value, rules: WorkList? = null, untouched: Boolean = false) {
    val rows = stored.rows
    val gate = LocalContentGate.current
    // why: the list, its chips, its counts and Statistics all start from what the gate leaves, so none tells of a hidden work
    val state = remember(stored, gate) { stored.shown(gate) }
    val tag = list.tag
    val onTagNow by rememberUpdatedState(onTag)
    val gone = rows != null && if (tag != null) !stored.hasList(tag) else list.rules != null && rules == null
    DisposableEffect(gone) {
        if (gone) onTagNow(null)
        onDispose {}
    }
    val scope = rememberCoroutineScope()
    val nav = LocalShell.current.nav
    val runner = rememberActionRunner()
    // why: everything in the list before the chips narrow it, so the chips offer what the list holds
    val held = if (list.rules == null) state.rows.orEmpty() else rules?.works.orEmpty()
    val all = remember(held, list) { held.collection(CollectionFilter(list)) }
    val filter = state.filter(list)
    val draft = state.draft(list)
    val saved by viewModel.savedViews.collectAsStateWithLifecycle()
    // why: a status or a tag is a list of its own already, so only All works has saved views
    val views = rememberSavedViewsPicker(saved, viewModel.viewEvents, COLLECTION_TAG).takeIf { list == CollectionList() }
    val offers = remember(list, all, filter.facets, draft, state.facts) { collectionOffers(list, all, listOfNotNull(filter.facets, draft), state.facts) }
    val margin = LocalGridMargin.current
    // why: a blocked view shows no works, and counting them would read as if it did
    val blocked = views?.views?.blocked == true
    if (state.stats && !blocked) return TrackingStatsPage(held.collection(filter.copy(list = list.copy(status = null), facets = filter.facets.clear(FacetKind.STATUS))), state::scaleOf) { viewModel.showStats(false) }
    // why: a list by rules has the order it was saved with, and a change of it here is not one to All works
    var rulesSort by rememberSaveable { mutableStateOf<TrackSort?>(null) }
    val sort = if (list.rules == null) state.sort else rulesSort ?: rules?.query?.collectionSort() ?: TrackSort.UPDATED
    val shown = remember(all, filter, sort) { all.collection(filter, sort) }
    val continuing = remember(state.continuing, shown, filter) { state.continuing.continuing(filter, shown) }
    val continueRow: @Composable () -> Unit = { CollectionContinue(continuing, state, margin, onPlay, viewModel::next) }
    val family = list.family
    val type = if (family != null) family.types.firstOrNull() ?: ContentType.VIDEO else remember(all, filter.facets) { all.collection(CollectionFilter(facets = filter.facets.only(FacetKind.MEDIA))).oneType() }
    val title = rules?.name ?: list.title(type)
    // why: "Search all works" reads as one phrase, while a tag keeps the spelling the user gave it
    val searched = if (tag == null && rules == null) title.replaceFirstChar { it.lowercase() } else title
    val search = rememberBarSearch(viewModel.query(list)) { viewModel.search(list, it) }
    val searching = rememberSearchToggle(search)
    val startedNow by rememberUpdatedState(onSearchStarted)
    SideEffect(startSearch) {
        if (startSearch) {
            searching.show()
            startedNow()
        }
    }
    val scroll = rememberBarScroll(if (searching.open) BarKind.Search else BarKind.Small, LibraryRoute)
    val toggleEditor = { if (draft == null) viewModel.openEditor(list) else viewModel.closeEditor() }
    val filterLabel = stringResource(if (views == null) CoreRes.string.filter_title else CoreRes.string.filter_view_title)
    // why: the editor's pane can move the icon between the bar and the chips, and one icon is what takes the focus back when it closes
    val filterAction = remember { movableContentOf<Int, Boolean, String, () -> Unit> { count, open, label, toggle -> FilterAction(count, open, COLLECTION_TAG, toggle, label) } }
    val action: (@Composable () -> Unit)? = if (offers.isEmpty() || list.rules != null) null else ({ filterAction(filter.facets.besideChips().activeCount, draft != null, filterLabel, toggleEditor) })
    val statuses = offers[FacetKind.STATUS].orEmpty().mapNotNull { value -> TrackStatus.entries.firstOrNull { it.name == value.id } }
    // why: a chip counts what picking it would list, so the status picked now does not narrow the numbers
    val counts = remember(held, filter) { held.collection(filter.copy(facets = filter.facets.clear(FacetKind.STATUS))).groupingBy { it.status }.eachCount() }
    // why: a phone's bar keeps its room for the title, as any bar does for the rules under one, and the chips have a line of their own under it
    val roomy = paneSizeClass(width).atLeastMedium
    val underBar = statuses.isNotEmpty() && (list.rules != null || !roomy)
    val place = when {
        roomy -> ViewPlace.BAR
        statuses.isNotEmpty() -> ViewPlace.CHIPS
        else -> ViewPlace.OVERFLOW
    }
    // why: the filter editor's pane takes its room from the works alone, so View counts from the width they are given and not from the page's
    var worksRoom by remember { mutableStateOf<Dp?>(null) }
    val view = WorksView(state.density, { worksRoom ?: width }, place, viewModel::setDensity)
    val underActions: (@Composable () -> Unit)? = if (place == ViewPlace.CHIPS) {
        {
            action?.invoke()
            WorksViewAction(view)
        }
    } else {
        action.takeIf { underBar }
    }
    val chips: @Composable () -> Unit = { CollectionStatusChips(statuses, counts.takeUnless { blocked }, filter.facets, type, { viewModel.pickStatus(list, it) }, underActions) }
    val under: @Composable () -> Unit = {
        if (underBar) chips()
        if (offers.isNotEmpty()) CollectionAppliedFilters(filter.facets, type, state.installed, { viewModel.removeFilter(list, it) }, { viewModel.clearApplied(list) }, views)
    }
    val viewPanel: (@Composable ColumnScope.() -> Unit)? = views?.let {
        {
            EditorHeading(stringResource(CoreRes.string.views_saved))
            SavedViewsChip(it, onBeforeSave = viewModel::applyEditor)
        }
    }
    // why: the editor stands beside the list only where this pane is wide enough for both, whatever the window's width
    val wide = paneSizeClass(width).atLeastExpanded
    var tap by rememberFilterTap(draft != null)
    val editor: @Composable () -> Unit = { CollectionFilterPanel(offers, draft ?: filter.facets, tap, type, state.installed, viewModel::edit) }
    val own = when {
        tag != null -> OwnList(
            tag,
            stored.marks[tag]?.pinned == true,
            { viewModel.pinList(tag, it) },
            { name ->
                viewModel.renameTag(tag, name)
                onTag(name)
            },
            { viewModel.deleteTag(tag) },
        )

        rules?.kind == WorkListKind.RULES -> OwnList(rules.name, rules.pinned, { viewModel.pinRules(rules.key, it) }, { viewModel.viewEvents.rename(rules.key, it) }, { viewModel.viewEvents.delete(rules.key) })

        else -> null
    }
    Column(Modifier.fillMaxSize()) {
        AppBar(title, bar.onBack, filters = chips.takeIf { statuses.isNotEmpty() && !underBar }, search = search.spec(stringResource(Res.string.tracking_search, searched), toggle = searching), scroll = scroll, subtitle = rules?.takeUnless { it.blocked }?.subtitle(type, state.installed), under = under) {
            CollectionActions(sort, { if (list.rules == null) viewModel.sortBy(it) else rulesSort = it }, action.takeUnless { underBar }, view, { viewModel.showStats(true) }, statsEnabled = !blocked, listActions = own?.let { ListActions(it.pinned, it.pin, { viewModel.renaming(true) }) { viewModel.deleting(true) } })
        }
        val grid = rememberLazyGridState()
        ScrollToTopOnReselect(LibraryRoute, grid)
        val works: @Composable () -> Unit = {
            when {
                rows == null -> {
                    val skeletonShown = rememberSkeletonDelay()
                    WorkGrid(state.density, grid) {
                        items(12, key = { "skeleton$it" }, contentType = { "skeleton" }) {
                            if (skeletonShown.value) TrackedCardSkeleton(state.density.list)
                        }
                    }
                }

                views?.views?.blocked == true -> BlockedViewState(views)

                rules?.blocked == true -> EmptyState(list.section.icon, stringResource(Res.string.lists_blocked))

                shown.isEmpty() -> Column(Modifier.fillMaxSize()) {
                    if (continuing.isNotEmpty()) Box(Modifier.padding(start = margin, end = margin, top = Spacing.sm)) { continueRow() }
                    if (all.isEmpty()) {
                        GateOrEmpty(if (list.rules == null) stored.hiddenBy(gate, list) else null, viewModel::turnSfwOff) {
                            val empty = if (tag != null) {
                                Res.string.lists_empty
                            } else if (list.rules != null) {
                                Res.string.tracking_no_match
                            } else {
                                Res.string.tracking_empty
                            }
                            if (untouched && list == CollectionList() && continuing.isEmpty()) LibraryFirstRun() else EmptyState(list.section.icon, stringResource(empty))
                        }
                    } else {
                        EmptyState(
                            list.section.icon,
                            stringResource(Res.string.tracking_no_match),
                            actionLabel = stringResource(CoreRes.string.filter_clear),
                            onAction = { viewModel.clearFilters(list) },
                            actionIcon = Icons.Default.ClearAll,
                        )
                    }
                }

                else -> Box(Modifier.fillMaxSize()) {
                    WorkGrid(state.density, grid) {
                        if (continuing.isNotEmpty()) {
                            item("continue", { GridItemSpan(maxLineSpan) }, contentType = "continue") { continueRow() }
                            item("works", { GridItemSpan(maxLineSpan) }, contentType = "heading") { CollectionHeading(worksCount(family, shown.size), Modifier.padding(top = Spacing.lg + Spacing.xs, bottom = Spacing.sm)) }
                        }
                        items(shown, key = { "${it.source}/${it.seriesId}" }, contentType = { "work" }) { w ->
                            val film = if (w.isFilm) FilmCardEvents({ runner.runIfIdle { viewModel.next(w)?.let { nav.openFilm(it.filmRoute()) } } }) { viewModel.editFilm(w) } else null
                            TrackedCard(w, type, state.reading[SubKey(w.source, w.seriesId)], state.scaleOf(w.type), state.covers[w.source to w.seriesId], state.visibility(gate, w) == ContentVisibility.BLUR, { viewModel.pickLists(w) }, sources = state.sources[SubKey(w.source, w.seriesId)] ?: 1, film = film, list = state.density.list, info = state.workInfo(gate, w)) { s -> viewModel.setStatus(w, s) }
                        }
                    }
                    ListScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }
        }
        val pixels = LocalDensity.current
        // why: only the list moves the bar; the editor's pane scrolling it away would change the pane's own height under the scroll
        val body: @Composable () -> Unit = { Box(Modifier.fillMaxSize().onSizeChanged { worksRoom = with(pixels) { it.width.toDp() } }.barScroll(scroll)) { works() } }
        if (wide) {
            SidePaneScaffold(
                paneDirective(paneAdaptiveInfo(width), partitions = 2),
                if (draft == null) SidePaneMainOnly else SidePaneBeside,
                COLLECTION_TAG,
                "$COLLECTION_TAG-filter-pane",
                Modifier.fillMaxSize(),
                main = body,
                side = { FilterEditorPane(COLLECTION_TAG, tap, { tap = it }, viewModel::applyEditor, viewModel::resetEditor, viewModel::closeEditor, intro = viewPanel) { editor() } },
            )
        } else {
            body()
        }
    }
    if (views != null) SavedViewsDialogs(views)
    if (!wide && draft != null) FilterEditorSheet(COLLECTION_TAG, tap, { tap = it }, viewModel::applyEditor, viewModel::resetEditor, viewModel::closeEditor, intro = viewPanel) { editor() }
    if (own != null && state.renaming) {
        PlaylistNameDialog(
            stringResource(Res.string.lists_rename),
            own.name,
            stringResource(CoreRes.string.common_save),
            Icons.Default.Check,
            { name ->
                scope.launch {
                    own.rename(name)
                }
            },
            { viewModel.renaming(false) },
            label = stringResource(Res.string.lists_name),
        )
    }
    if (own != null && state.deleting) {
        ConfirmDialog(
            title = stringResource(Res.string.lists_delete_title, own.name),
            // why: the works the content gate hides leave the list too, so a count of the shown ones would be wrong
            text = if (rules != null || rows.orEmpty().count { own.name in it.tagList } > all.size) stringResource(Res.string.lists_delete_body_uncounted) else pluralStringResource(Res.plurals.lists_delete_body, all.size, all.size),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = {
                scope.launch {
                    own.delete()
                    onTag(null)
                }
            },
            onDismiss = { viewModel.deleting(false) },
        )
    }
}

/** The page of this work. */
internal fun TrackedWork.route(): SeriesRoute = SeriesRoute(source, seriesId, title, poster)

/** The list the page shows when it is one the user made, by hand or by rules, and what changes it. */
private class OwnList(val name: String, val pinned: Boolean, val pin: (Boolean) -> Unit, val rename: suspend (String) -> Unit, val delete: suspend () -> Unit)

/** What fills this list and how many works it holds; [type] words its statuses. */
@Composable
private fun WorkList.subtitle(type: ContentType?, installed: List<InstalledExtension>): String {
    val rules = rulesText(query, type, installed)
    val works = worksCount(null, count)
    return if (rules.isEmpty()) stringResource(Res.string.lists_count_by_rules, works) else stringResource(Res.string.lists_rules_summary, rules, works)
}

/** What one of the user's lists does as a whole: a pin ([pinned] or not), a new name, and its deletion. */
private class ListActions(val pinned: Boolean, val onPin: (Boolean) -> Unit, val onRename: () -> Unit, val onDelete: () -> Unit)

/** Where a list of works has its View button: a phone's bar keeps its room for the title, so there it follows the filters on the chips' line, or is in the overflow with no chips. */
private enum class ViewPlace { BAR, CHIPS, OVERFLOW }

/** The layout of a list of works, [density], in the [width] they have now, with where it is changed and what a pick does. */
// why: the width is read where the button and its options are, so a pane that opens or is dragged does not draw the whole page again at every step
private class WorksView(val density: FeedDensity, val width: () -> Dp, val place: ViewPlace, val onSet: (FeedDensity) -> Unit)

@Composable
private fun WorksViewAction(view: WorksView) = ViewAction(LayoutScreen.LIBRARY, view.density, worksWidth(view.width()), view.onSet)

/** What a list of the collection does as a whole: its sort, its [filter] when the bar has the room for it, its [view], Statistics, and what one of the user's own does ([listActions]). */
@Composable
private fun CollectionActions(sort: TrackSort, onSort: (TrackSort) -> Unit, filter: (@Composable () -> Unit)?, view: WorksView, onStats: () -> Unit, statsEnabled: Boolean, listActions: ListActions?) {
    var sorting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var viewOpen by remember { mutableStateOf(false) }
    val sortLabel = stringResource(Res.string.tracking_sort)
    Box {
        IconAction(Icons.AutoMirrored.Filled.Sort, sortLabel, { sorting = true })
        DropdownMenu(sorting, { sorting = false }) {
            TrackSort.entries.forEach { s ->
                DropdownMenuItem({ Text(stringResource(s.label)) }, {
                    onSort(s)
                    sorting = false
                }, trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
            }
        }
    }
    filter?.invoke()
    if (view.place == ViewPlace.BAR) WorksViewAction(view)
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { more = true }, Modifier.testTag("$COLLECTION_TAG-more"))
        DropdownMenu(more, { more = false }) {
            fun act(action: () -> Unit) {
                more = false
                action()
            }
            if (view.place == ViewPlace.OVERFLOW) OverflowItem(stringResource(CoreRes.string.feed_view), viewIcon(view.density)) { act { viewOpen = true } }
            OverflowItem(stringResource(Res.string.tracking_stats), Icons.Outlined.Insights, enabled = statsEnabled) { act(onStats) }
            if (listActions != null) {
                PinItem(listActions.pinned) { act { listActions.onPin(it) } }
                OverflowItem(stringResource(Res.string.lists_rename), Icons.Outlined.Edit) { act(listActions.onRename) }
                OverflowItem(stringResource(Res.string.lists_delete), Icons.Outlined.Delete) { act(listActions.onDelete) }
            }
        }
        if (viewOpen) ViewOptions(LayoutScreen.LIBRARY, view.density, worksWidth(view.width()), view.onSet, { viewOpen = false })
    }
}
