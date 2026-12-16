package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackingStats
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_label_value
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_completed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_completed_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_entries
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_lists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_mean
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_rated
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_rated_mean
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_scores
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_works
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_stats_years
import org.jetbrains.compose.resources.stringResource

/**
 * docs/library.md, #147: Statistics. Four figures as tiles, the lists as a donut beside its legend, then how scores spread and works
 * completed per year as columns, side by side and of one height when the pane is wide.
 */
@Composable
internal fun TrackingStatsPage(rows: List<TrackedWork>, type: ContentType?, scaleOf: (ContentType) -> ScoreScale, onBack: () -> Unit) {
    val s = remember(rows, type) { trackingStats(rows, type) }
    val total = s.byStatus.values.sum()
    val names = type ?: rows.oneType()
    val scale = (names ?: type)?.let(scaleOf) ?: ScoreScale.POINT_10
    val margin = LocalGridMargin.current
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.tracking_stats), onBack)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // why: the Expanded bound, not Medium: "wide" sets four tiles and the stat cards side by side, which are cramped under about 760dp
            val wide = paneSizeClass(maxWidth).atLeastExpanded
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = margin).padding(top = Spacing.sm, bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Tiles(s, total, scale, if (wide) 4 else 2)
                ListsCard(s, total, names, wide)
                val years = years(s)
                val scores: @Composable (Modifier) -> Unit = { m ->
                    StatCard(stringResource(Res.string.tracking_stats_scores), scoredLine(s, scale), m) {
                        if (s.scores.isEmpty()) {
                            Text(stringResource(Res.string.tracking_stats_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Columns((10..100 step 10).map { b -> scale.format(b) to (s.scores[b] ?: 0) })
                        }
                    }
                }
                val completed: @Composable (Modifier) -> Unit = { m ->
                    StatCard(stringResource(Res.string.tracking_stats_years), stringResource(Res.string.tracking_stats_completed_count, years.sumOf { it.second }), m) { Columns(years) }
                }
                when {
                    years.isEmpty() -> scores(Modifier)

                    // why: Intrinsic height makes the row as tall as the taller card, and both cards fill it, so they end level
                    wide -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        scores(Modifier.weight(1f).fillMaxHeight())
                        completed(Modifier.weight(1f).fillMaxHeight())
                    }

                    else -> {
                        scores(Modifier)
                        completed(Modifier)
                    }
                }
            }
        }
    }
}

/** The six lists in the first six categorical hues, each stepped for a light or a dark surface. */
@Composable
private fun statusColor(s: TrackStatus): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return Color((if (dark) darkStatusColors else lightStatusColors)[s.ordinal])
}

private val lightStatusColors = longArrayOf(0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100, 0xFFE87BA4, 0xFF008300)
private val darkStatusColors = longArrayOf(0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500, 0xFFD55181, 0xFF0CA30C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(s: TrackingStats, total: Int, scale: ScoreScale, perRow: Int) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        maxItemsInEachRow = perRow,
    ) {
        Tile(Icons.Outlined.CollectionsBookmark, total.toString(), stringResource(Res.string.tracking_stats_works), Modifier.weight(1f))
        Tile(Icons.Outlined.CheckCircle, (s.byStatus[TrackStatus.COMPLETED] ?: 0).toString(), stringResource(Res.string.tracking_completed), Modifier.weight(1f))
        Tile(Icons.Outlined.PlayCircle, s.entries.toString(), stringResource(Res.string.tracking_stats_entries), Modifier.weight(1f))
        Tile(Icons.Default.Star, s.meanScore?.let { meanScore(it, scale) } ?: "–", stringResource(Res.string.tracking_stats_mean), Modifier.weight(1f))
    }
}

@Composable
private fun Tile(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    Surface(modifier.semantics(mergeDescendants = true) {}, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ListsCard(s: TrackingStats, total: Int, type: ContentType?, wide: Boolean) = StatCard(stringResource(Res.string.tracking_stats_lists), null) {
    val legend: @Composable ColumnScope.() -> Unit = {
        TrackStatus.entries.forEach { st ->
            val n = s.byStatus[st] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(st)))
                Text(trackStatusLabel(st, type), Modifier.weight(1f).padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge)
                Text(n.toString(), style = MaterialTheme.typography.titleMedium)
                Text(percent(n, total), Modifier.width(52.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
            }
        }
    }
    val worksLabel = stringResource(Res.string.tracking_stats_works)
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxl), verticalAlignment = Alignment.CenterVertically) {
            Donut(s.byStatus, total, worksLabel, 200.dp)
            Column(Modifier.weight(1f), content = legend)
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Donut(s.byStatus, total, worksLabel, 180.dp)
            Spacer(Modifier.height(Spacing.lg))
            legend()
        }
    }
}

@Composable
private fun StatCard(title: String, subtitle: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        // why: in a row of cards made one height, the chart sits on the bottom edge of each, so their baselines line up
        Column(Modifier.fillMaxHeight().padding(Spacing.lg), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Column(Modifier.padding(top = Spacing.md), content = content)
        }
    }
}

/** The lists as a ring, a segment per list with a hairline gap between, the total inside. */
@Composable
private fun Donut(by: Map<TrackStatus, Int>, total: Int, label: String, size: Dp) {
    val colors = TrackStatus.entries.map { statusColor(it) }
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 28.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(this.size.width - stroke, this.size.height - stroke)
            val parts = TrackStatus.entries.filter { (by[it] ?: 0) > 0 }
            if (total == 0) return@Canvas drawArc(empty, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            val gap = if (parts.size > 1) 1.5f else 0f
            var start = -90f
            parts.forEach { st ->
                val sweep = 360f * (by[st] ?: 0) / total
                drawArc(colors[st.ordinal], start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, topLeft, arc, style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(total.toString(), style = MaterialTheme.typography.headlineLarge)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Columns from one baseline, the count above each and 4dp rounded tops, in one hue as one series. */
@Composable
private fun Columns(values: List<Pair<String, Int>>, height: Dp = 160.dp) {
    val most = values.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val color = MaterialTheme.colorScheme.primary
    Column {
        Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.Bottom) {
            values.forEach { (label, n) ->
                val text = stringResource(Res.string.stats_label_value, label, n.toString())
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) { contentDescription = text },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (n > 0) Text(n.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.padding(top = 2.dp).widthIn(max = 40.dp).fillMaxWidth(0.62f).fillMaxHeight(0.86f * n / most)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(color),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
            values.forEach { (label, _) ->
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Every year from the first completion to the last, empty years included, so the gaps show. */
private fun years(s: TrackingStats): List<Pair<String, Int>> = s.completedByYear.keys.let { ys ->
    if (ys.isEmpty()) emptyList() else (ys.min()..ys.max()).map { it.toString() to (s.completedByYear[it] ?: 0) }
}

private fun percent(n: Int, total: Int): String = if (total == 0) "0%" else "${100 * n / total}%"

/** The mean in the scale's own terms, with one decimal where the scale has whole steps. */
private fun meanScore(mean: Double, scale: ScoreScale): String = when (scale) {
    ScoreScale.POINT_100 -> mean.toInt().toString()
    ScoreScale.STARS_5 -> localized("%.1f", mean / 20)
    ScoreScale.FACES_3 -> scale.format(mean.toInt())
    else -> localized("%.1f", mean / 10)
}

@Composable
private fun scoredLine(s: TrackingStats, scale: ScoreScale): String {
    val rated = s.scores.values.sum()
    return s.meanScore?.let { stringResource(Res.string.tracking_stats_rated_mean, rated, meanScore(it, scale)) } ?: stringResource(Res.string.tracking_stats_rated, rated)
}
