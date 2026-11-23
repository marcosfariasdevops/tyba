package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.core.library.ScoreScalePref
import io.gitlab.marcosfariasdev.tyba.core.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.core.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.core.library.setTrackStatus
import io.gitlab.marcosfariasdev.tyba.core.library.trackedWorks
import io.gitlab.marcosfariasdev.tyba.core.library.trackingStats
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val TrackStatus.icon: ImageVector get() = when (this) {
    TrackStatus.CURRENT -> Icons.Outlined.PlayCircle
    TrackStatus.PLANNED -> Icons.Outlined.BookmarkAdd
    TrackStatus.COMPLETED -> Icons.Outlined.CheckCircle
    TrackStatus.PAUSED -> Icons.Outlined.PauseCircle
    TrackStatus.DROPPED -> Icons.Outlined.Block
    TrackStatus.REPEATING -> Icons.Outlined.Replay
}

/** ADR 0070: a list's name follows the type it holds, and a mixed list (null) takes the generic one. */
private fun TrackStatus.label(type: ContentType?): StringResource = when (type) {
    null -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_current
        TrackStatus.PLANNED -> Res.string.tracking_planned
        TrackStatus.COMPLETED -> Res.string.tracking_completed
        TrackStatus.REPEATING -> Res.string.tracking_repeating
        TrackStatus.PAUSED -> Res.string.tracking_paused
        TrackStatus.DROPPED -> Res.string.tracking_dropped
    }
    ContentType.COMIC -> when (this) {
        TrackStatus.CURRENT -> Res.string.tracking_reading
        TrackStatus.PLANNED -> Res.string.tracking_plan_read
        TrackStatus.COMPLETED -> Res.string.tracking_read
        TrackStatus.REPEATING -> Res.string.tracking_rereading
        else -> label(null)
    }
    ContentType.PODCAST, ContentType.MUSIC -> when (this) {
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
    ContentType.PODCAST, ContentType.MUSIC -> Res.string.tracking_type_podcasts
    else -> Res.string.tracking_type_series
}

internal val ScoreScale.label: StringResource get() = when (this) {
    ScoreScale.POINT_10 -> Res.string.tracking_scale_10
    ScoreScale.POINT_10_DECIMAL -> Res.string.tracking_scale_10d
    ScoreScale.POINT_100 -> Res.string.tracking_scale_100
    ScoreScale.STARS_5 -> Res.string.tracking_scale_5
    ScoreScale.FACES_3 -> Res.string.tracking_scale_3
}

/** "3/12", or "3" while the total is not known. */
internal fun TrackedWork.progressText(): String = total?.let { "$progress/$it" } ?: progress.toString()

@Composable
internal fun scoreText(score: Int, scale: ScoreScale): String = when (scale) {
    ScoreScale.STARS_5 -> "★".repeat(scale.format(score).toInt())
    ScoreScale.FACES_3 -> listOf("☹", "😐", "☺")[scale.format(score).toInt() - 1]
    else -> scale.format(score)
}

/** The one type of every row, or null when they mix (the lists then use the generic names). */
private fun List<TrackedWork>.oneType(): ContentType? = map { it.type.kindLabel() }.distinct().singleOrNull()?.let { first().type }

/** ADR 0070: the statuses head Library's list, with their counts, under a Tracking heading; the sections follow under Library. */
@Composable
internal fun ColumnScope.TrackingListItems(library: Library, selected: TrackStatus?, onPick: (TrackStatus) -> Unit) {
    val rows by remember { library.trackedWorks() }.collectAsState(emptyList())
    val type = rows.oneType()
    ListHeading(stringResource(Res.string.tracking_title))
    TrackStatus.entries.forEach { s ->
        NavigationDrawerItem(
            label = { Text(trackStatusLabel(s, type)) }, selected = s == selected, onClick = { onPick(s) },
            icon = { Icon(s.icon, null) }, badge = { Text(rows.count { it.status == s }.toString()) },
            modifier = Modifier.semantics { role = Role.RadioButton },
        )
    }
    HorizontalDivider(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm))
    ListHeading(stringResource(Res.string.tracking_library_heading))
}

@Composable
private fun ListHeading(text: String) =
    Text(text, Modifier.padding(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.xs), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

private enum class TrackSort(val label: StringResource) {
    UPDATED(Res.string.tracking_sort_updated), TITLE(Res.string.tracking_sort_title), SCORE(Res.string.tracking_sort_score), ADDED(Res.string.tracking_sort_added),
}

/** One status's works as a poster grid, with type chips when the lists hold more than one type, a sort and Statistics. */
@Composable
internal fun TrackingSection(library: Library, status: TrackStatus, width: Dp, bar: SectionBar) {
    val rows by remember { library.trackedWorks() }.collectAsState(null)
    var typeName by rememberSaveable { mutableStateOf<String?>(null) }
    var sortName by rememberSaveable { mutableStateOf(TrackSort.UPDATED.name) }
    var stats by rememberSaveable { mutableStateOf(false) }
    val scale = rememberPref(library, ScoreScalePref).value
    val all = rows.orEmpty()
    val types = all.map { it.type.kindLabel() }.distinct()
    val type = typeName?.let { n -> ContentType.entries.firstOrNull { it.name == n } }?.takeIf { it.kindLabel() in types }
    val margin = LocalGridMargin.current
    if (stats) return TrackingStatsPage(all, type, scale) { stats = false }
    val sort = TrackSort.valueOf(sortName)
    val shown = all.filter { it.status == status && (type == null || it.type.kindLabel() == type.kindLabel()) }.let { list ->
        when (sort) {
            TrackSort.UPDATED -> list
            TrackSort.TITLE -> list.sortedBy { it.title.lowercase() }
            TrackSort.SCORE -> list.sortedByDescending { it.score ?: -1 }
            TrackSort.ADDED -> list.sortedByDescending { it.addedAtMillis }
        }
    }
    val chips: (@Composable () -> Unit)? = if (types.size < 2) null else { {
        Row(Modifier.padding(horizontal = margin, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FilterChip(type == null, { typeName = null }, { Text(stringResource(Res.string.common_all)) })
            types.forEach { t ->
                val sample = all.first { it.type.kindLabel() == t }.type
                FilterChip(type?.kindLabel() == t, { typeName = sample.name }, { Text(stringResource(t)) })
            }
        }
    } }
    Column(Modifier.fillMaxSize()) {
        AppBar(trackStatusLabel(status, type ?: all.oneType()), bar.onBack, filters = chips) {
            var sorting by remember { mutableStateOf(false) }
            Box {
                IconAction(Icons.AutoMirrored.Filled.Sort, stringResource(Res.string.tracking_sort), { sorting = true })
                DropdownMenu(sorting, { sorting = false }) {
                    TrackSort.entries.forEach { s ->
                        DropdownMenuItem({ Text(stringResource(s.label)) }, { sortName = s.name; sorting = false }, trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) })
                    }
                }
            }
            IconAction(Icons.Outlined.Insights, stringResource(Res.string.tracking_stats), { stats = true })
        }
        val grid = rememberLazyGridState()
        ScrollToTopOnReselect(Routes.LIBRARY, grid)
        when {
            rows == null -> Unit
            shown.isEmpty() -> EmptyState(Icons.Outlined.CollectionsBookmark, stringResource(Res.string.tracking_empty))
            else -> LazyVerticalGrid(
                GridCells.Adaptive(if (width < 600.dp) 104.dp else 144.dp), Modifier.fillMaxSize(), grid,
                contentPadding = PaddingValues(start = margin - Spacing.xs, end = margin - Spacing.xs, top = Spacing.sm, bottom = Spacing.xxl),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(shown, key = { "${it.source}/${it.seriesId}" }) { TrackedCard(library, it, scale) }
            }
        }
    }
}

@Composable
private fun TrackedCard(library: Library, w: TrackedWork, scale: ScoreScale) {
    val nav = LocalShell.current.nav
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val more = stringResource(Res.string.common_more_options)
    Column(
        Modifier.clip(MaterialTheme.shapes.medium).clickable { nav.openSeries(SeriesRoute(w.source, w.seriesId, w.title, w.poster)) }
            .padding(Spacing.xs).semantics(mergeDescendants = true) { contentDescription = w.title },
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            w.poster?.let { AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop) }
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
            if (total != null && total > 0 && w.progress > 0) LinearProgressIndicator(
                { (w.progress.toFloat() / total).coerceIn(0f, 1f) }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(Spacing.sm).height(4.dp), drawStopIndicator = {},
            )
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = Spacing.xs)) {
                Text(w.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(w.progressText(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton({ menu = true }, Modifier.size(32.dp).semantics { contentDescription = more }) { Icon(Icons.Default.MoreVert, null, Modifier.size(18.dp)) }
                DropdownMenu(menu, { menu = false }) {
                    TrackStatus.entries.forEach { s ->
                        DropdownMenuItem(
                            { Text(trackStatusLabel(s, w.type)) }, { menu = false; scope.launch { library.setTrackStatus(w.source, w.seriesId, s) } },
                            leadingIcon = { Icon(s.icon, null) }, trailingIcon = { if (s == w.status) Icon(Icons.Default.Check, null) },
                        )
                    }
                }
            }
        }
    }
}

/** ADR 0070: counts per list, entries finished, mean score, how scores spread, and works completed per year. */
@Composable
private fun TrackingStatsPage(rows: List<TrackedWork>, type: ContentType?, scale: ScoreScale, onBack: () -> Unit) {
    val s = trackingStats(rows, type)
    val margin = LocalGridMargin.current
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.tracking_stats), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = margin).padding(bottom = Spacing.xxl).widthIn(max = 720.dp)) {
            StatsHeading(stringResource(Res.string.tracking_stats_works))
            TrackStatus.entries.forEach { st ->
                StatRow(trackStatusLabel(st, type ?: rows.oneType()), s.byStatus[st] ?: 0, rows.size, st.icon)
            }
            StatsHeading(stringResource(Res.string.tracking_stats_entries))
            Text(s.entries.toString(), style = MaterialTheme.typography.headlineMedium)
            StatsHeading(stringResource(Res.string.tracking_stats_mean))
            Text(s.meanScore?.let { scoreText(it.toInt().coerceAtLeast(1), scale) } ?: stringResource(Res.string.tracking_stats_none), style = MaterialTheme.typography.headlineMedium)
            if (s.scores.isNotEmpty()) {
                StatsHeading(stringResource(Res.string.tracking_stats_scores))
                val most = s.scores.values.max()
                (100 downTo 10 step 10).forEach { b -> StatRow(scale.format(b), s.scores[b] ?: 0, most) }
            }
            if (s.completedByYear.isNotEmpty()) {
                StatsHeading(stringResource(Res.string.tracking_stats_years))
                val most = s.completedByYear.values.max()
                s.completedByYear.forEach { (y, n) -> StatRow(y.toString(), n, most) }
            }
        }
    }
}

@Composable
private fun StatsHeading(text: String) =
    Text(text, Modifier.padding(top = Spacing.xl, bottom = Spacing.sm), style = MaterialTheme.typography.titleMedium)

@Composable
private fun StatRow(label: String, value: Int, max: Int, icon: ImageVector? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, null, Modifier.size(18.dp).padding(end = Spacing.xs), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(label, Modifier.width(140.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.weight(1f).height(12.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            if (max > 0 && value > 0) Box(Modifier.fillMaxWidth(value.toFloat() / max).height(12.dp).background(MaterialTheme.colorScheme.primary))
        }
        Text(value.toString(), Modifier.width(40.dp).padding(start = Spacing.sm), style = MaterialTheme.typography.labelLarge)
    }
}
