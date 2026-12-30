package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_subscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_unsubscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsub_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

/**
 * Lists every channel an item credits (docs/library.md), [targets] an item's menu worked out from its native creators and its linked or
 * deduplicated copies: a destination over its own [ChannelListViewModel]. A single channel never opens this. [blurred]: the gate blurs the
 * item, so its channels are masked as they are on its card; a copy's channel also goes by the copy, and one the gate hides is left out.
 */
@Composable
fun ChannelListScreen(targets: List<ChannelTarget>, blurred: Boolean = false, onDismiss: () -> Unit) = ChannelListScreen(ChannelListOpening.Targets(targets), blurred, onDismiss)

/**
 * The channels of the item [itemId] on [source] (docs/library.md): its native [creators] plus each linked copy's channel on its own source,
 * loaded once. Two or more open the list; a single one opens that channel's page instead, and the list closes. [blurred] as above.
 */
@Composable
fun ChannelListScreen(source: String, itemId: String?, creators: List<CreatorRef>, blurred: Boolean = false, onDismiss: () -> Unit) = ChannelListScreen(ChannelListOpening.Item(source, itemId, creators), blurred, onDismiss)

@Composable
private fun ChannelListScreen(opening: ChannelListOpening, blurred: Boolean, onDismiss: () -> Unit) {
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
    val gate = LocalContentGate.current
    val currentGate by rememberUpdatedState(gate)
    // why: the targets load once; a single channel opens its page and none closes the list, so neither shows a one-row dialog
    LaunchedEffect(viewModel) {
        val loaded = viewModel.uiState.mapNotNull { it.targets }.first().filter { currentGate.of(it) != ContentVisibility.HIDE }
        if (loaded.size <= 1) loaded.firstOrNull()?.let(currentOpen) ?: currentDismiss()
    }
    val loaded = state.targets ?: return
    val targets = remember(loaded, gate) { loaded.filter { gate.of(it) != ContentVisibility.HIDE } }
    if (targets.size > 1) ChannelListDialog(state.copy(targets = targets), viewModel.events, blurred, open, onDismiss)
}

/** What the gate does with the copy that lists [target]; a channel of the item itself goes by the item, which the caller has judged. */
private fun ContentGate.of(target: ChannelTarget): ContentVisibility = target.listedBy?.let { visibility(it) } ?: ContentVisibility.SHOW

private fun channelListParameters(opening: ChannelListOpening): ParametersDefinition = { parametersOf(opening) }

/**
 * The list of the channels in [state] (docs/library.md), each with an avatar, a name, a tap that opens it ([onOpen]) and a Subscribe or
 * Unsubscribe button that does what [events] say. [blurred] masks every channel, else each one goes by the gate.
 */
@Composable
fun ChannelListDialog(state: ChannelListUiState, events: ChannelListEvents, blurred: Boolean, onOpen: (ChannelTarget) -> Unit, onDismiss: () -> Unit) {
    val targets = state.targets.orEmpty()
    // why: a source only earns a badge when the channels span several, so a single-source list stays clean (docs/library.md)
    val multiSource = remember(targets) { targets.map { it.source }.distinct().size > 1 }
    val gate = LocalContentGate.current
    fun masked(target: ChannelTarget) = blurred || gate.of(target) != ContentVisibility.SHOW
    AdaptiveDialog(
        title = stringResource(CoreRes.string.groups_channels),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
        tag = "channel-list-dialog",
    ) {
        LazyColumn {
            items(targets, key = { "${it.source}/${it.creator.id}" }) { target ->
                ChannelListRow(
                    target = target,
                    blurred = masked(target),
                    subscribed = ChannelKey(target.source, target.creator.id) in state.subscribed,
                    sourceName = if (multiSource) sourceLabel(target.source, state.installed) else null,
                    onOpen = { onOpen(target) },
                    onSubscribe = { events.showSubscribe(target) },
                    onUnsubscribe = { events.unsubscribe(target) },
                )
            }
        }
    }
    state.subscribing?.let { t -> SubscribeDialog(state.groups, t.source, t.creator, onDismiss = { events.showSubscribe(null) }, masked = masked(t)) { ids, names -> events.subscribe(t, ids, names) } }
}

@Composable
private fun ChannelListRow(target: ChannelTarget, blurred: Boolean, subscribed: Boolean, sourceName: String?, onOpen: () -> Unit, onSubscribe: () -> Unit, onUnsubscribe: () -> Unit) {
    val channel = target.creator
    val name = if (blurred) channel.name.masked() else channel.name
    var confirmUnsub by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { GatedTitle(channel.name, blurred, LocalTextStyle.current, maxLines = 1) },
        supportingContent = sourceName?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        leadingContent = { Avatar(name, channel.avatar.takeUnless { blurred }, size = Sizes.avatar, source = target.source) },
        trailingContent = {
            if (subscribed) {
                OutlinedButton({ confirmUnsub = true }) {
                    Text(stringResource(CoreRes.string.channel_unsubscribe))
                }
            } else {
                FilledTonalButton(onSubscribe) { Text(stringResource(CoreRes.string.channel_subscribe)) }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onOpen),
    )
    if (confirmUnsub) {
        ConfirmDialog(
            title = stringResource(CoreRes.string.subs_unsub_title),
            text = stringResource(CoreRes.string.subs_unsub_body, name),
            confirmLabel = stringResource(CoreRes.string.subs_unsubscribe),
            destructive = true,
            onConfirm = onUnsubscribe,
            onDismiss = { confirmUnsub = false },
        )
    }
}
