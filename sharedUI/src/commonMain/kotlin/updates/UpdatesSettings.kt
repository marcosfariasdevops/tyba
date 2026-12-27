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
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HoldLanding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.drawn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberInstalledExtensions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberInstalledIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundLimit
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.requestedExtensionPage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_never
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_weeks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_stop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_close_quits
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_desktop_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_desktop_tray
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_every_hours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_every_minutes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_chosen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_often
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ios_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_often_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refresh_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_allowed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_delayed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_stopped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_ios_decides
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_ios_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_cadence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_no_cadence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channel_slot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_heavy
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_refresh_now_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_retry
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

internal val WatchTier.title: StringResource
    get() = when (this) {
        WatchTier.FREQUENT -> Res.string.updates_tier_frequent
        WatchTier.OCCASIONAL -> Res.string.updates_tier_occasional
        WatchTier.RARE -> Res.string.updates_tier_rare
    }

private fun dateTime(millis: Long): String = localizedDateTime(Instant.fromEpochMilliseconds(millis), systemTimeZone(), TextLength.SHORT, TextLength.SHORT)

@Composable
private fun NotificationRows(model: SettingsModel) {
    val shell = LocalShell.current
    val on = rememberPref(model.prefs, NewUploadsPref)
    val refreshes = rememberPref(model.prefs, BackgroundRefreshPref)
    val notifyFor = rememberPref(model.prefs, NotifyForPref)
    val frequent by remember { model.hasFrequentChannels() }.collectAsStateWithLifecycle(true)
    SwitchRow(Setting.notifyUploads, model.prefs)
    LocalBackgroundReach.current?.let { SystemNotificationsRow(it) }
    if (on.value) {
        LocalSystemChecks.current?.let { NotificationsBlockedNote(it) }
        if (LocalDesktop.current) DesktopNotificationsNote()
        if (!refreshes.value) SettingNote(stringResource(Res.string.notify_refresh_off))
        ChoiceRow(Setting.notifyFor, model.prefs, NotifyFor.entries.map { it to notifyForLabel(it) })
        if (notifyFor.value == NotifyFor.OFTEN && !frequent) SettingNote(stringResource(Res.string.notify_often_empty))
    }
    SettingRow(Setting.notifyFollows, onClick = shell.nav::openSubscriptions) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) }
}

/** A [note] about what iOS does not allow, and the way to the settings where the user does. */
@Composable
private fun SystemNote(checks: SystemChecks, note: StringResource) {
    SettingNote(stringResource(note))
    TextButton(checks::openSettings, Modifier.testTag("system-checks-open")) { Text(stringResource(Res.string.notify_system_open)) }
}

@Composable
private fun NotificationsBlockedNote(checks: SystemChecks) {
    val allowed by checks.notificationsAllowed.collectAsStateWithLifecycle()
    if (!allowed) SystemNote(checks, Res.string.notify_ios_blocked)
}

@Composable
private fun SystemRefreshNote(checks: SystemChecks) {
    val refresh by checks.refresh.collectAsStateWithLifecycle()
    when (refresh) {
        SystemRefresh.ALLOWED -> SettingNote(stringResource(Res.string.refresh_ios_decides))
        SystemRefresh.OFF -> SystemNote(checks, Res.string.refresh_ios_off)
        SystemRefresh.UNAVAILABLE -> SettingNote(stringResource(Res.string.refresh_ios_off))
    }
}

/** Whether Android shows the notifications, and the way to its settings while it blocks them. */
@Composable
private fun SystemNotificationsRow(reach: BackgroundReach) {
    val allowed by reach.notificationsAllowed.collectAsStateWithLifecycle()
    SettingRow(Setting.notifySystem, stringResource(if (allowed) Res.string.notify_system_allowed else Res.string.notify_system_blocked)) {
        if (!allowed) TextButton(reach::openNotificationSettings, Modifier.testTag("notify-system-open")) { Text(stringResource(Res.string.notify_system_open)) }
    }
}

@Composable
private fun DesktopNotificationsNote() = when (LocalDesktopNotifications.current) {
    DesktopNotifications.SERVICE -> Unit
    DesktopNotifications.TRAY -> SettingNote(stringResource(Res.string.notify_desktop_tray))
    DesktopNotifications.NONE -> SettingNote(stringResource(Res.string.notify_desktop_none))
}

/** The checks that run on their own, and what the system does to them. */
@Composable
private fun BackgroundRefreshRows(model: SettingsModel) {
    val on = rememberPref(model.prefs, BackgroundRefreshPref).value
    val minimizes = rememberPref(model.prefs, CloseMinimizesPref).value
    SwitchRow(Setting.notifyBackgroundRefresh, model.prefs)
    ChoiceRow(Setting.notifyEvery, model.prefs, BackgroundCheck.entries.map { it to checkLabel(it) }, enabled = on)
    if (on) {
        LocalBackgroundReach.current?.let { BatteryRow(it) }
        LocalSystemChecks.current?.let { SystemRefreshNote(it) }
        if (LocalDesktop.current && !minimizes) SettingNote(stringResource(Res.string.notify_close_quits))
    }
}

/** What Android's battery settings do to the checks; the system asks about a delay in a dialog, and lifts a restriction only on the app's page. */
@Composable
private fun BatteryRow(reach: BackgroundReach) {
    val limit by reach.backgroundLimit.collectAsStateWithLifecycle()
    val status = when (limit) {
        BackgroundLimit.NONE -> Res.string.refresh_battery_none
        BackgroundLimit.DELAYED -> Res.string.refresh_battery_delayed
        BackgroundLimit.STOPPED -> Res.string.refresh_battery_stopped
    }
    SettingRow(Setting.refreshBattery, stringResource(status)) {
        when (limit) {
            BackgroundLimit.NONE -> Unit
            BackgroundLimit.DELAYED -> TextButton(reach::requestBatteryExemption, Modifier.testTag("refresh-battery-fix")) { Text(stringResource(Res.string.devices_battery_ask)) }
            BackgroundLimit.STOPPED -> TextButton(reach::openAppSettings, Modifier.testTag("refresh-battery-fix")) { Text(stringResource(Res.string.notify_system_open)) }
        }
    }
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

/** Notifications & refresh › Notifications. */
@Composable
internal fun NotificationsSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.NOTIFICATIONS, shown) { NotificationRows(model) }

/** Notifications & refresh › Refresh: now, in the background and smart updates, then a card for each source. */
@Composable
internal fun SmartUpdatesSection(model: SettingsModel, shown: SettingsSection?) {
    Section(SettingsSection.UPDATES_SMART, shown) { SmartRows(model) }
    if (shown == null || shown == SettingsSection.UPDATES_SMART) SourceCards(model)
}

/** Notifications & refresh › Load more as you scroll. */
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
    SettingNote(stringResource(CoreRes.string.autoload_hint))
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
                ?: stringResource(CoreRes.string.updates_refresh_now_hint),
        ) { if (updates.running) model.stopRefresh() else model.refreshLater() }
    }
    BackgroundRefreshRows(model)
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
    val overview by remember { model.updateOverview() }.collectAsStateWithLifecycle(null)
    HoldLanding(overview == null)
    val installed = rememberInstalledExtensions(model).orEmpty()
    val icons = rememberInstalledIcons(model)
    // why: the cards are the Sources subheading of Refresh, each its own segmented group like Material's grouped lists
    SectionHeader(stringResource(Res.string.updates_section_sources), GroupInset)
    if (overview?.isEmpty() == true) SettingsGroup { SettingNote(stringResource(Res.string.updates_no_sources)) }
    overview?.forEach { o ->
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
        Modifier.groupTile().testTag("source-stats-${o.source}").padding(horizontal = TileInset, vertical = Spacing.md),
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
    SettingRow(Setting.updatesChannels, onClick = { channels = true }) { OpensIcon() }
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
        o.stats.retryAtMillis?.let { add(stringResource(CoreRes.string.updates_retry, clockTime(it))) }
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
        stringResource(Res.string.updates_pace_gap, localized("%.1f", o.autoGapMillis / 1000.0))
    }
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
internal fun ChannelsList(model: SettingsModel, source: String, name: String, onDismiss: () -> Unit) {
    val lines by produceState<List<ChannelUpdate>?>(null, source) { value = model.channelUpdates(source) }
    val now = remember { model.now() }
    val gate = LocalContentGate.current
    val shown = remember(lines, gate) { lines.orEmpty().filter { gate.visibility(it.sub) != ContentVisibility.HIDE } }
    val leftOut = lines.orEmpty().size - shown.size
    val body: @Composable () -> Unit = {
        LazyColumn(Modifier.testTag("channel-cadences")) {
            items(shown, key = { it.sub.creatorId }) { c ->
                ListItem(
                    { Text(gate.drawn(c.sub).name) },
                    supportingContent = { Text(channelCadenceLine(c, now)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            if (leftOut > 0) item(key = "left-out") { LeftOutNote(leftOut, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) }
        }
    }
    AdaptiveDialog(name, onDismiss, confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_done), Icons.Default.Check, onDismiss) }, tag = "channel-cadences-dialog") { body() }
}
