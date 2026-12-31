package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_channels_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.menuGestures
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import org.jetbrains.compose.resources.stringResource

internal const val CHANNEL_STRIP_MAX = 20

internal val HideSubscribedInSearchPref: Pref<Boolean> = boolPref("search.hideSubscribed", PrefScope.SYNCED, false)

internal fun withoutSubscribed(items: List<SourcedItem>, subs: List<Subscription>): List<SourcedItem> {
    val followed = subs.mapTo(HashSet()) { it.source to it.creatorId }
    return items.filterNot { (s, item, _) -> item.creator?.let { (s to it.id) in followed } == true }
}

/**
 * Subscriptions whose name contains [query] (ignoring case), then the results' creators; de-duplicated by (source, creator id), in that order.
 * Only channels of [sources] count, so a search scoped to one source lists no other source's channels.
 */
// why: the results are already scoped, but the subscriptions are every source's
internal fun searchChannels(items: List<SourcedItem>, subs: List<Subscription>, query: String, sources: Collection<String>, hideSubscribed: Boolean = false): List<ChannelRoute> {
    val matchingSubs = if (query.isEmpty() || hideSubscribed) {
        emptyList()
    } else {
        subs
            .filter { it.source in sources && it.name.contains(query, ignoreCase = true) }
            .map { ChannelRoute(it.source, it.creatorId, it.name, it.avatar) }
    }
    val resultCreators = (if (hideSubscribed) withoutSubscribed(items, subs) else items).filter { it.source in sources }.mapNotNull { (s, item, _) -> item.creator?.let { ChannelRoute(s, it.id, it.name, it.avatar) } }
    return (matchingSubs + resultCreators).distinctBy { it.source to it.creatorId }
}

/**
 * Before which of [groups] the channel strip stands: the first group that names a channel. The strip then comes with that group, and groups on screen without it
 * stay where they are. [first] is the strip's first channel; a subscription that matches [query] is known before any result, so its strip leads.
 */
internal fun stripPlace(first: ChannelRoute, groups: List<Pair<String, List<SourcedItem>>>, subs: List<Subscription>, query: String): Int {
    if (first.name?.contains(query, ignoreCase = true) == true && subs.any { it.source == first.source && it.creatorId == first.creatorId }) return 0
    return groups.indexOfFirst { (_, rows) -> rows.any { it.source == first.source && it.item.creator?.id == first.creatorId } }.coerceAtLeast(0)
}

@Composable
internal fun ChannelStrip(channels: List<ChannelRoute>, onSeeAll: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.search_channels), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        TextButton(onSeeAll) { Text(stringResource(Res.string.search_channels_see_all, channels.size)) }
    }
    val rowState = rememberLazyListState()
    HorizontalScrollFrame(rowState) {
        LazyRow(state = rowState, contentPadding = PaddingValues(horizontal = Spacing.gutter), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            items(channels.take(CHANNEL_STRIP_MAX), key = { "${it.source}/${it.creatorId}" }) { ChannelBubble(it, 56.dp) }
        }
    }
    HorizontalDivider(Modifier.padding(top = Spacing.md, bottom = Spacing.sm))
}

/** A channel of the results: a click opens its page, a long press or right click its menu (Add to media link…). */
@Composable
internal fun ChannelBubble(channel: ChannelRoute, size: Dp) {
    val shell = LocalShell.current
    val name = channel.name ?: channel.creatorId
    var menu by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.width(size + 24.dp).clip(MaterialTheme.shapes.medium)
                .menuGestures({ menu = true }) { shell.nav.openChannel(channel) }.padding(vertical = Spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(name, channel.avatar, size = size, source = channel.source)
            Text(name, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(stringResource(CoreRes.string.media_link_menu)) }, {
                menu = false
                linking = true
            }, leadingIcon = { Icon(Icons.Default.Link, null) })
        }
    }
    if (linking) AddToMediaLinkScreen(channel.asMember()) { linking = false }
}
