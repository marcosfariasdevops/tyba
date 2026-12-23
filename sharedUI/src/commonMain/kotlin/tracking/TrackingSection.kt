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
import androidx.compose.material.icons.automirrored.outlined.Label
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
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarSearch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.BlockedViewState
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorPane
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsItem
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberFilterTap
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.rememberSavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_collection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_completed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_dropped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_library_heading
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete_body_uncounted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_current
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

/**
 * docs/library.md: the collection heads Library's list, with counts: all works, the statuses, then the user's tags (docs/backup.md); the other sections
 * follow under Library. [selected] is the list open now, null while another section shows.
 */
@Composable
internal fun ColumnScope.TrackingListItems(
    rows: List<TrackedWork>,
    selected: CollectionList?,
    onAll: () -> Unit,
    onPick: (TrackStatus) -> Unit,
    onTag: (String) -> Unit,
) {
    val type = rows.oneType()
    ListHeading(stringResource(Res.string.tracking_collection), Modifier)
    SectionItem(stringResource(LibrarySection.WORKS.label), LibrarySection.WORKS.icon, selected == CollectionList(), onAll, rows.size)
    TrackStatus.entries.forEach { s ->
        SectionItem(trackStatusLabel(s, type), s.icon, selected == CollectionList(status = s), { onPick(s) }, rows.count { it.status == s })
    }
    val tags = trackTags(rows)
    if (tags.isNotEmpty()) {
        ListHeading(stringResource(Res.string.tracking_tags))
        tags.forEach { t ->
            SectionItem(t, Icons.AutoMirrored.Outlined.Label, selected == CollectionList(tag = t), { onTag(t) }, rows.count { t in it.tagList })
        }
    }
    ListHeading(stringResource(Res.string.tracking_library_heading))
}

/** One of Library's sections in its list (docs/ui.md), with the [count] of what a list of the collection holds. */
@Composable
internal fun SectionItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, count: Int? = null) {
    val style = MaterialTheme.typography.labelLarge
    NavigationDrawerItem(
        label = { Text(label, style = if (selected) style.copy(fontWeight = FontWeight.SemiBold) else style, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        badge = count?.let { { Text(it.toString(), style = style) } },
        // why: a drawer's 56dp rows would push the last of fourteen sections out of an expanded window; a mouse needs 44dp (A11Y-48), a finger 48dp
        modifier = Modifier.height(if (LocalDesktop.current) 44.dp else 48.dp).semantics { role = Role.RadioButton },
    )
}

@Composable
private fun ListHeading(text: String, modifier: Modifier = Modifier.padding(top = Spacing.sm)) = Text(
    text,
    modifier.padding(start = Spacing.lg, bottom = Spacing.xs).semantics { heading() },
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
)

/** The name of a part of the collection's list, over its cards. */
@Composable
internal fun CollectionHeading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

private val TrackSort.label: StringResource get() = when (this) {
    TrackSort.UPDATED -> Res.string.tracking_sort_updated
    TrackSort.TITLE -> Res.string.tracking_sort_title
    TrackSort.SCORE -> Res.string.tracking_sort_score
    TrackSort.ADDED -> Res.string.tracking_sort_added
}

/** What the list is called: its tag, its status in the words of [type], or All works. */
@Composable
private fun CollectionList.title(type: ContentType?): String = tag ?: status?.let { trackStatusLabel(it, type) } ?: stringResource(LibrarySection.WORKS.label)

// why: the row is a shortcut to what was open last, not a second list of every work in progress
private const val CONTINUE_ROW_MAX = 20

/**
 * The saved works of [list] (docs/library.md): a Continue row of what was opened last, over a poster grid, both as the content gate leaves them. The search, the filters (media, status, tag and source, each
 * offered when it has something to choose), a sort and Statistics work on the saved works alone. An entry to continue goes to [onPlay]. A tag's list also
 * renames and deletes the tag (docs/backup.md); [onTag] moves to the renamed tag, or away (null) once the tag is gone.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun TrackingScreen(list: CollectionList, width: Dp, bar: SectionBar, onPlay: (PlayItem) -> Unit, onTag: (String?) -> Unit, viewModel: TrackingViewModel = koinViewModel()) {
    val stored by viewModel.uiState.collectAsStateWithLifecycle()
    val rows = stored.rows
    val gate = LocalContentGate.current
    // why: the list, its chips, its counts and Statistics all start from what the gate leaves, so none tells of a hidden work
    val state = remember(stored, gate) { stored.shown(gate) }
    val tag = list.tag
    val onTagNow by rememberUpdatedState(onTag)
    DisposableEffect(rows, tag) {
        val current = rows
        if (tag != null && current != null && tag !in trackTags(current)) onTagNow(null)
        onDispose {}
    }
    val scope = rememberCoroutineScope()
    val runner = rememberActionRunner()
    val nav = LocalShell.current.nav
    // why: everything in the list before the chips narrow it, so the chips offer what the list holds
    val all = remember(state.rows, list) { state.rows.orEmpty().collection(CollectionFilter(list)) }
    val filter = state.filter(list)
    val draft = state.draft(list)
    val saved by viewModel.savedViews.collectAsStateWithLifecycle()
    // why: a status or a tag is a list of its own already, so only All works has saved views
    val views = rememberSavedViewsPicker(saved, viewModel.viewEvents, COLLECTION_TAG).takeIf { list == CollectionList() }
    val offers = remember(list, all, filter.facets, draft) { collectionOffers(list, all, listOfNotNull(filter.facets, draft)) }
    val margin = LocalGridMargin.current
    // why: a blocked view shows no works, and counting them would read as if it did
    val blocked = views?.views?.blocked == true
    if (state.stats && !blocked) return TrackingStatsPage(state.rows.orEmpty().collection(CollectionFilter(list.copy(status = null), filter.facets.clear(FacetKind.STATUS))), state::scaleOf) { viewModel.showStats(false) }
    val sort = state.sort
    val shown = remember(all, filter, sort) { all.collection(filter, sort) }
    val continuing = remember(state.continuing, shown, filter) { state.continuing.continuing(filter, shown).take(CONTINUE_ROW_MAX) }
    var opening by remember { mutableStateOf<String?>(null) }
    val continueRow: @Composable () -> Unit = {
        ContinueRow(continuing, state.covers, { state.visibility(gate, it) == ContentVisibility.BLUR }, opening.takeIf { runner.busy }, margin) { c ->
            val work = c.work
            if (work == null) {
                onPlay(c.last.toPlayItem())
            } else {
                val run = runner.runIfIdle {
                    val item = viewModel.next(work)
                    // why: a source that is offline or names no next entry still has the work's page to pick from
                    if (item != null) onPlay(item) else nav.openSeries(work.route())
                }
                if (run != null) opening = c.id
            }
        }
    }
    val type = remember(all, filter.facets) { all.collection(CollectionFilter(facets = filter.facets.only(FacetKind.MEDIA))).oneType() }
    val title = list.title(type)
    // why: "Search all works" reads as one phrase, while a tag keeps the spelling the user gave it
    val searched = if (tag == null) title.replaceFirstChar { it.lowercase() } else title
    val search = rememberBarSearch(viewModel.query(list)) { viewModel.search(list, it) }
    val scroll = rememberBarScroll(BarKind.Search)
    // why: on a compact window the button would take a family's room in the quick row, as in the Feed
    val viewsInOverflow = !LocalShell.current.window.atLeastMedium
    val filters: (@Composable () -> Unit)? = if (offers.isEmpty()) {
        null
    } else {
        {
            CollectionFilterBar(
                offers,
                filter.facets,
                type,
                state.installed,
                filtersOpen = draft != null,
                onPickMedia = { viewModel.pickMedia(list, it) },
                onToggleFilters = { if (draft == null) viewModel.openEditor(list) else viewModel.closeEditor() },
                onRemove = { viewModel.removeFilter(list, it) },
                onClear = { viewModel.clearApplied(list) },
                views = views.takeUnless { viewsInOverflow },
                active = views,
            )
        }
    }
    // why: the editor stands beside the list only where this pane is wide enough for both, whatever the window's width
    val wide = paneSizeClass(width).atLeastExpanded
    var tap by rememberFilterTap(draft != null)
    val editor: @Composable () -> Unit = { CollectionFilterPanel(offers, draft ?: filter.facets, tap, type, state.installed, viewModel::edit) }
    Column(Modifier.fillMaxSize()) {
        AppBar(title, bar.onBack, filters = filters, search = search.spec(stringResource(Res.string.tracking_search, searched)), scroll = scroll) {
            CollectionActions(sort, viewModel::sortBy, { viewModel.showStats(true) }, statsEnabled = !blocked, onRename = { viewModel.renaming(true) }.takeIf { tag != null }, onDelete = { viewModel.deleting(true) }.takeIf { tag != null }, views = views.takeIf { viewsInOverflow && offers.isNotEmpty() })
        }
        val grid = rememberLazyGridState()
        ScrollToTopOnReselect(LibraryRoute, grid)
        val works: @Composable () -> Unit = {
            when {
                rows == null -> {
                    val skeletonShown = rememberSkeletonDelay()
                    WorkGrid(grid) {
                        items(12, key = { "skeleton$it" }, contentType = { "skeleton" }) {
                            if (skeletonShown.value) TrackedCardSkeleton()
                        }
                    }
                }

                views?.views?.blocked == true -> BlockedViewState(views)

                shown.isEmpty() -> Column(Modifier.fillMaxSize()) {
                    if (continuing.isNotEmpty()) Box(Modifier.padding(start = margin, end = margin, top = Spacing.sm)) { continueRow() }
                    if (all.isEmpty()) {
                        GateOrEmpty(stored.hiddenBy(gate, list), viewModel::turnSfwOff) { EmptyState(LibrarySection.WORKS.icon, stringResource(Res.string.tracking_empty)) }
                    } else {
                        EmptyState(
                            LibrarySection.WORKS.icon,
                            stringResource(Res.string.tracking_no_match),
                            actionLabel = stringResource(CoreRes.string.filter_clear),
                            onAction = { viewModel.clearFilters(list) },
                            actionIcon = Icons.Default.ClearAll,
                        )
                    }
                }

                else -> Box(Modifier.fillMaxSize()) {
                    WorkGrid(grid) {
                        if (continuing.isNotEmpty()) {
                            item("continue", { GridItemSpan(maxLineSpan) }, contentType = "continue") { continueRow() }
                            item("works", { GridItemSpan(maxLineSpan) }, contentType = "heading") { CollectionHeading(title, Modifier.padding(top = Spacing.lg + Spacing.xs, bottom = Spacing.sm)) }
                        }
                        items(shown, key = { "${it.source}/${it.seriesId}" }, contentType = { "work" }) { w ->
                            TrackedCard(w, state.reading[SubKey(w.source, w.seriesId)], state.scaleOf(w.type), state.covers[w.source to w.seriesId], state.visibility(gate, w) == ContentVisibility.BLUR) { s -> viewModel.setStatus(w, s) }
                        }
                    }
                    ListScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }
        }
        // why: only the list moves the bar; the editor's pane scrolling it away would change the pane's own height under the scroll
        val body: @Composable () -> Unit = { Box(Modifier.fillMaxSize().barScroll(scroll)) { works() } }
        if (wide) {
            SidePaneScaffold(
                calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = 2),
                if (draft == null) SidePaneMainOnly else SidePaneBeside,
                COLLECTION_TAG,
                "$COLLECTION_TAG-filter-pane",
                Modifier.fillMaxSize(),
                main = body,
                side = { FilterEditorPane(COLLECTION_TAG, tap, { tap = it }, viewModel::applyEditor, viewModel::resetEditor, viewModel::closeEditor) { editor() } },
            )
        } else {
            body()
        }
    }
    if (views != null) SavedViewsDialogs(views)
    if (!wide && draft != null) FilterEditorSheet(COLLECTION_TAG, tap, { tap = it }, viewModel::applyEditor, viewModel::resetEditor, viewModel::closeEditor) { editor() }
    if (tag != null && state.renaming) {
        PlaylistNameDialog(
            stringResource(Res.string.tracking_tag_rename),
            tag,
            stringResource(CoreRes.string.common_save),
            Icons.Default.Check,
            { name ->
                scope.launch {
                    viewModel.renameTag(tag, name)
                    onTag(name)
                }
            },
            { viewModel.renaming(false) },
            label = stringResource(Res.string.tracking_tag_name),
        )
    }
    if (tag != null && state.deleting) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_tag_delete_title, tag),
            // why: the tag also leaves the works the content gate hides, so a count of the shown ones would be wrong
            text = if (rows.orEmpty().count { tag in it.tagList } > all.size) stringResource(Res.string.tracking_tag_delete_body_uncounted) else pluralStringResource(Res.plurals.tracking_tag_delete_body, all.size, all.size),
            confirmLabel = stringResource(CoreRes.string.common_delete),
            destructive = true,
            onConfirm = {
                scope.launch {
                    viewModel.deleteTag(tag)
                    onTag(null)
                }
            },
            onDismiss = { viewModel.deleting(false) },
        )
    }
}

/** The page of this work. */
internal fun TrackedWork.route(): SeriesRoute = SeriesRoute(source, seriesId, title, poster)

/** What a list of the collection does as a whole: its sort, beside the overflow from medium width and in it on compact windows, the saved [views] where the quick row has no room for them, Statistics, and a tag's rename and delete. */
@Composable
private fun CollectionActions(sort: TrackSort, onSort: (TrackSort) -> Unit, onStats: () -> Unit, statsEnabled: Boolean, onRename: (() -> Unit)?, onDelete: (() -> Unit)?, views: SavedViewsPicker?) {
    var sorting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var viewsOpen by remember { mutableStateOf(false) }
    val sortLabel = stringResource(Res.string.tracking_sort)
    val sortMenu: @Composable () -> Unit = {
        DropdownMenu(sorting, { sorting = false }) {
            TrackSort.entries.forEach { s ->
                DropdownMenuItem({ Text(stringResource(s.label)) }, {
                    onSort(s)
                    sorting = false
                }, trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
            }
        }
    }
    // why: a phone's search field needs the room of a second button
    val beside = LocalShell.current.window.atLeastMedium
    if (beside) {
        Box {
            IconAction(Icons.AutoMirrored.Filled.Sort, sortLabel, { sorting = true })
            sortMenu()
        }
    }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { more = true }, Modifier.testTag("$COLLECTION_TAG-more"))
        DropdownMenu(more, { more = false }) {
            fun act(action: () -> Unit) {
                more = false
                action()
            }
            if (!beside) OverflowItem(sortLabel, Icons.AutoMirrored.Filled.Sort) { act { sorting = true } }
            if (views != null) SavedViewsItem(views) { act { viewsOpen = true } }
            OverflowItem(stringResource(Res.string.tracking_stats), Icons.Outlined.Insights, enabled = statsEnabled) { act(onStats) }
            if (onRename != null) OverflowItem(stringResource(Res.string.tracking_tag_rename), Icons.Outlined.Edit) { act(onRename) }
            if (onDelete != null) OverflowItem(stringResource(Res.string.tracking_tag_delete), Icons.Outlined.Delete) { act(onDelete) }
        }
        if (!beside) sortMenu()
        if (views != null) SavedViewsMenu(views, viewsOpen) { viewsOpen = false }
    }
}
