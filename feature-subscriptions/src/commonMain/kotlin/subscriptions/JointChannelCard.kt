package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.FollowNews
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked

/** A channel chosen in the app, in a place that lists them together: its avatar and name, and with [follow], its subscription, what is new ([news], null while it loads). A tap opens its page. */
@Composable
fun JointChannelCard(channel: MediaChannel, source: String, follow: Subscription?, news: Map<SubKey, FollowNews>?, modifier: Modifier = Modifier) {
    val nav = LocalShell.current.nav
    val name = if (channel.blurred) channel.name.masked() else channel.name
    Card({ nav.openChannel(channel.route(source)) }, modifier.fillMaxWidth().testTag("joint-channel"), shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.heightIn(min = CARD).padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            // why: the initial is a picture of the name the card already reads
            Box(Modifier.clearAndSetSemantics {}) { Avatar(name, channel.avatar.takeIf { !channel.blurred }, AVATAR, source = source) }
            Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (follow != null) FollowStatusText(followStatus(SubscriptionRow.Single(follow), news, emptyList()), null)
            }
        }
    }
}

private val CARD = 72.dp
private val AVATAR = 48.dp
