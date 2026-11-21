package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.filled.Check
import io.gitlab.marcosfariasdev.tyba.core.library.autoloadPref
import io.gitlab.marcosfariasdev.tyba.core.library.AutoloadList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.core.library.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.core.library.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.core.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.core.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.core.library.SourceOverview
import io.gitlab.marcosfariasdev.tyba.core.library.WatchTier
import io.gitlab.marcosfariasdev.tyba.core.library.channelUpdates
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.tierCadencePref
import io.gitlab.marcosfariasdev.tyba.core.library.updateOverview
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

internal val WatchTier.title: StringResource
    get() = when (this) {
        WatchTier.FREQUENT -> Res.string.updates_tier_frequent
        WatchTier.OCCASIONAL -> Res.string.updates_tier_occasional
        WatchTier.RARE -> Res.string.updates_tier_rare
    }

private val WatchTier.hint: StringResource
    get() = when (this) {
        WatchTier.FREQUENT -> Res.string.updates_tier_frequent_hint
        WatchTier.OCCASIONAL -> Res.string.updates_tier_occasional_hint
        WatchTier.RARE -> Res.string.updates_tier_rare_hint
    }

private val CADENCES = listOf(0L, HOUR, 3 * HOUR, 6 * HOUR, 12 * HOUR, DAY, 3 * DAY, 7 * DAY)

@Composable
private fun cadenceLabel(millis: Long): String = when {
    millis == 0L -> stringResource(Res.string.updates_every_refresh)
    millis == DAY -> stringResource(Res.string.updates_at_most_daily)
    millis % DAY == 0L -> stringResource(Res.string.updates_at_most_days, (millis / DAY).toInt())
    else -> stringResource(Res.string.updates_at_most_hours, (millis / HOUR).toInt().coerceAtLeast(1))
}

internal fun count(n: Int): String = NumberFormat.getIntegerInstance().format(n)

internal fun clockTime(millis: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun dateTime(millis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

@Composable
private fun NotificationRows(library: Library) {
    val on = rememberPref(library, NewUploadsPref)
    val every = rememberPref(library, BackgroundCheckPref)
    val minimizes = rememberPref(library, CloseMinimizesPref)
    SwitchRow(stringResource(Res.string.notify_uploads), stringResource(Res.string.notify_uploads_hint), on.value, onChange = on::set)
    if (!on.value) return
    ChoiceRow(stringResource(Res.string.notify_every), null, BackgroundCheck.entries.map { it to checkLabel(it) }, every.value, onPick = every::set)
    if (LocalDesktop.current && !minimizes.value) SettingNote(stringResource(Res.string.notify_close_quits))
}

@Composable
private fun checkLabel(c: BackgroundCheck): String =
    if (c.minutes < 60) pluralStringResource(Res.plurals.notify_every_minutes, c.minutes.toInt(), c.minutes.toInt())
    else pluralStringResource(Res.plurals.notify_every_hours, (c.minutes / 60).toInt(), (c.minutes / 60).toInt())

@Composable
internal fun UpdatesSettings(library: Library, shown: SettingsSection?) {
    Section(SettingsSection.NOTIFICATIONS, shown) { NotificationRows(library) }
    Section(SettingsSection.UPDATES_SMART, shown) { SmartRows(library) }
    Section(SettingsSection.AUTOLOAD, shown) { AutoloadRows(library) }
    Section(SettingsSection.UPDATES_SOURCES, shown) { SourceRows(library) }
}

private val AutoloadList.title: StringResource
    get() = when (this) {
        AutoloadList.FEED -> Res.string.autoload_feed
        AutoloadList.COMMENTS -> Res.string.autoload_comments
        AutoloadList.SEARCH -> Res.string.autoload_search
        AutoloadList.CHANNEL -> Res.string.autoload_channel
        AutoloadList.EXPLORE -> Res.string.autoload_explore
    }

@Composable
private fun AutoloadRows(library: Library) {
    SettingNote(stringResource(Res.string.autoload_hint))
    AutoloadList.entries.forEach { list ->
        val on = rememberPref(library, autoloadPref(list))
        Box(Modifier.testTag("autoload-${list.name}")) { SwitchRow(stringResource(list.title), null, on.value) { on.set(it) } }
    }
}

@Composable
private fun SmartRows(library: Library) {
    val smart = rememberPref(library, SmartUpdatesPref)
    Box(Modifier.testTag("smart-updates")) {
        SwitchRow(stringResource(Res.string.updates_smart), stringResource(Res.string.updates_smart_hint), smart.value) { smart.set(it) }
    }
    val options = CADENCES.map { it to cadenceLabel(it) }
    WatchTier.entries.forEach { tier ->
        val cadence = rememberPref(library, tierCadencePref(tier))
        val choices = if (options.any { it.first == cadence.value }) options else options + (cadence.value to cadenceLabel(cadence.value))
        Box(Modifier.testTag("tier-cadence-${tier.name}")) {
            ChoiceRow(
                "${stringResource(tier.title)} · ${stringResource(tier.hint)}", stringResource(Res.string.updates_cadence_hint),
                choices, cadence.value, enabled = smart.value,
            ) { cadence.set(it) }
        }
    }
}

@Composable
private fun SourceRows(library: Library) {
    val overview by remember { library.updateOverview() }.collectAsState(emptyList())
    val installed by remember { library.installedExtensions() }.collectAsState(emptyList())
    if (overview.isEmpty()) SettingNote(stringResource(Res.string.updates_no_sources))
    overview.forEach { o ->
        val name = sourceLabel(o.source, installed)
        SourceCard(library, o, name)
    }
}

@Composable
private fun SourceCard(library: Library, o: SourceOverview, name: String) {
    val shell = LocalShell.current
    var channels by remember(o.source) { mutableStateOf(false) }
    val t = { tier: WatchTier -> count(o.tiers[tier] ?: 0) }
    val lines = buildList {
        add(stringResource(Res.string.updates_source_tiers, count(o.subscriptions), t(WatchTier.FREQUENT), t(WatchTier.OCCASIONAL), t(WatchTier.RARE)))
        if (o.source != RSS_SOURCE) {
            add(stringResource(Res.string.updates_calls, count(o.calls24h.calls), count(o.calls24h.refusals)))
            add(pace(o))
        }
        add(stringResource(Res.string.updates_last_full, o.stats.lastFullRefreshMillis?.let(::dateTime) ?: stringResource(Res.string.updates_never)))
        if (o.stats.lastRoundMillis != null) add(stringResource(Res.string.updates_last_round, count(o.stats.failures), count(o.stats.skippedByCadence)))
        o.stats.retryAtMillis?.let { add(stringResource(Res.string.updates_retry, clockTime(it))) }
        if (o.heavy) add(stringResource(Res.string.updates_heavy))
    }
    SettingRow(name, lines.joinToString("\n"), Modifier.testTag("source-stats-${o.source}"))
    SettingRow(stringResource(Res.string.updates_channels), stringResource(Res.string.updates_channels_hint), onClick = { channels = true })
    if (o.source != RSS_SOURCE) SettingRow(
        stringResource(Res.string.updates_rate_limit), stringResource(Res.string.updates_rate_limit_hint),
        onClick = { requestedExtensionPage.value = o.source; shell.nav.openSettings(SettingsCategory.EXTENSIONS) },
    ) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) }
    if (channels) ChannelsDialog(library, o.source, name) { channels = false }
}

@Composable
private fun pace(o: SourceOverview): String = when (val l = o.limit) {
    RateLimit.Off -> stringResource(Res.string.updates_pace_off)
    is RateLimit.Fixed -> stringResource(Res.string.updates_pace_fixed, l.perMinute)
    RateLimit.Auto -> if (o.autoGapMillis == 0L) stringResource(Res.string.updates_pace_full)
        else stringResource(Res.string.updates_pace_gap, "%.1f".format(o.autoGapMillis / 1000.0))
}

@Composable
internal fun span(millis: Long): String =
    if (millis >= DAY) stringResource(Res.string.updates_days, ((millis + DAY / 2) / DAY).toInt())
    else stringResource(Res.string.updates_hours, ((millis + HOUR / 2) / HOUR).toInt().coerceAtLeast(1))

@Composable
internal fun channelCadenceLine(c: ChannelUpdate, now: Long): String {
    val next = if (c.nextCheckAt <= now) stringResource(Res.string.updates_next_now) else stringResource(Res.string.updates_next_in, span(c.nextCheckAt - now))
    val tier = stringResource(c.watch.tier.title)
    return c.cadence?.let { stringResource(Res.string.updates_channel_cadence, tier, span(it.typicalGapMillis), next) }
        ?: stringResource(Res.string.updates_channel_no_cadence, tier, next)
}

@Composable
private fun ChannelsDialog(library: Library, source: String, name: String, onDismiss: () -> Unit) {
    val lines by produceState<List<ChannelUpdate>?>(null, source) { value = library.channelUpdates(source) }
    val now = remember { library.clock() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name, Modifier.semantics { heading() }) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp).testTag("channel-cadences")) {
                items(lines.orEmpty(), key = { it.sub.creatorId }) { c ->
                    SettingRow(c.sub.name, channelCadenceLine(c, now))
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.common_done), Icons.Default.Check, onDismiss) },
    )
}

/** Updates and notifications settings, searched from Settings. */
internal val UpdatesSearch = listOf(
    SettingEntry(SettingsSection.NOTIFICATIONS, Res.string.notify_uploads, Res.string.notify_uploads_hint),
    SettingEntry(SettingsSection.NOTIFICATIONS, Res.string.notify_every),
    SettingEntry(SettingsSection.UPDATES_SMART, Res.string.updates_smart, Res.string.updates_smart_hint),
    SettingEntry(SettingsSection.AUTOLOAD, Res.string.autoload_feed, Res.string.autoload_hint),
    SettingEntry(SettingsSection.AUTOLOAD, Res.string.autoload_comments, Res.string.autoload_hint),
    SettingEntry(SettingsSection.AUTOLOAD, Res.string.autoload_search, Res.string.autoload_hint),
    SettingEntry(SettingsSection.AUTOLOAD, Res.string.autoload_channel, Res.string.autoload_hint),
    SettingEntry(SettingsSection.AUTOLOAD, Res.string.autoload_explore, Res.string.autoload_hint),
    SettingEntry(SettingsSection.UPDATES_SOURCES, Res.string.updates_channels, Res.string.updates_channels_hint),
    SettingEntry(SettingsSection.UPDATES_SOURCES, Res.string.updates_rate_limit, Res.string.updates_rate_limit_hint),
)
