package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.waitingFor
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_guest_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_together
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_waiting_for_participant
import org.jetbrains.compose.resources.stringResource

/** The running session's chip: who is watching or who it waits for; a tap opens its participants. Nothing shows without a session. */
@Composable
internal fun WatchSessionChip(watch: WatchControls, modifier: Modifier = Modifier) {
    val current = watch.session ?: return
    val state by current.state.collectAsStateWithLifecycle()
    val snapshot = state ?: return
    val waiting = snapshot.waitingFor.firstOrNull()?.takeIf { snapshot.stalled }
    val label = if (waiting != null) {
        stringResource(Res.string.watch_waiting_for_participant, waiting.name)
    } else {
        // why: host and guests count the same way, everyone but themselves
        stringResource(Res.string.watch_guest_count, snapshot.participants.count { it.id != current.selfId })
    }
    AssistChip(
        onClick = { watch.onParticipants(current) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.widthIn(max = 260.dp).semantics { liveRegion = LiveRegionMode.Polite },
        leadingIcon = { Icon(Icons.Default.Group, null, Modifier.size(AssistChipDefaults.IconSize)) },
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

private val watchableTypes = setOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.COMIC, ContentType.BOOK)

/**
 * What the player and the readers show of Watch together, from App's [WatchTogetherViewModel]: the running [session] behind
 * [WatchSessionChip], [onParticipants] to open its participants, and a start for the item shown while no session runs.
 */
internal class WatchControls(
    val session: SessionControl?,
    val onParticipants: (SessionControl) -> Unit,
    private val begin: ((PlayItem, Long, ReaderPosition?) -> Unit)?,
) {
    /** Starts a session on [item] at [position] (or the reader's [reader] place); null while one runs or for a type that cannot be watched together. */
    fun start(item: PlayItem, position: () -> Long = { 0L }, reader: () -> ReaderPosition? = { null }): (() -> Unit)? {
        val run = begin ?: return null
        if (item.type !in watchableTypes) return null
        return { run(item, position(), reader()) }
    }

    companion object {
        /** No session and no way to start one: previews and tests that draw the player or a reader alone. */
        val None = WatchControls(null, {}, null)
    }
}

@Composable
internal fun WatchStartOverflow(onStart: () -> Unit) {
    OverflowAction { close ->
        OverflowItem(stringResource(Res.string.watch_together), Icons.Default.Group) {
            close()
            onStart()
        }
    }
}
