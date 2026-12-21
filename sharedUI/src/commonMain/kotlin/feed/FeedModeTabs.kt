package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_pending
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_inbox
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_recent
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's primary navigation (docs/ui.md): Material 3 primary tabs Recent and Inbox. The Inbox tab carries a badge with the number of
 * pending groups ([pending]) and says so to a screen reader; at zero it has none.
 */
@Composable
internal fun FeedModeTabs(mode: FeedMode, pending: Int, onPick: (FeedMode) -> Unit) {
    PrimaryTabRow(mode.ordinal, Modifier.fillMaxWidth().selectableGroup()) {
        FeedMode.entries.forEach { m ->
            val label = stringResource(if (m == FeedMode.RECENT) Res.string.feed_mode_recent else Res.string.feed_mode_inbox)
            val badge = if (m == FeedMode.INBOX) pending else 0
            val described = if (badge > 0) pluralStringResource(Res.plurals.feed_inbox_pending, badge, badge) else null
            Tab(
                selected = m == mode,
                onClick = { onPick(m) },
                modifier = Modifier.testTag(if (m == FeedMode.RECENT) "feed-mode-recent" else "feed-mode-inbox")
                    .semantics { if (described != null) contentDescription = described },
                text = {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (badge > 0) Badge { Text(badgeText(badge)) }
                    }
                },
            )
        }
    }
}

/** A badge's number, capped so it stays a badge. */
internal fun badgeText(count: Int): String = if (count > 99) "99+" else "$count"
