package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedInteger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_never
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_weeks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_stop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_close_quits
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_every_hours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_every_minutes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_often
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_often_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_cadence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_no_cadence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_slot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_heavy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_hours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_last_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_last_round
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_never
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_next_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_next_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_no_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_pace_fixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_pace_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_pace_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_pace_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_refresh_now_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_section_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_friday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_monday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_saturday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_sunday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_thursday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_tuesday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_wednesday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_source_tiers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_stat_calls
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_stat_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_tier_frequent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_tier_occasional
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_tier_rare
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.rememberInstalledExtensions
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.rememberInstalledIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.sourceLabel
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

internal val WatchTier.title: StringResource
    get() = when (this) {
        WatchTier.FREQUENT -> Res.string.updates_tier_frequent
        WatchTier.OCCASIONAL -> Res.string.updates_tier_occasional
        WatchTier.RARE -> Res.string.updates_tier_rare
    }

internal fun count(n: Int): String = localizedInteger(n)

internal fun clockTime(millis: Long): String = localizedTime(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).time, TextLength.SHORT)

private fun dateTime(millis: Long): String = localizedDateTime(Instant.fromEpochMilliseconds(millis), TimeZone.currentSystemDefault(), TextLength.SHORT, TextLength.SHORT)

@Composable
private fun NotificationRows(model: SettingsModel) {
    val on = rememberPref(model.prefs, NewUploadsPref)
    val minimizes = rememberPref(model.prefs, CloseMinimizesPref)
    val notifyFor = rememberPref(model.prefs, NotifyForPref)
    val frequent by remember { model.hasFrequentChannels() }.collectAsStateWithLifecycle(true)
    SwitchRow(Setting.notifyUploads, model.prefs)
    if (!on.value) return
    ChoiceRow(Setting.notifyFor, model.prefs, NotifyFor.entries.map { it to notifyForLabel(it) })
    if (notifyFor.value == NotifyFor.OFTEN && !frequent) SettingNote(stringResource(Res.string.notify_often_empty))
    ChoiceRow(Setting.notifyEvery, model.prefs, BackgroundCheck.entries.map { it to checkLabel(it) })
    if (LocalDesktop.current && !minimizes.value) SettingNote(stringResource(Res.string.notify_close_quits))
}

@Composable
private fun notifyForLabel(f: NotifyFor): String = stringResource(
    when (f) {
        NotifyFor.ALL -> Res.string.notify_for_all
        NotifyFor.OFTEN -> Res.string.notify_for_often
        NotifyFor.CHOSEN -> Res.string.notify_for_chosen
    },
)

@Composable
private fun checkLabel(c: BackgroundCheck): String = if (c.minutes < 60) {
    pluralStringResource(Res.plurals.notify_every_minutes, c.minutes.toInt(), c.minutes.toInt())
} else {
    pluralStringResource(Res.plurals.notify_every_hours, (c.minutes / 60).toInt(), (c.minutes / 60).toInt())
}

/** Library & feed › Notifications. */
@Composable
internal fun NotificationsSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.NOTIFICATIONS, shown) { NotificationRows(model) }

/** Library & feed › Smart updates, then a card for each source. */
@Composable
internal fun SmartUpdatesSection(model: SettingsModel, shown: SettingsSection?) {
    Section(SettingsSection.UPDATES_SMART, shown) { SmartRows(model) }
    if (shown == null || shown == SettingsSection.UPDATES_SMART) SourceCards(model)
}

/** Library & feed › Load more as you scroll. */
@Composable
internal fun AutoloadSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.AUTOLOAD, shown) { AutoloadRows(model) }

private val AutoloadList.setting: Setting
    get() = when (this) {
        AutoloadList.FEED -> Setting.autoloadFeed
        AutoloadList.COMMENTS -> Setting.autoloadComments
        AutoloadList.SEARCH -> Setting.autoloadSearch
        AutoloadList.CHANNEL -> Setting.autoloadChannel
        AutoloadList.EXPLORE -> Setting.autoloadExplore
    }

@Composable
private fun AutoloadRows(model: SettingsModel) {
    SettingNote(stringResource(Res.string.autoload_hint))
    AutoloadList.entries.forEach { list ->
        Box(Modifier.testTag("autoload-${list.name}")) { SwitchRow(list.setting, model.prefs) }
    }
}

@Composable
private fun SmartRows(model: SettingsModel) {
    val updates by model.updates.collectAsStateWithLifecycle()
    Box(Modifier.testTag("updates-refresh")) {
        ActionRow(
            Setting.updatesRefreshNow,
            stringResource(if (updates.running) Res.string.feed_stop else Res.string.feed_refresh),
            hint = updates.progress?.takeIf { updates.running && it.total > 0 }?.let { stringResource(Res.string.feed_progress, it.done, it.total) }
                ?: stringResource(Res.string.updates_refresh_now_hint),
        ) { if (updates.running) model.stopRefresh() else model.refreshLater() }
    }
    Box(Modifier.testTag("smart-updates")) {
        SwitchRow(Setting.updatesSmart, model.prefs)
    }
    ChoiceRow(Setting.cacheReusePages, model.prefs, ReusePages.entries.map { it to reuseLabel(it.minutes) })
    ChoiceRow(Setting.cacheReuseHeaders, model.prefs, ReuseHeaders.entries.map { it to reuseLabel(it.minutes) })
}

@Composable
private fun reuseLabel(minutes: Long): String = when {
    minutes == 0L -> stringResource(Res.string.cache_reuse_never)
    minutes < 60 -> pluralStringResource(Res.plurals.notify_every_minutes, minutes.toInt(), minutes.toInt())
    minutes < DAY_MINUTES -> pluralStringResource(Res.plurals.notify_every_hours, (minutes / 60).toInt(), (minutes / 60).toInt())
    minutes < WEEK_MINUTES -> pluralStringResource(Res.plurals.cache_reuse_days, (minutes / DAY_MINUTES).toInt(), (minutes / DAY_MINUTES).toInt())
    else -> pluralStringResource(Res.plurals.cache_reuse_weeks, (minutes / WEEK_MINUTES).toInt(), (minutes / WEEK_MINUTES).toInt())
}

private const val DAY_MINUTES = 24 * 60L
private const val WEEK_MINUTES = 7 * DAY_MINUTES

@Composable
private fun SourceCards(model: SettingsModel) {
    val overview by remember { model.updateOverview() }.collectAsStateWithLifecycle(emptyList())
    val installed = rememberInstalledExtensions(model).orEmpty()
    val icons = rememberInstalledIcons(model)
    // why: the cards are the Sources subheading of Smart updates, each its own segmented group like Material's grouped lists
    SectionHeader(stringResource(Res.string.updates_section_sources), GroupInset + Spacing.gutter)
    if (overview.isEmpty()) SettingsGroup { SettingNote(stringResource(Res.string.updates_no_sources)) }
    overview.forEach { o ->
        SettingsGroup { SourceCard(model, o, sourceLabel(o.source, installed), icons[o.source]) }
    }
}

@Composable
@ReadOnlyComposable
private fun tierColor(tier: WatchTier): Color = when (tier) {
    WatchTier.FREQUENT -> MaterialTheme.colorScheme.primary
    WatchTier.OCCASIONAL -> MaterialTheme.colorScheme.tertiary
    WatchTier.RARE -> MaterialTheme.colorScheme.outline
}

@Composable
private fun SourceCard(model: SettingsModel, o: SourceOverview, name: String, icon: ByteArray?) {
    val shell = LocalShell.current
    var channels by remember(o.source) { mutableStateOf(false) }
    Column(
        Modifier.groupTile().testTag("source-stats-${o.source}").padding(horizontal = Spacing.gutter, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            ExtensionIcon(name, icon, 40.dp)
            Column {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (o.source != RSS_SOURCE) Text(pace(o), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TierBar(o)
        StatLines(o)
    }
    SettingRow(Setting.updatesChannels, onClick = { channels = true }) { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (o.source != RSS_SOURCE) {
        SettingRow(
            Setting.updatesRateLimit,
            onClick = {
                requestedExtensionPage.value = o.source
                shell.nav.openSettings(SettingsCategory.SOURCES)
            },
        ) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) }
    }
    if (channels) ChannelsList(model, o.source, name) { channels = false }
}

/** How many of the source's channels are watched frequently, occasionally and rarely: a stacked bar and its legend. */
@Composable
private fun TierBar(o: SourceOverview) {
    val tiers = WatchTier.entries.map { it to (o.tiers[it] ?: 0) }
    val total = tiers.sumOf { it.second }
    val description = stringResource(Res.string.updates_source_tiers, count(o.subscriptions), count(tiers[0].second), count(tiers[1].second), count(tiers[2].second))
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (total > 0) tiers.filter { it.second > 0 }.forEach { (tier, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(tierColor(tier))) }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            tiers.forEach { (tier, n) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(tierColor(tier)))
                    Text("${count(n)} ${stringResource(tier.title)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatLines(o: SourceOverview) {
    val error = MaterialTheme.colorScheme.error
    val sep = " · "
    val line1 = buildAnnotatedString {
        if (o.source != RSS_SOURCE) {
            append(stringResource(Res.string.updates_stat_calls, count(o.calls24h.calls)))
            append(sep)
            val refused = stringResource(Res.string.updates_stat_refused, count(o.calls24h.refusals))
            if (o.calls24h.refusals > 0) withStyle(SpanStyle(color = error)) { append(refused) } else append(refused)
        }
    }
    val rest = buildList {
        add(stringResource(Res.string.updates_last_full, o.stats.lastFullRefreshMillis?.let(::dateTime) ?: stringResource(Res.string.updates_never)))
        if (o.stats.lastRoundMillis != null && (o.stats.failures > 0 || o.stats.skippedByCadence > 0)) add(stringResource(Res.string.updates_last_round, count(o.stats.failures), count(o.stats.skippedByCadence)))
        o.stats.retryAtMillis?.let { add(stringResource(Res.string.updates_retry, clockTime(it))) }
        if (o.heavy) add(stringResource(Res.string.updates_heavy))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (line1.isNotEmpty()) Text(line1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(rest.joinToString(sep), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun pace(o: SourceOverview): String = when (val l = o.limit) {
    RateLimit.Off -> stringResource(Res.string.updates_pace_off)

    is RateLimit.Fixed -> stringResource(Res.string.updates_pace_fixed, l.perMinute)

    RateLimit.Auto -> if (o.autoGapMillis == 0L) {
        stringResource(Res.string.updates_pace_full)
    } else {
        stringResource(Res.string.updates_pace_gap, "%.1f".format(Locale.current.platformLocale, o.autoGapMillis / 1000.0))
    }
}

@Composable
internal fun span(millis: Long): String = if (millis >= DAY) {
    stringResource(Res.string.updates_days, ((millis + DAY / 2) / DAY).toInt())
} else {
    stringResource(Res.string.updates_hours, ((millis + HOUR / 2) / HOUR).toInt().coerceAtLeast(1))
}

@Composable
private fun slotDay(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> Res.string.updates_slot_monday
        DayOfWeek.TUESDAY -> Res.string.updates_slot_tuesday
        DayOfWeek.WEDNESDAY -> Res.string.updates_slot_wednesday
        DayOfWeek.THURSDAY -> Res.string.updates_slot_thursday
        DayOfWeek.FRIDAY -> Res.string.updates_slot_friday
        DayOfWeek.SATURDAY -> Res.string.updates_slot_saturday
        DayOfWeek.SUNDAY -> Res.string.updates_slot_sunday
    },
)

private fun slotTime(minuteOfDay: Int): String = localizedTime(LocalTime(minuteOfDay / 60, minuteOfDay % 60), TextLength.SHORT)

@Composable
internal fun channelCadenceLine(c: ChannelUpdate, now: Long): String {
    val next = if (c.nextCheckAt <= now) stringResource(Res.string.updates_next_now) else stringResource(Res.string.updates_next_in, span(c.nextCheckAt - now))
    val tier = stringResource(c.watch.tier.title)
    c.slot?.let { return stringResource(Res.string.updates_channel_slot, tier, slotDay(it.day), slotTime(it.minuteOfDay), next) }
    return c.cadence?.let { stringResource(Res.string.updates_channel_cadence, tier, span(it.typicalGapMillis), next) }
        ?: stringResource(Res.string.updates_channel_no_cadence, tier, next)
}

@Composable
private fun ChannelsList(model: SettingsModel, source: String, name: String, onDismiss: () -> Unit) {
    val lines by produceState<List<ChannelUpdate>?>(null, source) { value = model.channelUpdates(source) }
    val now = remember { model.now() }
    val body: @Composable () -> Unit = {
        LazyColumn(Modifier.testTag("channel-cadences")) {
            items(lines.orEmpty(), key = { it.sub.creatorId }) { c ->
                ListItem(
                    { Text(c.sub.name) },
                    supportingContent = { Text(channelCadenceLine(c, now)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
    AdaptiveDialog(name, onDismiss, confirmButton = { ConfirmButton(stringResource(Res.string.common_done), Icons.Default.Check, onDismiss) }, tag = "channel-cadences-dialog") { body() }
}
