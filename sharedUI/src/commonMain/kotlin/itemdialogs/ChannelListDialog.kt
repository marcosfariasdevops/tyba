package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

/**
 * Lists every channel an item credits (docs/library.md), [targets] an item's menu worked out from its native creators and its linked or
 * deduplicated copies: a destination over its own [ChannelListViewModel]. A single channel never opens this.
 */
@Composable
internal fun ChannelListScreen(targets: List<ChannelTarget>, onDismiss: () -> Unit) = ChannelListScreen(ChannelListOpening.Targets(targets), onDismiss)

/**
 * The channels of the item [itemId] on [source] (docs/library.md): its native [creators] plus each linked copy's channel on its own source,
 * loaded once. Two or more open the list; a single one opens that channel's page instead, and the list closes.
 */
@Composable
internal fun ChannelListScreen(source: String, itemId: String?, creators: List<CreatorRef>, onDismiss: () -> Unit) = ChannelListScreen(ChannelListOpening.Item(source, itemId, creators), onDismiss)

@Composable
private fun ChannelListScreen(opening: ChannelListOpening, onDismiss: () -> Unit) {
    // why: Koin keeps a ViewModel under its key until the owner is cleared, so each opening of the list takes a key of its own
    val session = rememberSaveable { Random.nextLong() }
    val viewModel: ChannelListViewModel = koinViewModel(key = "channel-list-$session", parameters = channelListParameters(opening))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val shell = LocalShell.current
    val open: (ChannelTarget) -> Unit = { target ->
        onDismiss()
        shell.nav.openChannel(ChannelRoute(target.source, target.creator.id, target.creator.name, target.creator.avatar))
    }
    val currentOpen by rememberUpdatedState(open)
    val currentDismiss by rememberUpdatedState(onDismiss)
    // why: the targets load once; a single channel opens its page and none closes the list, so neither shows a one-row dialog
    LaunchedEffect(viewModel) {
        val loaded = viewModel.uiState.mapNotNull { it.targets }.first()
        if (loaded.size <= 1) loaded.firstOrNull()?.let(currentOpen) ?: currentDismiss()
    }
    val targets = state.targets ?: return
    if (targets.size > 1) ChannelListDialog(state, viewModel.events, open, onDismiss)
}

private fun channelListParameters(opening: ChannelListOpening): ParametersDefinition = { parametersOf(opening) }

/**
 * The list of the channels in [state] (docs/library.md), each with an avatar, a name, a tap that opens it ([onOpen]) and a Subscribe or
 * Unsubscribe button that does what [events] say.
 */
@Composable
internal fun ChannelListDialog(state: ChannelListUiState, events: ChannelListEvents, onOpen: (ChannelTarget) -> Unit, onDismiss: () -> Unit) {
    val targets = state.targets.orEmpty()
    // why: a source only earns a badge when the channels span several, so a single-source list stays clean (docs/library.md)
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
                    target = target,
                    subscribed = ChannelKey(target.source, target.creator.id) in state.subscribed,
                    sourceName = if (multiSource) sourceLabel(target.source, state.installed) else null,
                    onOpen = { onOpen(target) },
                    onSubscribe = { events.showSubscribe(target) },
                    onUnsubscribe = { events.unsubscribe(target) },
                )
            }
        }
    }
    state.subscribing?.let { t -> SubscribeDialog(state.groups, t.source, t.creator, onDismiss = { events.showSubscribe(null) }) { ids, names -> events.subscribe(t, ids, names) } }
}

@Composable
private fun ChannelListRow(target: ChannelTarget, subscribed: Boolean, sourceName: String?, onOpen: () -> Unit, onSubscribe: () -> Unit, onUnsubscribe: () -> Unit) {
    val channel = target.creator
    var confirmUnsub by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = sourceName?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = { Avatar(channel.name, channel.avatar, Sizes.avatar) },
        trailingContent = {
            if (subscribed) {
                OutlinedButton({ confirmUnsub = true }) {
                    Text(stringResource(Res.string.channel_unsubscribe))
                }
            } else {
                FilledTonalButton(onSubscribe) { Text(stringResource(Res.string.channel_subscribe)) }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onOpen),
    )
    if (confirmUnsub) {
        ConfirmDialog(
            title = stringResource(Res.string.subs_unsub_title),
            text = stringResource(Res.string.subs_unsub_body, channel.name),
            confirmLabel = stringResource(Res.string.subs_unsubscribe),
            destructive = true,
            onConfirm = onUnsubscribe,
            onDismiss = { confirmUnsub = false },
        )
    }
}
