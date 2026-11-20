package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.ChannelStats
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.core.library.WatchStats
import io.gitlab.marcosfariasdev.tyba.core.library.watchStats
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val StatsPeriod.label: StringResource
    get() = when (this) {
        StatsPeriod.WEEK -> Res.string.stats_period_week
        StatsPeriod.MONTH -> Res.string.stats_period_month
        StatsPeriod.YEAR -> Res.string.stats_period_year
        StatsPeriod.ALL -> Res.string.stats_period_all
    }

@Composable
internal fun watchTime(millis: Long): String {
    val minutes = millis / 60_000
    return if (minutes < 60) stringResource(Res.string.stats_min, minutes.toInt())
    else stringResource(Res.string.stats_hm, (minutes / 60).toInt(), (minutes % 60).toInt())
}

@Composable
internal fun WatchStatsView(library: Library, period: StatsPeriod) {
    val zone = remember { ZoneId.systemDefault() }
    // why: null until the first query answers, so the first frame is blank and not "nothing watched"
    val stats by remember(period) { library.watchStats(period, zone) }.collectAsState(null)
    val current = stats ?: return
    if (current.watchedMillis == 0L) {
        EmptyState(Icons.Default.QueryStats, stringResource(Res.string.stats_empty))
        return
    }
    val top = current.channels.first().watchedMillis
    LazyColumn(Modifier.fillMaxSize()) {
        item("summary") { Summary(current) }
        period.days?.let { days ->
            item("days") { DailyBars(current, days.toInt(), LocalDate.now(zone)) }
        }
        item("channels") { Heading(stringResource(Res.string.stats_channels)) }
        items(current.channels, key = { "${it.source}/${it.creatorId}" }) { ChannelRow(it, top) }
        item("note") {
            Text(
                stringResource(Res.string.stats_note), Modifier.padding(Spacing.gutter).widthIn(max = Sizes.textMax),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, Modifier.padding(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.lg, bottom = Spacing.xs), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Summary(s: WatchStats) {
    Row(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.textMax).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Figure(stringResource(Res.string.stats_watched), watchTime(s.watchedMillis), Modifier.weight(1.4f))
        Figure(stringResource(Res.string.stats_items), s.items.toString(), Modifier.weight(1f))
        Figure(stringResource(Res.string.stats_channels), s.channels.size.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DailyBars(s: WatchStats, count: Int, today: LocalDate) {
    val byDay = remember(s) { s.days.toMap() }
    val days = (count - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val max = days.maxOf { byDay[it] ?: 0 }.coerceAtLeast(1)
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    Heading(stringResource(Res.string.stats_per_day))
    Row(
        Modifier.padding(horizontal = Spacing.gutter).widthIn(max = Sizes.textMax).fillMaxWidth().height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(if (count > 7) 2.dp else Spacing.sm),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEach { day ->
            val millis = byDay[day] ?: 0
            val text = "${day.format(format)}: ${watchTime(millis)}"
            Box(Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = text }, contentAlignment = Alignment.BottomCenter) {
                val color = if (millis > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight((millis.toFloat() / max).coerceAtLeast(0.03f))
                        .background(color, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                )
            }
        }
    }
    Row(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.xs).widthIn(max = Sizes.textMax).fillMaxWidth()) {
        val style = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(days.first().format(format), Modifier.weight(1f), style = style, color = color)
        Text(stringResource(Res.string.history_today), style = style, color = color)
    }
}

@Composable
private fun ChannelRow(c: ChannelStats, top: Long) {
    Column(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.textMax).fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.name ?: stringResource(Res.string.stats_no_channel), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pluralStringResource(Res.plurals.stats_channel_line, c.items, watchTime(c.watchedMillis), c.items), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.padding(top = Spacing.xs).fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(2.dp))) {
            Box(Modifier.fillMaxWidth(c.watchedMillis.toFloat() / top).fillMaxHeight().background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
        }
    }
}
