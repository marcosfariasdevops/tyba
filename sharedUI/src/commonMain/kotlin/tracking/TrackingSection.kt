package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackingStats
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibraryRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlaylistNameDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_completed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_current
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_dropped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_library_heading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_listened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_listening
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_score
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_sort_updated
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_delete_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_type_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_type_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_type_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_type_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

internal val TrackStatus.icon: ImageVector get() = when (this) {
    TrackStatus.CURRENT -> Icons.Outlined.PlayCircle
    TrackStatus.PLANNED -> Icons.Outlined.BookmarkAdd
    TrackStatus.COMPLETED -> Icons.Outlined.CheckCircle
    TrackStatus.PAUSED -> Icons.Outlined.PauseCircle
    TrackStatus.DROPPED -> Icons.Outlined.Block
    TrackStatus.REPEATING -> Icons.Outlined.Replay
}

/** docs/library.md: a list's name follows the type it holds, and a mixed list (null) takes the generic one. */
internal fun TrackStatus.label(type: ContentType?): StringResource = when (type) {
    null -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_current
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

private fun ContentType.kindLabel(): StringResource = when (this) {
    ContentType.COMIC -> Res.string.tracking_type_comics
    ContentType.BOOK, ContentType.AUDIOBOOK -> Res.string.tracking_type_books
    ContentType.PODCAST, ContentType.MUSIC -> Res.string.tracking_type_podcasts
    else -> Res.string.tracking_type_series
}

/** "3/12", or "3" while the total is not known. */
internal fun TrackedWork.progressText(): String = total?.let { "$progress/$it" } ?: progress.toString()

internal fun scoreText(score: Int, scale: ScoreScale): String = when (scale) {
    ScoreScale.STARS_5 -> "★".repeat(scale.format(score).toInt())
    ScoreScale.FACES_3 -> listOf("☹", "😐", "☺")[scale.format(score).toInt() - 1]
    else -> scale.format(score)
}

/** The one type of every row, or null when they mix (the lists then use the generic names). */
internal fun List<TrackedWork>.oneType(): ContentType? = map { it.type.kindLabel() }.distinct().singleOrNull()?.let { first().type }

/** docs/library.md: the statuses head Library's list, with their counts, under a Tracking heading, then the user's tags (docs/backup.md); the sections follow under Library. */
@Composable
internal fun ColumnScope.TrackingListItems(
    rows: List<TrackedWork>,
    selected: TrackStatus?,
    selectedTag: String?,
    onPick: (TrackStatus) -> Unit,
    onTag: (String) -> Unit,
) {
    val type = rows.oneType()
    ListHeading(stringResource(CoreRes.string.tracking_title))
    TrackStatus.entries.forEach { s ->
        NavigationDrawerItem(
            label = { Text(trackStatusLabel(s, type)) },
            selected = s == selected && selectedTag == null,
            onClick = { onPick(s) },
            icon = { Icon(s.icon, null) },
            badge = { Text(rows.count { it.status == s }.toString()) },
            modifier = Modifier.semantics { role = Role.RadioButton },
        )
    }
    val tags = trackTags(rows)
    if (tags.isNotEmpty()) {
        ListHeading(stringResource(Res.string.tracking_tags))
        tags.forEach { t ->
            NavigationDrawerItem(
                label = { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                selected = selected != null && t == selectedTag,
                onClick = { onTag(t) },
                icon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
                badge = { Text(rows.count { t in it.tagList }.toString()) },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
    HorizontalDivider(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm))
    ListHeading(stringResource(Res.string.tracking_library_heading))
}

@Composable
private fun ListHeading(text: String) = Text(text, Modifier.padding(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.xs), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

private val TrackSort.label: StringResource get() = when (this) {
    TrackSort.UPDATED -> Res.string.tracking_sort_updated
    TrackSort.TITLE -> Res.string.tracking_sort_title
    TrackSort.SCORE -> Res.string.tracking_sort_score
    TrackSort.ADDED -> Res.string.tracking_sort_added
}

/**
 * One status's works as a poster grid, with type chips when the lists hold more than one type, a sort and Statistics.
 * With a [tag] (docs/backup.md): the works with that tag instead, status chips next to the type chips, and Rename and Delete; [onTag] moves to the renamed tag, or back to [status] (null) once the tag is gone.
 */
@Composable
internal fun TrackingScreen(status: TrackStatus, tag: String?, width: Dp, bar: SectionBar, onTag: (String?) -> Unit, viewModel: TrackingViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rows = state.rows
    val onTagNow by rememberUpdatedState(onTag)
    DisposableEffect(rows, tag) {
        val current = rows
        if (tag != null && current != null && tag !in trackTags(current)) onTagNow(null)
        onDispose {}
    }
    val scope = rememberCoroutineScope()
    fun scaleOf(t: ContentType) = state.scales.getValue(if (t == ContentType.LIVE) ContentType.VIDEO else t)
    val all = rows.orEmpty().let { r -> if (tag == null) r else r.filter { tag in it.tagList } }
    // why: the picked status belongs to the tag it was picked in, so another tag (or none) starts at All
    val tagStatus = state.tagStatusName?.takeIf { state.tagStatusTag == tag }?.let { TrackStatus.valueOf(it) }
    val types = all.map { it.type.kindLabel() }.distinct()
    val type = state.typeName?.let { n -> ContentType.entries.firstOrNull { it.name == n } }?.takeIf { it.kindLabel() in types }
    val margin = LocalGridMargin.current
    if (state.stats) return TrackingStatsPage(all, type, ::scaleOf) { viewModel.showStats(false) }
    val sort = state.sort
    val shown = all.filter { (if (tag == null) it.status == status else tagStatus == null || it.status == tagStatus) && (type == null || it.type.kindLabel() == type.kindLabel()) }.let { list ->
        when (sort) {
            TrackSort.UPDATED -> list
            TrackSort.TITLE -> list.sortedBy { it.title.lowercase() }
            TrackSort.SCORE -> list.sortedByDescending { it.score ?: -1 }
            TrackSort.ADDED -> list.sortedByDescending { it.addedAtMillis }
        }
    }
    val statuses = if (tag == null) emptyList() else TrackStatus.entries.filter { s -> s == tagStatus || all.any { it.status == s } }
    val chips: (@Composable () -> Unit)? = if (types.size < 2 && statuses.size < 2) {
        null
    } else {
        {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = margin, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (statuses.size >= 2) {
                    FilterChip(tagStatus == null, { viewModel.pickTagStatus(checkNotNull(tag), null) }, { Text(stringResource(CoreRes.string.common_all)) })
                    statuses.forEach { s ->
                        FilterChip(s == tagStatus, { viewModel.pickTagStatus(checkNotNull(tag), if (s == tagStatus) null else s) }, { Text(trackStatusLabel(s, all.oneType())) }, leadingIcon = { Icon(s.icon, null, Modifier.size(18.dp)) })
                    }
                }
                if (types.size >= 2) FilterChip(type == null, { viewModel.pickType(null) }, { Text(stringResource(CoreRes.string.common_all)) })
                if (types.size >= 2) {
                    types.forEach { t ->
                        val sample = all.first { it.type.kindLabel() == t }.type
                        FilterChip(type?.kindLabel() == t, { viewModel.pickType(sample.name) }, { Text(stringResource(t)) })
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        AppBar(tag ?: trackStatusLabel(status, type ?: all.oneType()), bar.onBack, filters = chips) {
            var sorting by remember { mutableStateOf(false) }
            Box {
                IconAction(Icons.AutoMirrored.Filled.Sort, stringResource(Res.string.tracking_sort), { sorting = true })
                DropdownMenu(sorting, { sorting = false }) {
                    TrackSort.entries.forEach { s ->
                        DropdownMenuItem({ Text(stringResource(s.label)) }, {
                            viewModel.sortBy(s)
                            sorting = false
                        }, trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
                    }
                }
            }
            IconAction(Icons.Outlined.Insights, stringResource(Res.string.tracking_stats), { viewModel.showStats(true) })
            if (tag != null) {
                var more by remember { mutableStateOf(false) }
                Box {
                    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { more = true })
                    DropdownMenu(more, { more = false }) {
                        DropdownMenuItem({ Text(stringResource(Res.string.tracking_tag_rename)) }, {
                            more = false
                            viewModel.renaming(true)
                        }, leadingIcon = { Icon(Icons.Outlined.Edit, null) })
                        DropdownMenuItem({ Text(stringResource(Res.string.tracking_tag_delete)) }, {
                            more = false
                            viewModel.deleting(true)
                        }, leadingIcon = { Icon(Icons.Outlined.Delete, null) })
                    }
                }
            }
        }
        val grid = rememberLazyGridState()
        ScrollToTopOnReselect(LibraryRoute, grid)
        when {
            rows == null -> {
                val skeletonShown = rememberSkeletonDelay()
                Box(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        GridCells.Adaptive(if (!paneSizeClass(width).atLeastMedium) 104.dp else 144.dp),
                        Modifier.fillMaxSize(),
                        grid,
                        contentPadding = PaddingValues(start = margin - Spacing.xs, end = margin - Spacing.xs, top = Spacing.sm, bottom = Spacing.xxl),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        items(8, key = { "skeleton$it" }, contentType = { "skeleton" }) {
                            if (skeletonShown.value) SkeletonCard(shape = CardShape.PORTRAIT)
                        }
                    }
                }
            }

            shown.isEmpty() -> EmptyState(Icons.Outlined.CollectionsBookmark, stringResource(if (tag == null) Res.string.tracking_empty else Res.string.tracking_tag_empty))

            else -> Box(Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    GridCells.Adaptive(if (!paneSizeClass(width).atLeastMedium) 104.dp else 144.dp),
                    Modifier.fillMaxSize(),
                    grid,
                    contentPadding = PaddingValues(start = margin - Spacing.xs, end = margin - Spacing.xs, top = Spacing.sm, bottom = Spacing.xxl),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    items(shown, key = { "${it.source}/${it.seriesId}" }) { TrackedCard(it, scaleOf(it.type), state.covers[it.source to it.seriesId]) { s -> viewModel.setStatus(it, s) } }
                }
                ListScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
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
            text = pluralStringResource(Res.plurals.tracking_tag_delete_body, all.size, all.size),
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

@Composable
private fun TrackedCard(w: TrackedWork, scale: ScoreScale, custom: ByteArray?, onStatus: (TrackStatus) -> Unit) {
    val context = LocalPlatformContext.current
    val nav = LocalShell.current.nav
    var menu by remember { mutableStateOf(false) }
    val more = stringResource(CoreRes.string.common_more_options)
    val statuses: @Composable ColumnScope.(() -> Unit) -> Unit = { close ->
        TrackStatus.entries.forEach { s ->
            DropdownMenuItem(
                { Text(trackStatusLabel(s, w.type)) },
                {
                    close()
                    onStatus(s)
                },
                leadingIcon = { Icon(s.icon, null) },
                trailingIcon = { if (s == w.status) Icon(Icons.Default.Check, null) },
            )
        }
    }
    ContextMenuBox(statuses) { right ->
        Column(
            right.testTag("tracked-card").clip(MaterialTheme.shapes.medium).clickable { nav.openSeries(SeriesRoute(w.source, w.seriesId, w.title, w.poster)) }
                .padding(Spacing.xs).semantics(mergeDescendants = true) { contentDescription = w.title },
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(CardShape.PORTRAIT.aspect).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                (custom ?: w.poster?.let { sourceImageModel(context, it, w.source) })?.let { AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop) }
                w.score?.let { s ->
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(Spacing.xs).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (scale != ScoreScale.STARS_5 && scale != ScoreScale.FACES_3) Icon(Icons.Default.Star, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(scoreText(s, scale), style = MaterialTheme.typography.labelSmall)
                    }
                }
                val total = w.total
                if (total != null && total > 0 && w.progress > 0) {
                    LinearProgressIndicator(
                        { (w.progress.toFloat() / total).coerceIn(0f, 1f) },
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(Spacing.sm).height(4.dp),
                        drawStopIndicator = {},
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f).padding(top = Spacing.xs)) {
                    Text(w.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(w.progressText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    Tip(more) { IconButton({ menu = true }, Modifier.size(32.dp).semantics { contentDescription = more }) { Icon(Icons.Default.MoreVert, null, Modifier.size(18.dp)) } }
                    DropdownMenu(menu, { menu = false }) { statuses { menu = false } }
                }
            }
        }
    }
}
