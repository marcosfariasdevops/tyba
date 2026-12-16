package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.isHostOnlyPreset
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.waitingFor
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.QrCode
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pair_scan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_accept
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_buffering
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_codes_differ
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_codes_match
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_compare
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_connecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_connection_lost
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_control_requested
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_copy_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_decline
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_declined
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_end
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_end_and_quit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_everyone_leaves
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_expiry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_extension_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_full
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_guest_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_host_ended
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_host_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_host_role
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invalid_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite_qr
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_join
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_join_ends_current
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_join_request
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_join_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_leave
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_left
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_link_copied
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_load_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_loading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_mismatch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_new_invite
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_not_found
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_other_failure
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_participants
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_region_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_removed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_request_control
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_single_use
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_timed_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_together
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_there
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_waiting_for_host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_waiting_for_participant
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_wrong_host
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.clockTime
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun parseWatchInvite(link: String): WatchInvite? = WatchInvite.parse(link)

internal data class WatchMessage(val resource: StringResource, val arguments: List<String> = emptyList()) {
    @Composable
    fun text(): String = when (arguments.size) {
        0 -> stringResource(resource)
        1 -> stringResource(resource, arguments[0])
        else -> stringResource(resource, arguments[0], arguments[1])
    }
}

internal fun watchJoinMessage(state: JoinState, host: String): WatchMessage? = when (state) {
    is JoinState.Connecting -> WatchMessage(Res.string.watch_connecting)

    is JoinState.Compare -> WatchMessage(Res.string.watch_compare, listOf(state.hostName))

    JoinState.Waiting -> WatchMessage(Res.string.watch_waiting_for_host, listOf(host))

    is JoinState.Joined -> null

    is JoinState.Ended -> when (state.reason) {
        WatchEnd.UNREACHABLE -> WatchMessage(Res.string.watch_unreachable)
        WatchEnd.WRONG_HOST -> WatchMessage(Res.string.watch_wrong_host)
        WatchEnd.INVITE_REFUSED -> WatchMessage(Res.string.watch_invite_refused)
        WatchEnd.DECLINED -> WatchMessage(Res.string.watch_declined)
        WatchEnd.MISMATCH -> WatchMessage(Res.string.watch_mismatch)
        WatchEnd.TIMEOUT -> WatchMessage(Res.string.watch_timed_out)
        WatchEnd.TOO_OLD_HERE -> WatchMessage(Res.string.watch_too_old_here)
        WatchEnd.TOO_OLD_THERE -> WatchMessage(Res.string.watch_too_old_there, listOf(host))
        WatchEnd.FULL -> WatchMessage(Res.string.watch_full)
        WatchEnd.REMOVED -> WatchMessage(Res.string.watch_removed)
        WatchEnd.HOST_ENDED -> WatchMessage(Res.string.watch_host_ended)
        WatchEnd.CONNECTION_LOST -> WatchMessage(Res.string.watch_connection_lost)
        WatchEnd.LEFT -> WatchMessage(Res.string.watch_left)
    }
}

@Composable
internal fun WatchNotices(ui: WatchTogetherViewModel, notices: Notices) {
    LaunchedEffect(ui, notices) {
        ui.messages.collect { notices.show(it) }
    }
}

@Composable
internal fun WatchTogetherUi(ui: WatchTogetherViewModel, session: SessionControl?) {
    val active by ui.watch.active.collectAsStateWithLifecycle()
    val host = (active as? ActiveWatch.Hosting)?.host
    val requests = host?.requests?.collectAsStateWithLifecycle()?.value.orEmpty()
    DisposableEffect(active, session) {
        if (ui.invitation?.first !== host) ui.closeInvite()
        if (ui.participants !== session) ui.participants = null
        if (ui.ending?.active !== active) ui.cancelEnd()
        onDispose {}
    }

    val link = ui.link
    val join = ui.joining
    val ending = ui.ending?.takeIf { it.active === active }
    when {
        ending != null -> WatchEndConfirmation(ending, ui.working, { ui.confirmEnd(ending) }, ui::cancelEnd)

        link != null -> WatchLinkConfirmation(link, active, ui.working, ui::join) { ui.link = null }

        ui.enteringLink -> WatchLinkEntry({ ui.link = it }) { ui.enteringLink = false }

        join != null -> key(join) { WatchJoinDialog(join, { ui.scope.launch { join.guest.leave() } }) { if (ui.joining === join) ui.joining = null } }

        host != null && requests.isNotEmpty() -> WatchRequestDialog(host, requests.first())

        else -> {
            ui.invitation?.takeIf { it.first === host }?.let { (owner, invite) ->
                WatchInviteSheet(invite, ui.working, { ui.newInvite(owner) }, ui::closeInvite)
            }
            val current = active
            if (current != null && session != null && session === ui.participants) {
                WatchParticipantsSheet(
                    session,
                    current,
                    ui.working,
                    onCommand = { command -> ui.scope.launch { session.command(command) } },
                    onNewInvite = ui::newInvite,
                    onEnd = { ui.requestEnd(current) },
                    onDismiss = { ui.participants = null },
                )
            }
        }
    }
}

/** Settings › Devices' row that asks for a Watch together link to join, through [onJoin]. */
@Composable
internal fun WatchJoinRow(onJoin: () -> Unit) {
    SettingRow(
        stringResource(Res.string.watch_join_title),
        onClick = onJoin,
        leading = { Icon(Icons.Default.Group, null) },
    )
}

@Composable
private fun WatchLinkEntry(onLink: (String) -> Unit, onClose: () -> Unit) {
    val scanner = LocalQrScanner.current
    var text by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val close = onClose
    AlertDialog(
        onDismissRequest = close,
        title = { WatchDialogTitle(Res.string.watch_join_title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    text,
                    {
                        text = it
                        invalid = false
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.watch_invite_link)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(Res.string.watch_invalid_link)) }) else null,
                )
                scanner?.let {
                    TextButton({
                        close()
                        it.scanWatch()
                    }) { Text(stringResource(Res.string.pair_scan)) }
                }
            }
        },
        confirmButton = {
            FilledTonalButton({
                if (parseWatchInvite(text) == null) {
                    invalid = true
                } else {
                    close()
                    onLink(text)
                }
            }, enabled = text.isNotBlank()) { Text(stringResource(Res.string.watch_continue)) }
        },
        dismissButton = { TextButton(close) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun WatchLinkConfirmation(link: String, active: ActiveWatch?, working: Boolean, onJoin: (WatchInvite) -> Unit, onClose: () -> Unit) {
    val invite = remember(link) { parseWatchInvite(link) }
    val close = onClose
    AlertDialog(
        onDismissRequest = { if (!working) close() },
        title = {
            if (invite == null) {
                WatchDialogTitle(Res.string.watch_invalid_link)
            } else {
                Text(stringResource(Res.string.watch_ask, invite.hostName), Modifier.semantics { heading() })
            }
        },
        text = if (invite != null && active != null) {
            { Text(stringResource(if (active is ActiveWatch.Hosting) Res.string.watch_everyone_leaves else Res.string.watch_join_ends_current)) }
        } else {
            null
        },
        confirmButton = {
            if (invite == null) {
                TextButton(close) { Text(stringResource(Res.string.common_close)) }
            } else {
                FilledTonalButton({ onJoin(invite) }, enabled = !working) { Text(stringResource(Res.string.watch_join)) }
            }
        },
        dismissButton = if (invite == null) null else ({ TextButton(close, enabled = !working) { Text(stringResource(Res.string.common_cancel)) } }),
    )
}

@Composable
private fun WatchJoinDialog(join: WatchJoin, onLeave: () -> Unit, onDismiss: () -> Unit) {
    val state by join.guest.state.collectAsStateWithLifecycle()
    var hostName by remember { mutableStateOf(join.invite.hostName) }
    val message = watchJoinMessage(state, hostName)
    val dismiss by rememberUpdatedState(onDismiss)
    if (message == null) {
        DisposableEffect(join) {
            dismiss()
            onDispose {}
        }
        return
    }
    val close = {
        onDismiss()
        if (state !is JoinState.Ended) onLeave()
    }
    val compare = state as? JoinState.Compare
    var sent by remember(compare) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = close,
        title = { WatchDialogTitle(Res.string.watch_join_title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(message.text(), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (compare != null) WatchCode(compare.code)
                if (state is JoinState.Connecting || state == JoinState.Waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (compare != null) {
                FilledTonalButton({
                    sent = true
                    hostName = compare.hostName
                    join.guest.confirm(true)
                }, enabled = !sent) { Text(stringResource(Res.string.watch_codes_match)) }
            } else {
                TextButton(close) { Text(stringResource(if (state is JoinState.Ended) Res.string.common_close else Res.string.common_cancel)) }
            }
        },
        dismissButton = if (compare == null) {
            null
        } else {
            (
                {
                    TextButton({
                        sent = true
                        join.guest.confirm(false)
                    }, enabled = !sent) { Text(stringResource(Res.string.watch_codes_differ)) }
                }
                )
        },
    )
}

@Composable
private fun WatchRequestDialog(host: WatchHost, request: JoinRequest) {
    AlertDialog(
        onDismissRequest = { host.decline(request.id) },
        title = { WatchDialogTitle(Res.string.watch_join_request) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(Res.string.watch_compare, request.name))
                WatchCode(request.code)
            }
        },
        confirmButton = { FilledTonalButton({ host.accept(request.id) }) { Text(stringResource(Res.string.watch_accept)) } },
        dismissButton = { TextButton({ host.decline(request.id) }) { Text(stringResource(Res.string.watch_decline)) } },
    )
}

@Composable
private fun WatchDialogTitle(resource: StringResource) {
    Text(stringResource(resource), Modifier.semantics { heading() })
}

@Composable
private fun WatchCode(code: String) {
    Text(code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displayMedium)
}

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

/** [WatchControls] over [ui]: its running session, and a start only while none is active. */
@Composable
internal fun rememberWatchControls(ui: WatchTogetherViewModel): WatchControls {
    val active by ui.watch.active.collectAsStateWithLifecycle()
    val session by ui.watch.session.collectAsStateWithLifecycle()
    return remember(ui, active, session) {
        WatchControls(session, { ui.participants = it }, if (active == null) ui::start else null)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchInviteSheet(invite: WatchInvite, working: Boolean, onNewInvite: () -> Unit, onDismiss: () -> Unit) {
    val copy = rememberTextCopier()
    var copied by remember(invite) { mutableStateOf(false) }
    val encoded = remember(invite) { invite.encode() }
    val expiry = remember(invite.expiresAtMillis) { clockTime(invite.expiresAtMillis) }
    ModalBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            WatchSheetTitle(Res.string.watch_invite)
            Text(stringResource(Res.string.watch_single_use))
            QrCode(encoded, stringResource(Res.string.watch_invite_qr), Modifier.align(Alignment.CenterHorizontally).widthIn(max = 240.dp).fillMaxWidth())
            Text(stringResource(Res.string.watch_expiry, expiry), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilledTonalButton({
                    copy(encoded)
                    copied = true
                }) { Text(stringResource(if (copied) Res.string.watch_link_copied else Res.string.watch_copy_link)) }
                TextButton(onNewInvite, enabled = !working) { Text(stringResource(Res.string.watch_new_invite)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchParticipantsSheet(
    session: SessionControl,
    active: ActiveWatch,
    working: Boolean,
    onCommand: (Command) -> Unit,
    onNewInvite: (WatchHost) -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val snapshot = state ?: return
    val isHost = snapshot.hostId == session.selfId
    val creator = (active as? ActiveWatch.Hosting)?.host
    var action by remember(session, snapshot.hostId) { mutableStateOf<WatchParticipantAction?>(null) }
    val send = onCommand
    ModalBottomSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
            WatchSheetTitle(Res.string.watch_participants, Modifier.padding(horizontal = Spacing.gutter))
            snapshot.participants.forEach { participant ->
                key(participant.id) {
                    val requested = participant.id in snapshot.controlRequests
                    ListItem(
                        headlineContent = { Text(participant.name) },
                        supportingContent = {
                            Column {
                                if (participant.id == snapshot.hostId) Text(stringResource(Res.string.watch_host_role))
                                Text(readinessText(participant.readiness))
                                if (requested) Text(stringResource(Res.string.watch_control_requested))
                            }
                        },
                        trailingContent = if (isHost && participant.id != session.selfId) {
                            { WatchParticipantMenu(participant, requested, participant.id != snapshot.creatorId, { action = it }, send) }
                        } else {
                            null
                        },
                    )
                }
            }
            if (isHost) {
                SwitchRow(stringResource(Res.string.watch_host_only), checked = snapshot.isHostOnlyPreset) { send(Command.SetHostOnly(it)) }
            } else {
                val requested = session.selfId in snapshot.controlRequests
                TextButton({ send(Command.RequestControl) }, Modifier.padding(horizontal = Spacing.gutter), enabled = !requested) {
                    Text(stringResource(if (requested) Res.string.watch_control_requested else Res.string.watch_request_control))
                }
            }
            if (creator != null) {
                TextButton({ onNewInvite(creator) }, Modifier.padding(horizontal = Spacing.gutter), enabled = !working) {
                    Text(stringResource(Res.string.watch_new_invite))
                }
            }
            TextButton(onEnd, Modifier.align(Alignment.End).padding(horizontal = Spacing.gutter), enabled = !working) {
                Text(stringResource(if (creator != null) Res.string.watch_end else Res.string.watch_leave))
            }
        }
    }
    action?.takeIf { isHost }?.let { WatchParticipantDialog(it, snapshot, { action = null }, send) }
}

@Composable
private fun WatchSheetTitle(title: StringResource, modifier: Modifier = Modifier) {
    Text(stringResource(title), modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun WatchEndConfirmation(request: WatchEndRequest, working: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val title = if (request.quit == null) Res.string.watch_end else Res.string.watch_end_and_quit
    AlertDialog(
        onDismissRequest = onCancel,
        title = { WatchDialogTitle(title) },
        text = { Text(stringResource(Res.string.watch_everyone_leaves)) },
        confirmButton = {
            TextButton(onConfirm, enabled = !working) { Text(stringResource(title)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun readinessText(readiness: Readiness): String = when (readiness) {
    Readiness.Loading -> stringResource(Res.string.watch_loading)

    Readiness.Ready -> stringResource(Res.string.watch_ready)

    Readiness.Buffering -> stringResource(Res.string.watch_buffering)

    is Readiness.Failed -> {
        val reason = when (readiness.reason) {
            LoadFailure.EXTENSION_MISSING -> Res.string.watch_extension_missing
            LoadFailure.NOT_FOUND -> Res.string.watch_not_found
            LoadFailure.REGION_BLOCKED -> Res.string.watch_region_blocked
            LoadFailure.OTHER -> Res.string.watch_other_failure
        }
        stringResource(Res.string.watch_load_failed, stringResource(reason))
    }
}
