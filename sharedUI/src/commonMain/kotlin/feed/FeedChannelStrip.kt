package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_channel_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_channel_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_channel_open
import org.jetbrains.compose.resources.stringResource

/** One channel of the compact Feed's strip: its keys, its name and avatar, and its newest item (the order it is shown by). */
internal class StripChannel(val source: String, val creatorId: String, val name: String, val avatar: String?, val newest: Long)

/** The channels of [items] (a feed already filtered by the active group, category and search), newest first. */
internal fun stripChannels(items: List<FeedItem>, avatars: Map<Pair<String, String>, String?>): List<StripChannel> = items.groupBy { it.source to it.creatorId }
    .map { (key, list) ->
        StripChannel(key.first, key.second, list.first().creatorName, avatars[key], list.maxOf { it.publishedAtMillis ?: it.fetchedAtMillis })
    }
    .sortedByDescending { it.newest }

/**
 * A compact Feed's row of channel avatars (docs/ui.md), ordered by each channel's newest item: a tap filters the feed inline to
 * that channel, a second tap clears it, and a long press opens the channel. The all tile at the end opens Subscriptions.
 */
@Composable
internal fun FeedChannelStrip(
    channels: List<StripChannel>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onOpen: (StripChannel) -> Unit,
    onAll: () -> Unit,
) {
    val filterLabel = stringResource(Res.string.feed_channel_filter)
    val openLabel = stringResource(Res.string.feed_channel_open)
    LazyRow(
        Modifier.fillMaxWidth().testTag("feed-channel-strip").padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(channels, key = { "${it.source}/${it.creatorId}" }) { channel ->
            val key = "${channel.source}/${channel.creatorId}"
            val isSelected = selected == key
            Column(
                Modifier
                    .width(72.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .combinedClickable(
                        onClickLabel = filterLabel,
                        onLongClickLabel = openLabel,
                        onLongClick = { onOpen(channel) },
                        onClick = { onSelect(if (isSelected) null else key) },
                    )
                    .then(if (isSelected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                    .padding(vertical = Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(channel.name, channel.avatar, Sizes.avatar, source = channel.source)
                Text(
                    channel.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item("all") {
            Column(Modifier.width(72.dp).clip(MaterialTheme.shapes.medium).clickable { onAll() }.padding(vertical = Spacing.xs), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Subscriptions, null, Modifier.size(Sizes.avatar))
                Text(stringResource(Res.string.feed_channel_all), style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
