package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WatchTier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.AddressCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.HealthState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.HourCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.hosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.paths
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDateTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_address_none_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_address_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_address_typical
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_addresses_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_answer_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_attention
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_failing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_limited
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_limited_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_limited_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_not_answering
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_not_answering_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_sign_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_sign_in_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_slow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_slow_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_verify
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_banner_verify_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_extension_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_failing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_follows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_hours_from
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_hours_to
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_last_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_limited
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_failing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_failing_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_limited
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_not_answering
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_sign_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_slow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_line_verify
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_next_try
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_not_answering
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_not_needed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_pace
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_pace_fixed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_pace_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_pace_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_pace_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_paths_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_refused_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_requests
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_requests_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_seconds
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_sign_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_skipped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_slow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_slow_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_subtitle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_thumbnails
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_thumbnails_lower
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_thumbnails_set
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_try_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_verify
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_video_limit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_video_limit_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_video_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_working
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_working_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_never
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.ChannelsList
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.health_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_browser_error
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_sign_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_verify
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** From this width the cards of one extension stand in two columns. */
private val TwoColumns = 600.dp

/**
 * Settings › Sources & extensions › Extension health: every extension under how it is doing, and one extension's requests, speed and refresh.
 * [onVerify] runs the browser check or sign-in of a source, true once it was passed; [onSettings] opens an extension's own page.
 */
@Composable
internal fun ExtensionHealthPage(
    health: List<ExtensionHealth>?,
    openId: String,
    actions: HealthActions,
    installed: List<InstalledExtension>,
    onVerify: suspend (String, String?, ChallengeKind?) -> Boolean,
    onSettings: (String) -> Unit,
    onBack: () -> Unit,
) {
    val open = health?.firstOrNull { it.source == openId }
    var verifying by remember { mutableStateOf<ExtensionHealth?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val verify = { h: ExtensionHealth ->
        failed = null
        verifying = h
    }
    VerifyEffect(verifying, onVerify) { source, passed ->
        when (passed) {
            true -> actions.verified(source)

            // why: the banner on its page says the browser did not open
            null -> {
                failed = source
                actions.open(source)
            }

            false -> Unit
        }
        verifying = null
    }
    if (open == null) {
        SubPage(stringResource(CoreRes.string.health_title), onBack) {
            if (health == null) {
                LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter))
            } else {
                HealthList(health, installed, verify, actions::open)
            }
        }
    } else {
        val name = sourceLabel(open.source, installed)
        SubPage(name, { actions.open(null) }) {
            HealthDetail(actions, open, name, installed.any { it.id == open.source }, failed == open.source, { verify(open) }, { onSettings(open.source) })
        }
    }
}

/** What the source asks the person to do in a browser; null for the states that ask nothing. */
private val HealthState.challenge: ChallengeKind?
    get() = when (this) {
        HealthState.VERIFY -> ChallengeKind.VERIFY
        HealthState.SIGN_IN -> ChallengeKind.SIGN_IN
        else -> null
    }

/** Opens the browser for [asked]; [onDone] gets whether the person finished it, null when it did not open. */
@Composable
private fun VerifyEffect(asked: ExtensionHealth?, onVerify: suspend (String, String?, ChallengeKind?) -> Boolean, onDone: (String, Boolean?) -> Unit) {
    if (asked == null) return
    val verify by rememberUpdatedState(onVerify)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(asked.source) {
        done(asked.source, runCatchingExceptions { verify(asked.source, asked.challengeUrl, asked.state.challenge) }.getOrNull())
    }
}

@Composable
private fun HealthList(list: List<ExtensionHealth>, installed: List<InstalledExtension>, onVerify: (ExtensionHealth) -> Unit, onOpen: (String) -> Unit) {
    if (list.isEmpty()) {
        SettingsGroup { SettingNote(stringResource(Res.string.health_empty)) }
        return
    }
    SettingNote(stringResource(Res.string.health_subtitle))
    // why: the list comes in the order of the groups, so its first rows are the page's first rows
    val shown = list.take(rowsByFrame(list.size))
    HealthGroup(Res.string.health_attention, shown.filter { it.state.needsAttention }, installed, onVerify, onOpen)
    HealthGroup(Res.string.health_slow_group, shown.filter { it.state == HealthState.SLOW }, installed, onVerify, onOpen)
    HealthGroup(Res.string.health_working_group, shown.filter { it.state == HealthState.WORKING }, installed, onVerify, onOpen)
}

@Composable
private fun HealthGroup(title: StringResource, list: List<ExtensionHealth>, installed: List<InstalledExtension>, onVerify: (ExtensionHealth) -> Unit, onOpen: (String) -> Unit) {
    if (list.isEmpty()) return
    SectionHeader(stringResource(title), inset = GroupInset)
    SettingsGroup {
        list.forEach { h ->
            val name = sourceLabel(h.source, installed)
            val icon = remember(installed, h.source) { installed.firstOrNull { it.id == h.source }?.iconBytes() }
            SettingRow(
                name,
                if (h.source == RSS_SOURCE && h.state == HealthState.WORKING) stringResource(Res.string.health_follows, count(h.subscriptions)) else stateLine(h),
                Modifier.testTag("health-${h.source}"),
                onClick = { onOpen(h.source) },
                leading = { ExtensionIcon(name, icon, 40.dp) },
                supporting = {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        StateChip(h.state)
                        // why: feeds are not fetched through the pacers, so nothing counts them
                        if (h.source != RSS_SOURCE) {
                            Text(
                                "${count(h.calls.calls)} ${stringResource(Res.string.health_requests_label)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            ) {
                if (h.browser && (h.state == HealthState.VERIFY || h.state == HealthState.SIGN_IN)) {
                    FilledTonalButton({ onVerify(h) }) { Text(stringResource(h.state.label)) }
                }
                OpensIcon()
            }
        }
    }
}

private val HealthState.label: StringResource
    get() = when (this) {
        HealthState.VERIFY -> Res.string.health_verify
        HealthState.SIGN_IN -> Res.string.health_sign_in
        HealthState.LIMITED -> Res.string.health_limited
        HealthState.NOT_ANSWERING -> Res.string.health_not_answering
        HealthState.FAILING -> Res.string.health_failing
        HealthState.SLOW -> Res.string.health_slow
        HealthState.WORKING -> Res.string.health_working
    }

private val HealthState.icon: ImageVector
    get() = when (this) {
        HealthState.VERIFY -> Icons.Default.Verified
        HealthState.SIGN_IN -> Icons.Default.Lock
        HealthState.LIMITED -> Icons.Default.Block
        HealthState.NOT_ANSWERING, HealthState.FAILING -> Icons.Default.Warning
        HealthState.SLOW -> Icons.Default.HourglassEmpty
        HealthState.WORKING -> Icons.Default.Check
    }

@Composable
@ReadOnlyComposable
private fun HealthState.colors(): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when {
        needsAttention -> errorContainer to onErrorContainer
        this@colors == HealthState.SLOW -> tertiaryContainer to onTertiaryContainer
        else -> surfaceContainerHighest to onSurfaceVariant
    }
}

@Composable
private fun StateChip(state: HealthState) {
    val (container, content) = state.colors()
    Surface(color = container, contentColor = content, shape = CircleShape) {
        Row(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Icon(state.icon, null, Modifier.size(14.dp))
            Text(stringResource(state.label), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun stateLine(h: ExtensionHealth): String = when (h.state) {
    HealthState.VERIFY -> stringResource(Res.string.health_line_verify)

    HealthState.SIGN_IN -> stringResource(Res.string.health_line_sign_in)

    HealthState.LIMITED -> stringResource(Res.string.health_line_limited)

    HealthState.NOT_ANSWERING -> stringResource(Res.string.health_line_not_answering)

    HealthState.FAILING -> if (h.failedChannels > 0) {
        pluralStringResource(Res.plurals.health_line_failing_channels, h.failedChannels, count(h.failedChannels))
    } else {
        stringResource(Res.string.health_line_failing, count(h.calls.failures), count(h.calls.calls))
    }

    HealthState.SLOW -> stringResource(Res.string.health_line_slow, seconds(h.waits.limitMillis))

    HealthState.WORKING -> pace(h)
}

private fun seconds(millis: Long): String = localized("%.0f", millis / 1000.0)

private fun tenths(millis: Long): String = localized("%.1f", millis / 1000.0)

@Composable
private fun pace(h: ExtensionHealth): String = when (val l = h.limit) {
    RateLimit.Off -> stringResource(Res.string.health_pace_off)
    is RateLimit.Fixed -> stringResource(Res.string.health_pace_fixed, l.perMinute)
    RateLimit.Auto -> if (h.autoGapMillis == 0L) stringResource(Res.string.health_pace_full) else stringResource(Res.string.health_pace_gap, tenths(h.autoGapMillis))
}

@Composable
private fun HealthDetail(actions: HealthActions, h: ExtensionHealth, name: String, isExtension: Boolean, browserFailed: Boolean, onVerify: () -> Unit, onSettings: () -> Unit) {
    Row(Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        StateChip(h.state)
        if (isExtension) FilledTonalButton(onSettings, Modifier.testTag("health-settings")) { Text(stringResource(Res.string.health_extension_settings)) }
    }
    Banner(h, browserFailed, actions.now(), onVerify, actions::refresh)
    var host by remember(h.source) { mutableStateOf<String?>(null) }
    val addresses = h.calls.hosts()
    val open = addresses.firstOrNull { it.name == host }
    val list: @Composable () -> Unit = { Addresses(addresses, open?.name) { host = if (host == it) null else it } }
    val cards = buildList<@Composable () -> Unit> {
        if (h.state == HealthState.SLOW || h.waits.waits.isNotEmpty()) add { VideoCard(h) }
        if (h.source != RSS_SOURCE) add { RequestsCard(h) }
        if (h.subscriptions > 0) {
            add { RefreshCard(h, actions.now()) }
            add { FollowsCard(actions, h, name) }
        }
        if (isExtension) add { SettingsGroup { NavRow(Setting.updatesRateLimit, pace(h), onSettings) } }
    }
    val requests = if (h.state == HealthState.SLOW || h.waits.waits.isNotEmpty()) 1 else 0
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < TwoColumns) {
            Column {
                cards.forEachIndexed { i, card ->
                    card()
                    // why: after the requests, which the list splits
                    if (i == requests && addresses.isNotEmpty()) list()
                }
            }
            if (open != null) {
                AdaptiveDialog(open.name, { host = null }, confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_done), Icons.Default.Check, { host = null }) }, tag = "health-paths") {
                    Column(Modifier.verticalScroll(rememberScrollState())) { Paths(h.calls.paths(open.name)) }
                }
            }
        } else {
            val columns = cards.toMutableList()
            if (addresses.isNotEmpty() && open == null) columns.add(requests + 1, list)
            Column {
                if (open != null) {
                    Row {
                        Column(Modifier.weight(1f)) { list() }
                        Column(Modifier.weight(1f).testTag("health-paths")) {
                            SectionHeader(open.name, inset = GroupInset)
                            Paths(h.calls.paths(open.name))
                        }
                    }
                }
                Row {
                    Column(Modifier.weight(1f)) { columns.forEachIndexed { i, card -> if (i % 2 == 0) card() } }
                    Column(Modifier.weight(1f)) { columns.forEachIndexed { i, card -> if (i % 2 == 1) card() } }
                }
            }
        }
    }
}

@Composable
private fun Addresses(hosts: List<AddressCalls>, open: String?, onOpen: (String) -> Unit) {
    val most = hosts.maxOfOrNull { it.calls.calls } ?: return
    SectionHeader(stringResource(Res.string.health_addresses), inset = GroupInset)
    SettingsGroup {
        hosts.forEach { host ->
            AddressRow(host, most, Modifier.testTag("health-host-${host.name}").semantics { selected = host.name == open }) { onOpen(host.name) }
        }
    }
    SettingNote(stringResource(Res.string.health_addresses_note))
}

@Composable
private fun Paths(paths: List<AddressCalls>) {
    val most = paths.maxOfOrNull { it.calls.calls } ?: return
    SettingsGroup { paths.forEach { AddressRow(it, most) } }
    SettingNote(stringResource(Res.string.health_paths_note))
}

/** A server or a path with its calls, and a bar of its share of the [most] asked one, the refused part in the error colour. */
@Composable
private fun AddressRow(address: AddressCalls, most: Int, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val calls = address.calls
    val refused = if (calls.refusals == 0) {
        stringResource(Res.string.health_address_none_refused)
    } else {
        pluralStringResource(Res.plurals.health_address_refused, calls.refusals, count(calls.refusals))
    }
    val typical = calls.typicalAnswerMillis?.let { stringResource(Res.string.health_address_typical, tenths(it)) }
    SettingRow(
        address.name,
        listOfNotNull(refused, typical).joinToString(" · "),
        modifier,
        onClick = onClick,
        supporting = {
            Row(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                val share = calls.calls.toFloat() / most.coerceAtLeast(1)
                val bad = share * calls.refusals / calls.calls.coerceAtLeast(1)
                if (share > bad) Box(Modifier.weight(share - bad).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                if (bad > 0f) Box(Modifier.weight(bad).fillMaxHeight().background(MaterialTheme.colorScheme.error))
                if (share < 1f) Box(Modifier.weight(1f - share))
            }
        },
    ) {
        Text(count(calls.calls), style = MaterialTheme.typography.titleSmall)
        if (onClick != null) OpensIcon()
    }
}

@Composable
private fun Banner(h: ExtensionHealth, browserFailed: Boolean, now: Long, onVerify: () -> Unit, onRefresh: () -> Unit) {
    val title: StringResource
    val text: String
    when (h.state) {
        HealthState.VERIFY -> {
            title = Res.string.health_banner_verify
            text = browserText(h, browserFailed, Res.string.health_banner_verify_text, CoreRes.string.source_recovery_verify)
        }

        HealthState.SIGN_IN -> {
            title = Res.string.health_banner_sign_in
            text = browserText(h, browserFailed, Res.string.health_banner_sign_in_text, CoreRes.string.source_recovery_sign_in)
        }

        HealthState.LIMITED -> {
            title = Res.string.health_banner_limited
            val retry = h.stats.retryAtMillis?.takeIf { it > now }
            val refusals = h.calls.refusals
            text = if (retry == null) {
                pluralStringResource(Res.plurals.health_banner_limited_text, refusals, count(refusals))
            } else {
                pluralStringResource(Res.plurals.health_banner_limited_retry, refusals, count(refusals), clockTime(retry))
            }
        }

        HealthState.NOT_ANSWERING -> {
            title = Res.string.health_banner_not_answering
            text = stringResource(Res.string.health_banner_not_answering_text)
        }

        HealthState.FAILING -> {
            title = Res.string.health_banner_failing
            text = stateLine(h)
        }

        HealthState.SLOW -> {
            title = Res.string.health_banner_slow
            text = stringResource(Res.string.health_banner_slow_text)
        }

        HealthState.WORKING -> return
    }
    val (container, content) = h.state.colors()
    Surface(Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).testTag("health-banner"), color = container, contentColor = content, shape = MaterialTheme.shapes.largeIncreased) {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(TileInset), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f, fill = false)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            when (h.state) {
                HealthState.VERIFY, HealthState.SIGN_IN -> if (h.browser) FilledTonalButton(onVerify) { Text(stringResource(h.state.label)) }
                HealthState.LIMITED, HealthState.NOT_ANSWERING, HealthState.FAILING -> if (h.subscriptions > 0) FilledTonalButton(onRefresh) { Text(stringResource(Res.string.health_try_now)) }
                HealthState.SLOW, HealthState.WORKING -> Unit
            }
        }
    }
}

@Composable
private fun browserText(h: ExtensionHealth, failed: Boolean, pass: StringResource, without: StringResource): String = stringResource(
    when {
        failed -> CoreRes.string.source_recovery_browser_error
        h.browser -> pass
        else -> without
    },
)

@Composable
private fun HealthCard(title: String, tag: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = GroupInset, vertical = Spacing.xs).testTag(tag), color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.largeIncreased) {
        Column(Modifier.padding(TileInset), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun RowScope.Figure(value: String, label: String, color: Color = Color.Unspecified) {
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Fact(name: String, value: String, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
private fun RequestsCard(h: ExtensionHealth) {
    HealthCard(stringResource(Res.string.health_requests), "health-requests") {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Figure(count(h.calls.calls), stringResource(Res.string.health_requests_label))
            Figure(count(h.calls.refusals), stringResource(Res.string.health_refused_label), if (h.calls.refusals > 0) MaterialTheme.colorScheme.error else Color.Unspecified)
            h.calls.typicalAnswerMillis?.let { Figure(stringResource(Res.string.health_seconds, tenths(it)), stringResource(Res.string.health_answer_label)) }
        }
        HoursChart(h.hours)
        Fact(stringResource(Res.string.health_pace), pace(h))
    }
}

/** One bar an hour, its refused calls on top in the error colour. */
@Composable
private fun HoursChart(hours: List<HourCalls>) {
    val most = hours.maxOf { it.calls }.coerceAtLeast(1)
    val from = stringResource(Res.string.health_hours_from)
    val to = stringResource(Res.string.health_hours_to)
    val description = hours.joinToString { count(it.calls) }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            hours.forEach { hour ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    val refused = hour.refusals.toFloat() / most
                    val rest = (hour.calls - hour.refusals).toFloat() / most
                    if (hour.refusals > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(refused).background(MaterialTheme.colorScheme.error))
                    // why: a fraction is of what is left under the bar above it
                    Box(Modifier.fillMaxWidth().then(if (hour.calls == 0) Modifier.height(2.dp) else Modifier.fillMaxHeight((rest / (1 - refused).coerceAtLeast(0.01f)).coerceAtMost(1f))).background(if (hour.calls == 0) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(from, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(to, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun VideoCard(h: ExtensionHealth) {
    HealthCard(stringResource(Res.string.health_video), "health-video") {
        Column {
            Text(stringResource(Res.string.health_video_limit, seconds(h.waits.limitMillis)), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(Res.string.health_video_limit_label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (h.waits.waits.isNotEmpty()) {
            val longest = h.waits.waits.max().coerceAtLeast(1)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Bottom) {
                h.waits.waits.forEach { wait ->
                    Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        val color = if (wait == longest) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondaryContainer
                        Box(Modifier.size(width = 32.dp, height = (56 * wait / longest).toInt().coerceAtLeast(4).dp).clip(MaterialTheme.shapes.extraSmall).background(color))
                        Text(stringResource(Res.string.health_seconds, seconds(wait)), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Text(stringResource(Res.string.health_video_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RefreshCard(h: ExtensionHealth, now: Long) {
    HealthCard(stringResource(Res.string.health_refresh), "health-refresh") {
        Fact(stringResource(Res.string.health_last_full), h.stats.lastFullRefreshMillis?.let { dateTime(it) } ?: stringResource(Res.string.updates_never))
        Fact(stringResource(Res.string.health_failed), count(h.failedChannels), if (h.failedChannels > 0) MaterialTheme.colorScheme.error else Color.Unspecified)
        Fact(stringResource(Res.string.health_skipped), count(h.stats.skippedByCadence))
        Fact(stringResource(Res.string.health_next_try), h.stats.retryAtMillis?.takeIf { it > now }?.let { clockTime(it) } ?: stringResource(Res.string.health_not_needed))
        Fact(stringResource(Res.string.health_thumbnails), stringResource(if (h.stats.heavy) Res.string.health_thumbnails_lower else Res.string.health_thumbnails_set))
    }
}

@Composable
private fun FollowsCard(actions: HealthActions, h: ExtensionHealth, name: String) {
    var channels by remember(h.source) { mutableStateOf(false) }
    HealthCard(stringResource(Res.string.health_follows, count(h.subscriptions)), "health-follows") {
        val tiers = WatchTier.entries.map { it to (h.tiers[it] ?: 0) }
        Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            tiers.filter { it.second > 0 }.forEach { (tier, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(tierColor(tier))) }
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
    SettingsGroup { SettingRow(Setting.updatesChannels, onClick = { channels = true }) { OpensIcon() } }
    if (channels) ChannelsList(h.source, name, actions::channels, actions::now) { channels = false }
}

@Composable
@ReadOnlyComposable
private fun tierColor(tier: WatchTier): Color = when (tier) {
    WatchTier.FREQUENT -> MaterialTheme.colorScheme.primary
    WatchTier.OCCASIONAL -> MaterialTheme.colorScheme.tertiary
    WatchTier.RARE -> MaterialTheme.colorScheme.outline
}

private fun dateTime(millis: Long): String = localizedDateTime(
    Instant.fromEpochMilliseconds(millis),
    systemTimeZone(),
    TextLength.SHORT,
    TextLength.SHORT,
)
