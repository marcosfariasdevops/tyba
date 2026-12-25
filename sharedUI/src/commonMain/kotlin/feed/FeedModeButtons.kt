package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.badgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_pending
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_inbox
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_mode_recent
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's primary navigation (docs/ui.md), first in its bar: Recent and Inbox as a Material 3 connected button group. The Inbox button carries a badge with the
 * number of pending groups ([pending]) and says so to a screen reader; at zero it has none.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FeedModeButtons(mode: FeedMode, pending: Int, onPick: (FeedMode) -> Unit, modifier: Modifier = Modifier) = Row(modifier.selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween), Alignment.CenterVertically) {
    FeedMode.entries.forEach { m ->
        val recent = m == FeedMode.RECENT
        val label = stringResource(if (recent) Res.string.feed_mode_recent else Res.string.feed_mode_inbox)
        val badge = if (recent) 0 else pending
        val described = if (badge > 0) pluralStringResource(Res.plurals.feed_inbox_pending, badge, badge) else null
        ToggleButton(
            checked = m == mode,
            onCheckedChange = { onPick(m) },
            // why: in a bar with no room for both names, each gets what is left in place of the last one losing all of it
            modifier = Modifier.weight(1f, fill = false).testTag(if (recent) "feed-mode-recent" else "feed-mode-inbox").semantics {
                role = Role.RadioButton
                if (described != null) contentDescription = described
            },
            shapes = if (recent) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = ToggleButtonDefaults.toggleButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            contentPadding = PaddingValues(horizontal = Spacing.lg),
        ) {
            Text(label, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (badge > 0) Badge(Modifier.padding(start = Spacing.sm)) { Text(badgeText(badge)) }
        }
    }
}
