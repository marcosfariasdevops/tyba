package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_accept
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_added_by
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_autoplay
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_cannot_load
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_checking
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_down
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_empty
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_everyone
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_play
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_playing
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_reject
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_remove
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_repeat
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_repeat_item
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_repeat_off
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_repeat_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_shuffle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_suggested_by
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_suggestions
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ratingOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionRepeat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.canChangeItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.movedQueueOrder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateEmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSfwSwitch
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** The shared session queue with suggestions, who added each item, loadability and the host's repeat/autoplay/order controls. What is [playing] here is masked as the mini player masks it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchQueueSheet(session: SessionControl, playing: NowPlaying?, onDismiss: () -> Unit, onCommand: (Command) -> Unit) {
    val state by session.state.collectAsStateWithLifecycle()
    val snapshot = state ?: return
    val isHost = snapshot.hostId == session.selfId
    val canChange = snapshot.canChangeItem(session.selfId)
    val send = onCommand
    // why: only what this member sees; the session's queue, and so what the others see, keeps every entry
    val gate = LocalContentGate.current
    // why: the session's items come without the rating of their page, which may be known here once one plays
    val rated: (WireItem) -> WireItem = { it.copy(contentRating = playing.ratingOf(it)) }
    val all = snapshot.queue.map { it.copy(item = rated(it.item)) }
    val queue = all.filter { gate.visibility(it.item) != ContentVisibility.HIDE }
    val suggestions = snapshot.suggestions.map { it.copy(item = rated(it.item)) }.filter { gate.visibility(it.item) != ContentVisibility.HIDE }
    // why: a step goes past the entries left out, or it would look like nothing happened
    val move: (Long, Int) -> Unit = { id, by ->
        queue.getOrNull(queue.indexOfFirst { it.id == id } + by)?.let { onto ->
            val delta = snapshot.queue.indexOfFirst { it.id == onto.id } - snapshot.queue.indexOfFirst { it.id == id }
            snapshot.queue.movedQueueOrder(id, delta)?.let { send(Command.SetQueueOrder(it)) }
        }
    }
    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().testTag("watch-queue-sheet").verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl),
        ) {
            Text(
                stringResource(PlayerRes.string.watch_queue),
                Modifier.padding(horizontal = Spacing.gutter).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            val hiddenBy = gate.emptiedBy(all.map { it.item })
            if (hiddenBy != null) {
                val nav = LocalShell.current.nav
                val sfw = LocalSfwSwitch.current
                // why: the state fills the height it is given, and a scrolling sheet gives none
                GateEmptyState(hiddenBy, { sfw.set(false) }, {
                    onDismiss()
                    // why: the player or a reader is over every page, so Settings would open behind it
                    nav.cover?.close()
                    nav.openSettings(SettingsSection.RATING)
                }, Modifier.heightIn(max = 320.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)))
            } else if (queue.isEmpty()) {
                Text(
                    stringResource(PlayerRes.string.watch_queue_empty),
                    Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            queue.forEach { entry ->
                val current = entry.id == snapshot.currentQueueId
                val addedBy = snapshot.participants.firstOrNull { it.id == entry.addedBy }?.name ?: entry.addedBy
                ListItem(
                    headlineContent = { SharedTitle(entry.item) },
                    supportingContent = {
                        Column {
                            if (current) Text(stringResource(PlayerRes.string.watch_queue_playing), color = MaterialTheme.colorScheme.primary)
                            Text(stringResource(PlayerRes.string.watch_queue_added_by, addedBy))
                            QueueAvailabilityText(snapshot, entry.availability)
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!current && canChange) {
                                TextButton({ send(Command.PlayEntry(entry.id, autoplay = true)) }) {
                                    Text(stringResource(PlayerRes.string.watch_queue_play))
                                }
                            }
                            if (isHost) {
                                TextButton(
                                    { move(entry.id, -1) },
                                    enabled = queue.firstOrNull()?.id != entry.id,
                                ) { Text(stringResource(PlayerRes.string.watch_queue_up)) }
                                TextButton(
                                    { move(entry.id, 1) },
                                    enabled = queue.lastOrNull()?.id != entry.id,
                                ) { Text(stringResource(PlayerRes.string.watch_queue_down)) }
                                if (!current) {
                                    TextButton({ send(Command.RemoveQueueEntry(entry.id)) }) {
                                        Text(stringResource(PlayerRes.string.watch_queue_remove))
                                    }
                                }
                            }
                        }
                    },
                )
            }
            if (suggestions.isNotEmpty()) {
                Text(
                    stringResource(PlayerRes.string.watch_queue_suggestions),
                    Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                suggestions.forEach { suggestion ->
                    val suggestedBy = snapshot.participants.firstOrNull { it.id == suggestion.suggestedBy }?.name ?: suggestion.suggestedBy
                    ListItem(
                        headlineContent = { SharedTitle(suggestion.item) },
                        supportingContent = {
                            Column {
                                Text(stringResource(PlayerRes.string.watch_queue_suggested_by, suggestedBy))
                                QueueAvailabilityText(snapshot, suggestion.availability)
                            }
                        },
                        trailingContent = if (isHost) {
                            {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton({ send(Command.ResolveSuggestion(suggestion.id, accept = true)) }) {
                                        Text(stringResource(PlayerRes.string.watch_queue_accept))
                                    }
                                    TextButton({ send(Command.ResolveSuggestion(suggestion.id, accept = false)) }) {
                                        Text(stringResource(PlayerRes.string.watch_queue_reject))
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    )
                }
            }
            if (isHost) {
                Text(
                    stringResource(PlayerRes.string.watch_queue_repeat),
                    Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    Modifier.padding(horizontal = Spacing.gutter),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    FilterChip(selected = snapshot.repeat == SessionRepeat.OFF, onClick = { send(Command.SetRepeat(SessionRepeat.OFF)) }, label = { Text(stringResource(PlayerRes.string.watch_queue_repeat_off)) })
                    FilterChip(selected = snapshot.repeat == SessionRepeat.ITEM, onClick = { send(Command.SetRepeat(SessionRepeat.ITEM)) }, label = { Text(stringResource(PlayerRes.string.watch_queue_repeat_item)) })
                    FilterChip(selected = snapshot.repeat == SessionRepeat.QUEUE, onClick = { send(Command.SetRepeat(SessionRepeat.QUEUE)) }, label = { Text(stringResource(PlayerRes.string.watch_queue_repeat_queue)) })
                }
                SwitchRow(
                    stringResource(PlayerRes.string.watch_queue_autoplay),
                    checked = snapshot.autoplay,
                ) { send(Command.SetAutoplay(it)) }
                TextButton(
                    { if (queue.size > 1) send(Command.SetQueueOrder(snapshot.queue.map { it.id }.shuffled())) },
                    Modifier.padding(horizontal = Spacing.gutter),
                    enabled = queue.size > 1,
                ) { Text(stringResource(PlayerRes.string.watch_queue_shuffle)) }
            }
            TextButton(onDismiss, Modifier.align(Alignment.End).padding(horizontal = Spacing.gutter)) {
                Text(stringResource(CoreRes.string.common_close))
            }
        }
    }
}

/** The title of an item of the session as this device's cards write it, masked and not sent to be translated when the content gate blurs it. */
@Composable
private fun SharedTitle(item: WireItem) {
    val blurred = LocalContentGate.current.visibility(item) == ContentVisibility.BLUR
    MaskedText(rememberCardText(remember(item) { item.toPlayItem() }, item.title, visible = !blurred).title, blurred)
}

@Composable
fun QueueAvailabilityText(snapshot: SessionState, availability: Map<String, LoadFailure?>) {
    val failures = snapshot.participants.filter { it.id in availability && availability[it.id] != null }
    val unknown = snapshot.participants.any { it.id !in availability }
    val text = when {
        failures.isNotEmpty() -> stringResource(PlayerRes.string.watch_queue_cannot_load, failures.joinToString(", ") { it.name })
        unknown || snapshot.participants.isEmpty() -> stringResource(PlayerRes.string.watch_queue_checking)
        else -> stringResource(PlayerRes.string.watch_queue_everyone)
    }
    Text(
        text,
        color = if (failures.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}
