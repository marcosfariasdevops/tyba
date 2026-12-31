package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.countdownNumber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.holdingFor
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_guest_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_live_unreachable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_waiting_for_participant
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The running session's chip: who is watching, who it waits for, or the shared 3, 2, 1 countdown; a tap opens its participants. */
@Composable
fun WatchSessionChip(watch: WatchControls, modifier: Modifier = Modifier) {
    val current = watch.session ?: return
    val state by current.state.collectAsStateWithLifecycle()
    val snapshot = state ?: return
    val end = snapshot.countdownEndsAtMillis?.takeIf { snapshot.playing && !snapshot.stalled }
    var now by remember(current, end) { mutableStateOf(current.sessionNow()) }
    if (end != null) {
        LaunchedEffect(current, end) {
            while (true) {
                val at = current.sessionNow() ?: break
                now = at
                val remaining = end - at
                if (remaining <= 0) break
                delay(minOf(remaining, 100L))
                val after = current.sessionNow() ?: break
                // why: a frozen test clock or a missing sample must not spin the effect
                if (after == at) break
            }
        }
    }
    val countdown = end?.let { (current.sessionNow() ?: now)?.let { at -> snapshot.countdownNumber(at) } }
    if (countdown != null) {
        Surface(
            modifier = modifier
                .clickable { watch.onParticipants(current) }
                .testTag("watch-countdown")
                .semantics { liveRegion = LiveRegionMode.Polite },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 6.dp,
        ) {
            Text(
                countdown.toString(),
                Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        return
    }
    val selfLimited = snapshot.participants.firstOrNull { it.id == current.selfId }?.liveLimited == true
    val waiting = snapshot.holdingFor.firstOrNull()?.takeIf { snapshot.stalled }
    val label = when {
        waiting != null -> stringResource(CoreRes.string.watch_waiting_for_participant, waiting.name)

        selfLimited -> stringResource(CoreRes.string.watch_live_unreachable)

        // why: host and guests count the same way, everyone but themselves
        else -> stringResource(CoreRes.string.watch_guest_count, snapshot.participants.count { it.id != current.selfId })
    }
    AssistChip(
        onClick = { watch.onParticipants(current) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.widthIn(max = 260.dp).semantics { liveRegion = LiveRegionMode.Polite },
        leadingIcon = { Icon(Icons.Default.Group, null, Modifier.size(AssistChipDefaults.IconSize)) },
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

private val watchableTypes = setOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.LIVE, ContentType.COMIC, ContentType.BOOK)

/**
 * What the player and the readers show of Watch together, from App's [WatchTogetherViewModel]: the running [session] behind
 * [WatchSessionChip], [onParticipants] to open its participants, and a start for the item shown while no session runs.
 */
class WatchControls(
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
fun WatchStartOverflow(onStart: () -> Unit) {
    OverflowAction { close ->
        OverflowItem(stringResource(CoreRes.string.watch_together), Icons.Default.Group) {
            close()
            onStart()
        }
    }
}
