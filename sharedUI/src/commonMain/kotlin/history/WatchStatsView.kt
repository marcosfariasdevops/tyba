package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.BucketLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.ChannelStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.WatchStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.statsReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthYear
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortDayName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortMonthName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_average_line
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_busiest_day
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_channel_line
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_daily_average
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_items_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_label_value
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_no_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_over_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_per_day
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_per_month
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_period_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_period_month
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_period_week
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_period_year
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.stats_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_today
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

internal val StatsPeriod.label: StringResource
    get() = when (this) {
        StatsPeriod.WEEK -> Res.string.stats_period_week
        StatsPeriod.MONTH -> Res.string.stats_period_month
        StatsPeriod.YEAR -> Res.string.stats_period_year
        StatsPeriod.ALL -> Res.string.stats_period_all
    }

// why: fixed hues, not theme roles, so five channels stay apart
private val darkChannelColors = listOf(Color(0xFFB9ADFF), Color(0xFFFFB1C8), Color(0xFF7FD1AE), Color(0xFFF2B872), Color(0xFF8CC8F0))

// why: the same hues, darker, to keep contrast on a light surface
private val lightChannelColors = listOf(Color(0xFF5847C2), Color(0xFFB0396B), Color(0xFF1F8A63), Color(0xFFA8620E), Color(0xFF2F6FA3))

@Composable
@ReadOnlyComposable
private fun channelColors(): List<Color> = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) darkChannelColors else lightChannelColors

@Composable
private fun channelColor(index: Int): Color = channelColors().getOrElse(index) { MaterialTheme.colorScheme.outlineVariant }

private data class Slice(val name: String?, val millis: Long, val percent: Int, val color: Color, val other: Boolean, val blurred: Boolean)

private data class Bar(val label: String, val description: String, val millis: Long)

/** History's Stats page over [stats] of [period]; blank while [stats] is null, before the first query answers, so it never flashes "nothing watched". */
@Composable
internal fun WatchStatsView(stats: WatchStats?, period: StatsPeriod) {
    val zone = remember { systemTimeZone() }
    val current = stats ?: return
    if (current.watchedMillis == 0L) {
        EmptyState(Icons.Default.QueryStats, stringResource(Res.string.stats_empty))
        return
    }
    val report = remember(current) { statsReport(current, period, Clock.System.todayIn(zone)) }
    val shell = LocalShell.current

    // why: a media link's row opens the media link's page, any other the channel's; items without a channel have nowhere to go
    fun open(c: ChannelStats): (() -> Unit)? {
        val linked = c.mediaLinkId
        val channel = c.creatorId
        return when {
            linked != null -> {
                { shell.nav.openMediaLink(MediaLinkRoute(linked, c.name)) }
            }

            channel != null -> {
                { shell.nav.openChannel(ChannelRoute(c.source, channel, c.name)) }
            }

            else -> null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = paneSizeClass(maxWidth).atLeastExpanded
        val top = current.channels.first().watchedMillis
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = if (wide) Spacing.xl else Spacing.gutter, vertical = Spacing.sm)) {
            item("tiles") { Tiles(current, period, report, wide) }
            if (wide) {
                item("overview") {
                    Row(Modifier.padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.xxl)) {
                        Box(Modifier.weight(1f)) { Breakdown(current, period, report, wide = true) }
                        Column(Modifier.weight(1.5f)) { Timeline(report, wide = true) }
                    }
                }
            } else {
                item("breakdown") { Box(Modifier.padding(top = Spacing.lg)) { Breakdown(current, period, report, wide = false) } }
                item("timeline") { Timeline(report, wide = false) }
            }
            item("channels") { Heading(stringResource(Res.string.stats_channels)) }
            if (wide) {
                // why: two channels per row so the list uses the width without stretching each bar across the whole window
                val rows = current.channels.withIndex().chunked(2)
                items(rows, key = { r -> r.first().value.key }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxl)) {
                        row.forEach { (i, c) -> Box(Modifier.weight(1f)) { ChannelRow(c, channelColor(i), report.channelPercents[i], top, open(c)) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(current.channels.withIndex().toList(), key = { (_, c) -> c.key }) { (i, c) ->
                    ChannelRow(c, channelColor(i), report.channelPercents[i], top, open(c))
                }
            }
            item("note") {
                Text(
                    stringResource(Res.string.stats_note),
                    Modifier.padding(vertical = Spacing.lg).widthIn(max = Sizes.textMax),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Tiles(s: WatchStats, period: StatsPeriod, report: StatsReport, wide: Boolean) {
    val average = report.averageMillis
    val spanDays = report.spanDays
    val busiest = s.days.maxByOrNull { it.second }
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> Tile(stringResource(Res.string.stats_watched), watchTime(s.watchedMillis), stringResource(period.label), m) },
        { m -> Tile(stringResource(Res.string.stats_daily_average), watchTime(average), pluralStringResource(Res.plurals.stats_over_days, spanDays.toInt(), spanDays.toInt()), m) },
        { m -> Tile(stringResource(Res.string.stats_busiest_day), busiest?.let { watchTime(it.second) } ?: "–", busiest?.first?.let { localizedDate(it, TextLength.MEDIUM) } ?: "", m) },
        { m -> Tile(stringResource(Res.string.stats_items_channels), "${s.items} · ${s.channels.size}", "", m) },
    )
    val gap = Arrangement.spacedBy(Spacing.md)
    if (wide) {
        Row(horizontalArrangement = gap) { tiles.forEach { it(Modifier.weight(1f)) } }
    } else {
        Column(verticalArrangement = gap) {
            tiles.chunked(2).forEach { pair -> Row(horizontalArrangement = gap) { pair.forEach { it(Modifier.weight(1f)) } } }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.lg).semantics(mergeDescendants = true) {}) {
            Muted(label)
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // why: an empty line keeps every tile the same height
            Muted(sub.ifEmpty { " " })
        }
    }
}

/** The donut of channel shares with the total in its hole, and its key. */
@Composable
private fun Breakdown(s: WatchStats, period: StatsPeriod, report: StatsReport, wide: Boolean) {
    val colors = channelColors()
    val other = MaterialTheme.colorScheme.outlineVariant
    val slices = remember(report, colors) {
        report.slices.mapIndexed { i, x -> Slice(x.channel?.name, x.watchedMillis, x.percent, if (x.isOther) other else colors[i], x.isOther, x.channel?.blurred == true) }
    }
    val otherLabel = stringResource(Res.string.stats_other)
    val noChannel = stringResource(Res.string.stats_no_channel)
    fun Slice.label() = if (this.other) otherLabel else name ?: noChannel
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val total = watchTime(s.watchedMillis)
        Donut(slices, if (wide) 260.dp else 220.dp, if (wide) 26.dp else 22.dp, Modifier.clearAndSetSemantics { contentDescription = total }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(total, style = MaterialTheme.typography.headlineMedium)
                Muted(stringResource(period.label))
            }
        }
        Column(Modifier.padding(top = Spacing.lg).widthIn(max = 360.dp)) {
            slices.forEach { x ->
                Row(Modifier.padding(vertical = 3.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(x.color, CircleShape))
                    ChannelName(x.label(), x.blurred && x.name != null, Modifier.weight(1f).padding(start = Spacing.sm), MaterialTheme.typography.bodyMedium)
                    Muted("${x.percent}%")
                }
            }
        }
    }
}

@Composable
private fun Donut(slices: List<Slice>, size: Dp, stroke: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val topLeft = Offset(w / 2, w / 2)
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(w))
            val total = slices.sumOf { it.millis }.toFloat().coerceAtLeast(1f)
            val gap = if (slices.size > 1) 2f else 0f
            var start = -90f
            slices.forEach { sl ->
                val sweep = sl.millis / total * 360f
                drawArc(sl.color, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, topLeft, arc, style = Stroke(w))
                start += sweep
            }
        }
        content()
    }
}

/** Bars per day up to a month, per month beyond; the dashed line is the daily average where bars are days. */
@Composable
private fun Timeline(report: StatsReport, wide: Boolean) {
    val daily = report.daily
    val average = report.averageMillis
    val todayLabel = stringResource(CoreRes.string.history_today)
    val bars = remember(report) {
        report.buckets.map { b ->
            val label = when (b.label) {
                BucketLabel.WEEKDAY -> shortDayName(b.start.dayOfWeek)
                BucketLabel.DAY_OF_MONTH -> b.start.day.toString()
                BucketLabel.MONTH -> shortMonthName(b.start.month)
                BucketLabel.TODAY -> todayLabel
                BucketLabel.NONE -> ""
            }
            Bar(label, if (daily) localizedDate(b.start, TextLength.MEDIUM) else localizedMonthYear(b.start), b.watchedMillis)
        }
    }
    Heading(stringResource(if (daily) Res.string.stats_per_day else Res.string.stats_per_month))
    val max = (bars.maxOf { it.millis }.coerceAtLeast(if (daily) average else 0)).coerceAtLeast(1)
    val spacing = Arrangement.spacedBy(if (bars.size > 12) 3.dp else Spacing.sm)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val filled = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().height(if (wide) 200.dp else 140.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = spacing, verticalAlignment = Alignment.Bottom) {
            bars.forEach { b ->
                val text = stringResource(Res.string.stats_label_value, b.description, watchTime(b.millis))
                Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = text }, contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((b.millis.toFloat() / max).coerceAtLeast(0.02f))
                            .background(if (b.millis > 0) filled else empty, MaterialTheme.shapes.extraSmall.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)),
                    )
                }
            }
        }
        if (daily && average > 0) {
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * (1 - average.toFloat() / max)
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = spacing) {
        bars.forEachIndexed { i, b ->
            val last = i == bars.lastIndex
            Text(
                b.label,
                Modifier.weight(if (report.buckets[i].label == BucketLabel.TODAY) 3f else 1f),
                textAlign = if (report.buckets[i].label == BucketLabel.TODAY) TextAlign.End else TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (last) FontWeight.Bold else null,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (daily) Muted(stringResource(Res.string.stats_average_line), Modifier.padding(top = Spacing.xs))
}

/** A channel's name, or with [blurred] its dots, which a screen reader hears as a blurred card. */
@Composable
private fun ChannelName(name: String, blurred: Boolean, modifier: Modifier, style: TextStyle) {
    val label = stringResource(CoreRes.string.sfw_blurred)
    val spoken = if (blurred) Modifier.clearAndSetSemantics { contentDescription = label } else Modifier
    Text(if (blurred) name.masked() else name, modifier.then(spoken).sfwBlur(blurred), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun ChannelRow(c: ChannelStats, color: Color, percent: Int, top: Long, onClick: (() -> Unit)?) {
    val click = if (onClick == null) {
        Modifier
    } else {
        Modifier.clip(MaterialTheme.shapes.small).clickable(
            onClickLabel = stringResource(if (c.mediaLinkId != null) CoreRes.string.media_link_open else CoreRes.string.channel_open),
            role = Role.Button,
            onClick = onClick,
        )
    }
    Row(Modifier.fillMaxWidth().then(click).padding(vertical = Spacing.sm).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelName(c.name ?: stringResource(Res.string.stats_no_channel), c.blurred && c.name != null, Modifier.weight(1f), MaterialTheme.typography.bodyLarge)
                Text(watchTime(c.watchedMillis), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)) {
                    Box(Modifier.fillMaxWidth(c.watchedMillis.toFloat() / top).fillMaxHeight().background(color, CircleShape))
                }
                Muted(
                    pluralStringResource(Res.plurals.stats_channel_line, c.items, "$percent%", c.items),
                    Modifier.padding(start = Spacing.md),
                )
            }
        }
    }
}
