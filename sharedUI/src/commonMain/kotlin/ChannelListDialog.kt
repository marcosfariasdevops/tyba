package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_unsubscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.sourceLabel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The channels to list for an item (docs/library.md): its native [creators] plus each linked copy's channel on its own source, loaded once. */
@Composable
internal fun rememberChannelTargets(source: String, itemId: String?, creators: List<CreatorRef>): List<ChannelTarget> {
    val library = LocalPlayerUi.current.library
    val copies by produceState(emptyList<FeedItem>(), source, itemId) {
        value = itemId?.let { library.mediaLinkRepository.channelCopies(source, it) }.orEmpty()
    }
    return remember(source, creators, copies) { channelTargets(source, creators, copies) }
}

/**
 * Lists every channel an item credits (docs/library.md): its native creators plus the channel of each linked or deduplicated copy, each with
 * an avatar, a name, a tap that opens the channel and a Subscribe or Unsubscribe button. A single channel never opens this.
 */
@Composable
internal fun ChannelListDialog(targets: List<ChannelTarget>, onDismiss: () -> Unit) {
    val library = LocalPlayerUi.current.library
    val shell = LocalShell.current
    // why: a source only earns a badge when the channels span several, so a single-source list stays clean (docs/library.md)
    val installed = rememberInstalled(library).orEmpty()
    val multiSource = remember(targets) { targets.map { it.source }.distinct().size > 1 }
    AdaptiveDialog(
        title = stringResource(Res.string.groups_channels),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_done)) } },
        tag = "channel-list-dialog",
    ) {
        LazyColumn {
            items(targets, key = { "${it.source}/${it.creator.id}" }) { target ->
                ChannelListRow(
                    library = library,
                    target = target,
                    sourceName = if (multiSource) sourceLabel(target.source, installed) else null,
                    onOpen = {
                        onDismiss()
                        shell.nav.openChannel(ChannelRoute(target.source, target.creator.id, target.creator.name, target.creator.avatar))
                    },
                )
            }
        }
    }
}

@Composable
private fun ChannelListRow(library: Library, target: ChannelTarget, sourceName: String?, onOpen: () -> Unit) {
    val channel = target.creator
    val subscribed by remember(target.source, channel.id) { library.subscriptions.of(target.source, channel.id) }.collectAsState(null)
    var subscribing by remember { mutableStateOf(false) }
    var confirmUnsub by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ListItem(
        headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = sourceName?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = { Avatar(channel.name, channel.avatar, Sizes.avatar) },
        trailingContent = {
            if (subscribed != null) {
                OutlinedButton({ confirmUnsub = true }) {
                    Text(stringResource(Res.string.channel_unsubscribe))
                }
            } else {
                FilledTonalButton({ subscribing = true }) { Text(stringResource(Res.string.channel_subscribe)) }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onOpen),
    )
    if (subscribing) SubscribeDialog(library, target.source, channel, onDismiss = { subscribing = false })
    if (confirmUnsub) {
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, channel.name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = { scope.launch { library.subscriptions.remove(target.source, channel.id) } },
            onDismiss = { confirmUnsub = false },
        )
    }
}
