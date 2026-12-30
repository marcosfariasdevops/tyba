package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.PastRelease
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dateRange
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumbers
import io.gitlab.marcosfariasdev.tyba.sharedui.core.releaseText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.whyText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_last
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_notify
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_notify_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_notify_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_ongoing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_why
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val COVER_LARGE = 168.dp

/** The release picked in Upcoming (docs/ui.md): its work, when it is expected and why, and what to do about it. The caller scrolls it. */
@Composable
internal fun UpcomingDetails(release: Expected, look: UpcomingLook, events: UpcomingEvents, modifier: Modifier = Modifier) {
    val follow = release.follow
    val blurred = release.visibility != ContentVisibility.SHOW
    val cover = remember(release, look.art) { release.cover(look.art) }
    Column(modifier.fillMaxWidth().testTag("upcoming-details"), horizontalAlignment = Alignment.CenterHorizontally) {
        CoverImage(cover, if (cover.shape == CardShape.PORTRAIT) COVER_LARGE else COVER_LARGE * 2 / 3)
        val name = release.item?.title?.takeIf { follow.kind != SubscriptionKind.SERIES } ?: rememberFollowName(follow, release.type, blurred)
        GatedTitle(name, blurred, MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center), Modifier.padding(top = Spacing.lg).semantics { heading() }, maxLines = 3)
        Text(
            listOfNotNull(release.releaseText(), sourceLabel(follow.source, look.installed)).joinToString(" · "),
            Modifier.padding(top = Spacing.xs, bottom = Spacing.sm),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        WhenPill(release, dated = true)
        WhyCard(release, Modifier.padding(top = Spacing.lg, bottom = Spacing.md))
        val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        Button({ events.onWork(follow) }, wide.testTag("upcoming-open-work")) { Text(stringResource(follow.pageLabel)) }
        NotifyButton(follow, look.newUploads, events, wide.padding(top = Spacing.sm).testTag("upcoming-notify"))
        TextButton({ events.onHide(follow) }, Modifier.padding(top = Spacing.sm).testTag("upcoming-hide"), contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
            ButtonLabel(Icons.Outlined.VisibilityOff, stringResource(Res.string.feed_upcoming_hide))
        }
    }
}

@Composable
private fun RowScope.ButtonLabel(icon: ImageVector, text: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(text, textAlign = TextAlign.Center)
}

/** Has the releases of [follow] notify whatever Settings says of the others; while no upload notifies at all ([newUploads]), it leads to that setting. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NotifyButton(follow: Subscription, newUploads: Boolean, events: UpcomingEvents, modifier: Modifier) {
    val on = follow.notify == NotifyMode.ALWAYS
    if (!newUploads) {
        FilledTonalButton(events.onNotifySettings, modifier) { ButtonLabel(Icons.Outlined.Settings, stringResource(Res.string.feed_upcoming_notify_settings)) }
        return
    }
    FilledTonalButton({ events.onNotify(follow, !on) }, modifier.semantics { toggleableState = ToggleableState(on) }) {
        ButtonLabel(if (on) Icons.Outlined.NotificationsActive else Icons.Outlined.Notifications, stringResource(if (on) Res.string.feed_upcoming_notify_on else Res.string.feed_upcoming_notify))
    }
}

/** Why the release is expected then: how often the follow releases, and its last releases with the days between them. */
@Composable
private fun WhyCard(release: Expected, modifier: Modifier = Modifier) {
    val at = release.occurrence
    val reason = release.reason
    val day = if (at.from == at.to) localizedMonthDay(at.due ?: at.date) else dateRange(at.from, at.to)
    Surface(modifier.fillMaxWidth().testTag("upcoming-why"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), Arrangement.spacedBy(Spacing.sm)) {
            Text(stringResource(Res.string.feed_upcoming_why, day), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            release.whyText()?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (reason.releases.isNotEmpty()) {
                Text(stringResource(Res.string.feed_upcoming_last), style = MaterialTheme.typography.labelLarge)
                reason.releases.forEach { PastRow(it, release.type) }
            }
            if (reason.ongoing == true) Text(stringResource(Res.string.feed_upcoming_ongoing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PastRow(past: PastRelease, type: ContentType?) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(Spacing.sm)) {
    val style = MaterialTheme.typography.bodySmall
    val number = past.number
    if (number != null) Text(entryNumbers(Terms.of(type ?: ContentType.VIDEO), entryNumberText(number)), Modifier.weight(1f), style = style.copy(fontWeight = FontWeight.Medium))
    Text(localizedMonthDay(past.date), Modifier.weight(1f), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val gap = past.gapDays
    Text(if (gap == null) "" else pluralStringResource(Res.plurals.feed_upcoming_gap, gap, gap), Modifier.weight(1f), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
}
