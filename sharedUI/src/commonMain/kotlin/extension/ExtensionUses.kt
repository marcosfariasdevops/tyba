package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.USAGE_DAYS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UsedHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_pages_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_pages_since
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_browser_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_unused_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_asked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_browser_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_checks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_checks_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookie_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookies
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookies_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_cookies_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_early
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_early_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_early_used
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_last_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_last_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_last_yesterday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_not_asked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_opened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_record
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_record_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_record_requests
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_times
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_yesterday
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_used_since
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** From this width on a row says how much and when at its end; below it, under what it is. */
private val WIDE_ROWS = 520.dp

private val ICON = 24.dp

/** One kind of use over every host. */
private class Total(val count: Int, val lastAtMillis: Long)

private fun ExtensionUsage.total(use: ExtensionUse): Total? = hosts[use]?.takeIf { it.isNotEmpty() }?.let { all -> Total(all.sumOf { it.count }, all.maxOf { it.lastAtMillis }) }

/** What an extension with the hidden browser did with it, then what it could have asked and did not; [onBrowser] opens [HiddenBrowserDialog]. Only what happened is listed as used. */
@Composable
internal fun ExtensionUses(usage: ExtensionUsage, cookies: Int, now: Long, onBrowser: () -> Unit) {
    val since = usage.countedSince(now)
    val pages = usage.total(ExtensionUse.HIDDEN_PAGE)
    val checks = usage.total(ExtensionUse.BROWSER_CHECK)
    val early = usage.total(ExtensionUse.INIT_SCRIPT)
    val recorded = usage.total(ExtensionUse.INTERCEPT)
    BoxWithConstraints {
        val wide = maxWidth >= WIDE_ROWS
        Column {
            SectionHeader(if (since == null) stringResource(Res.string.ext_used_days, USAGE_DAYS) else stringResource(Res.string.ext_used_since, dateText(since)), inset = GroupInset)
            SettingsGroup(Modifier.testTag("ext-used")) {
                pages?.let {
                    UseRow(Icons.Outlined.Public, stringResource(Res.string.ext_use_browser), stringResource(Res.string.ext_use_browser_about), pluralStringResource(Res.plurals.ext_use_opened, it.count, it.count), lastText(it, now), wide, onClick = onBrowser)
                }
                checks?.let {
                    UseRow(Icons.Outlined.Shield, stringResource(Res.string.ext_use_checks), stringResource(Res.string.ext_use_checks_about), pluralStringResource(Res.plurals.ext_use_times, it.count, it.count), lastText(it, now), wide)
                }
                if (cookies > 0) {
                    UseRow(
                        Icons.Outlined.Key,
                        stringResource(Res.string.ext_use_cookies),
                        stringResource(Res.string.ext_use_cookies_about),
                        pluralStringResource(Res.plurals.ext_use_cookie_count, cookies, cookies),
                        stringResource(Res.string.ext_use_cookies_here),
                        wide,
                        onClick = onBrowser,
                    )
                }
                early?.let {
                    UseRow(Icons.Default.Code, stringResource(Res.string.ext_use_early), stringResource(Res.string.ext_use_early_about), stringResource(Res.string.ext_use_early_used), lastText(it, now), wide)
                }
                recorded?.let {
                    // why: a page is counted here for its requests, whose answers are only read when the extension also asks for them
                    val about = if (usage.total(ExtensionUse.RESPONSE_BODY) == null) Res.string.ext_use_record_requests else Res.string.ext_use_record_about
                    UseRow(Icons.AutoMirrored.Outlined.Article, stringResource(Res.string.ext_use_record), stringResource(about), pluralStringResource(Res.plurals.ext_use_asked, it.count, it.count), lastText(it, now), wide)
                }
                if (listOf(pages, checks, early, recorded).all { it == null } && cookies == 0) SettingNote(stringResource(Res.string.ext_used_nothing))
            }
            if (recorded == null) {
                SectionHeader(stringResource(Res.string.ext_unused_title), inset = GroupInset)
                SettingsGroup {
                    UseRow(Icons.AutoMirrored.Outlined.Article, stringResource(Res.string.ext_use_record), stringResource(Res.string.ext_use_record_about), stringResource(Res.string.ext_use_not_asked), null, wide, used = false)
                }
            }
        }
    }
}

/** One use: [title] with what it means, then how much ([fact]) and when. It ends in a chevron only when [onClick] opens something. */
@Composable
private fun UseRow(icon: ImageVector, title: String, about: String, fact: String, last: String?, wide: Boolean, used: Boolean = true, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val factColor = if (used) scheme.onSurface else scheme.onSurfaceVariant
    SettingRow(
        title,
        about,
        onClick = onClick,
        leading = {
            // why: Material leaves 12dp after the icon of a row with a click and 16dp after that of one without, and the titles of a group start in one column
            Box(Modifier.padding(end = if (onClick != null) Spacing.xs else 0.dp).size(Sizes.avatar).background(if (used) scheme.tertiaryContainer else scheme.surfaceContainerHighest, CircleShape), Alignment.Center) {
                Icon(icon, null, tint = if (used) scheme.onTertiaryContainer else scheme.onSurfaceVariant)
            }
        },
        supporting = if (wide) null else ({ Text(listOfNotNull(fact, last).joinToString(" · "), color = factColor, style = MaterialTheme.typography.labelMedium) }),
    ) {
        if (wide) {
            Column(horizontalAlignment = Alignment.End) {
                Text(fact, color = factColor, style = MaterialTheme.typography.labelLarge)
                last?.let { Text(it, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
            Spacer(Modifier.width(Spacing.md))
        }
        // why: a row that opens nothing keeps the chevron's place, so the facts of the group stand in one column
        if (onClick != null) {
            OpensIcon()
        } else if (wide) {
            Spacer(Modifier.width(ICON))
        }
    }
}

/** What the hidden browser is, the hosts the extension opened in it, and the way to clear what they left there. */
@Composable
internal fun HiddenBrowserDialog(usage: ExtensionUsage, now: Long, clearing: Boolean, onClear: () -> Unit, onDismiss: () -> Unit) {
    val since = usage.countedSince(now)
    val hosts = usage.hosts[ExtensionUse.HIDDEN_PAGE].orEmpty()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ext-hidden-browser"),
        icon = { Icon(Icons.Outlined.Public, null) },
        title = { Text(stringResource(Res.string.ext_use_browser), Modifier.semantics { heading() }, textAlign = TextAlign.Center) },
        text = {
            // why: an extension may open any number of subdomains
            LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                item { Text(stringResource(Res.string.ext_browser_text), color = muted, style = MaterialTheme.typography.bodyMedium) }
                if (hosts.isNotEmpty()) {
                    item {
                        DialogHeading(if (since == null) stringResource(Res.string.ext_browser_pages_days, USAGE_DAYS) else stringResource(Res.string.ext_browser_pages_since, dateText(since)))
                    }
                    itemsIndexed(hosts, key = { _, h -> h.host }) { i, h -> HostRow(h, now, first = i == 0, last = i == hosts.lastIndex) }
                }
                item { Text(stringResource(Res.string.ext_browser_scope), Modifier.padding(top = Spacing.lg), color = muted, style = MaterialTheme.typography.bodyMedium) }
                item {
                    FilledTonalButton(onClear, Modifier.padding(top = Spacing.lg).fillMaxWidth().testTag("ext-hidden-browser-clear"), enabled = !clearing) { Text(stringResource(Res.string.ext_browser_clear)) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
    )
}

/** The heading of a part of a dialog. */
@Composable
internal fun DialogHeading(text: String, top: Dp = Spacing.lg) = Text(
    text,
    Modifier.padding(top = top, bottom = Spacing.xs).semantics { heading() },
    color = MaterialTheme.colorScheme.primary,
    style = MaterialTheme.typography.labelLarge,
)

@Composable
private fun HostRow(h: UsedHost, now: Long, first: Boolean, last: Boolean) = ListItem(
    headlineContent = { Text(h.host, fontWeight = FontWeight.Medium) },
    modifier = Modifier.clip(segment(first, last)),
    supportingContent = { Text(whenText(h.lastAtMillis, now), style = MaterialTheme.typography.bodySmall) },
    trailingContent = { Text(pluralStringResource(Res.plurals.ext_use_times, h.count, h.count), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge) },
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
)

/** The shape of a row in a list of segments, round at the ends of the list. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
@ReadOnlyComposable
private fun segment(first: Boolean, last: Boolean): CornerBasedShape {
    val outer = MaterialTheme.shapes.large
    val inner = MaterialTheme.shapes.extraSmall
    val up = if (first) outer else inner
    val down = if (last) outer else inner
    return inner.copy(topStart = up.topStart, topEnd = up.topEnd, bottomStart = down.bottomStart, bottomEnd = down.bottomEnd)
}

private fun dateText(day: LocalDate): String = localizedDate(day, TextLength.MEDIUM)

@Composable
private fun lastText(total: Total, now: Long): String {
    val at = total.lastAtMillis
    val day = localDateOf(at, systemTimeZone())
    val today = localDateOf(now, systemTimeZone())
    return when (day) {
        today -> stringResource(Res.string.ext_use_last_today, clockTime(at))
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.ext_use_last_yesterday, clockTime(at))
        else -> stringResource(Res.string.ext_use_last_on, dateText(day))
    }
}

@Composable
private fun whenText(at: Long, now: Long): String {
    val day = localDateOf(at, systemTimeZone())
    val today = localDateOf(now, systemTimeZone())
    return when (day) {
        today -> stringResource(Res.string.ext_use_today, clockTime(at))
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.ext_use_yesterday, clockTime(at))
        else -> dateText(day)
    }
}
