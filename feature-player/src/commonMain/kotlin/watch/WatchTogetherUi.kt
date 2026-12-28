package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_accept
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_ask
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_buffering
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_codes_differ
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_codes_match
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_compare
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_connecting
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_connection_lost
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_continue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_control_requested
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_copy_link
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_decline
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_declined
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_end
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_end_and_quit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_everyone_leaves
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_expiry
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_extension_missing
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_full
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_guest_pause_not_ready
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_host_ended
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_host_only
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_host_role
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_invalid_link
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_invite
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_invite_link
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_invite_qr
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_invite_refused
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_join
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_join_ends_current
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_join_request
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_join_title
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_leave
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_left
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_link_copied
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_live_unreachable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_load_failed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_loading
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_mismatch
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_new_invite
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_not_found
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_other_failure
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_participants
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_paused
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_queue_button
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_ready
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_region_blocked
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_removed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_request_control
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_single_use
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_start_now
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_timed_out
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_too_old_here
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_too_old_there
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_unavailable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_unreachable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_waiting_for_host
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_wrong_host
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.holdingFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.isHostOnlyPreset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQrScanner
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrCode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.pair_scan
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

fun parseWatchInvite(link: String): WatchInvite? = WatchInvite.parse(link)

data class WatchMessage(val resource: StringResource, val arguments: List<String> = emptyList()) {
    @Composable
    fun text(): String = when (arguments.size) {
        0 -> stringResource(resource)
        1 -> stringResource(resource, arguments[0])
        else -> stringResource(resource, arguments[0], arguments[1])
    }

    // why: getString resolves the message outside composition, without spreading the argument list's array
    suspend fun noticeText(): String = when (arguments.size) {
        0 -> getString(resource)
        1 -> getString(resource, arguments[0])
        else -> getString(resource, arguments[0], arguments[1])
    }
}

fun watchJoinMessage(state: JoinState, host: String): WatchMessage? = when (state) {
    is JoinState.Connecting -> WatchMessage(PlayerRes.string.watch_connecting)

    is JoinState.Compare -> WatchMessage(PlayerRes.string.watch_compare, listOf(state.hostName))

    JoinState.Waiting -> WatchMessage(PlayerRes.string.watch_waiting_for_host, listOf(host))

    is JoinState.Joined -> null

    is JoinState.Ended -> when (state.reason) {
        WatchEnd.UNREACHABLE -> WatchMessage(PlayerRes.string.watch_unreachable)
        WatchEnd.WRONG_HOST -> WatchMessage(PlayerRes.string.watch_wrong_host)
        WatchEnd.INVITE_REFUSED -> WatchMessage(PlayerRes.string.watch_invite_refused)
        WatchEnd.DECLINED -> WatchMessage(PlayerRes.string.watch_declined)
        WatchEnd.MISMATCH -> WatchMessage(PlayerRes.string.watch_mismatch)
        WatchEnd.TIMEOUT -> WatchMessage(PlayerRes.string.watch_timed_out)
        WatchEnd.TOO_OLD_HERE -> WatchMessage(PlayerRes.string.watch_too_old_here)
        WatchEnd.TOO_OLD_THERE -> WatchMessage(PlayerRes.string.watch_too_old_there, listOf(host))
        WatchEnd.FULL -> WatchMessage(PlayerRes.string.watch_full)
        WatchEnd.REMOVED -> WatchMessage(PlayerRes.string.watch_removed)
        WatchEnd.HOST_ENDED -> WatchMessage(PlayerRes.string.watch_host_ended)
        WatchEnd.CONNECTION_LOST -> WatchMessage(PlayerRes.string.watch_connection_lost)
        WatchEnd.LEFT -> WatchMessage(PlayerRes.string.watch_left)
    }
}

@Composable
fun WatchNotices(ui: WatchTogetherViewModel, notices: Notices) {
    LaunchedEffect(ui, notices) {
        ui.messages.collect { message ->
            notices.show(message.noticeText())
        }
    }
}

@Composable
fun WatchTogetherUi(ui: WatchTogetherViewModel, session: SessionControl?, playing: NowPlaying?) {
    val active by ui.watch.active.collectAsStateWithLifecycle()
    val state by ui.uiState.collectAsStateWithLifecycle()
    val host = (active as? ActiveWatch.Hosting)?.host
    val requests = host?.requests?.collectAsStateWithLifecycle()?.value.orEmpty()
    DisposableEffect(active, session) {
        val current = ui.uiState.value
        if (current.invitation?.first !== host) ui.closeInvite()
        if (current.participants !== session) ui.closeParticipants()
        if (current.queueOpen && (active == null || session == null)) ui.closeQueue()
        if (current.ending?.active !== active) ui.cancelEnd()
        onDispose {}
    }

    val link = state.link
    val join = state.joining
    val ending = state.ending?.takeIf { it.active === active }
    when {
        ending != null -> WatchEndConfirmation(ending, state.working, { ui.confirmEnd(ending) }, ui::cancelEnd)

        link != null -> WatchLinkConfirmation(link, active, state.working, ui::join) { ui.setLink(null) }

        state.enteringLink -> WatchLinkEntry({ ui.setLink(it) }) { ui.setEnteringLink(false) }

        join != null -> key(join) { WatchJoinDialog(join, { ui.leaveJoin(join) }) { ui.clearJoining(join) } }

        host != null && requests.isNotEmpty() -> WatchRequestDialog(host, requests.first())

        else -> {
            state.invitation?.takeIf { it.first === host }?.let { (owner, invite) ->
                WatchInviteSheet(invite, state.working, { ui.newInvite(owner) }, ui::closeInvite)
            }
            val current = active
            if (current != null && session != null && session === state.participants) {
                WatchParticipantsSheet(
                    session,
                    (current as? ActiveWatch.Hosting)?.host,
                    state.working,
                    onCommand = { command -> ui.command(session, command) },
                    onQueue = ui::openQueue,
                    onNewInvite = ui::newInvite,
                    onEnd = { ui.requestEnd(current) },
                    onDismiss = ui::closeParticipants,
                )
            }
            if (session != null && state.queueOpen) {
                WatchQueueSheet(session, playing, onDismiss = ui::closeQueue) { command ->
                    ui.command(session, command)
                }
            }
        }
    }
}

/** Settings › Devices, sync & backup's row that asks for a Watch together link to join, through [onJoin]. Not [enabled], it says the platform has no Watch together. */
@Composable
fun WatchJoinRow(onJoin: () -> Unit, enabled: Boolean = true) {
    SettingRow(
        stringResource(PlayerRes.string.watch_join_title),
        if (enabled) null else stringResource(PlayerRes.string.watch_unavailable),
        onClick = onJoin,
        enabled = enabled,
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
        title = { WatchDialogTitle(PlayerRes.string.watch_join_title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    text,
                    {
                        text = it
                        invalid = false
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(PlayerRes.string.watch_invite_link)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(PlayerRes.string.watch_invalid_link)) }) else null,
                )
                scanner?.let {
                    TextButton({
                        close()
                        it.scanWatch()
                    }) { Text(stringResource(CoreRes.string.pair_scan)) }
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
            }, enabled = text.isNotBlank()) { Text(stringResource(PlayerRes.string.watch_continue)) }
        },
        dismissButton = { TextButton(close) { Text(stringResource(CoreRes.string.common_cancel)) } },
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
                WatchDialogTitle(PlayerRes.string.watch_invalid_link)
            } else {
                Text(stringResource(PlayerRes.string.watch_ask, invite.hostName), Modifier.semantics { heading() })
            }
        },
        text = if (invite != null && active != null) {
            { Text(stringResource(if (active is ActiveWatch.Hosting) PlayerRes.string.watch_everyone_leaves else PlayerRes.string.watch_join_ends_current)) }
        } else {
            null
        },
        confirmButton = {
            if (invite == null) {
                TextButton(close) { Text(stringResource(CoreRes.string.common_close)) }
            } else {
                FilledTonalButton({ onJoin(invite) }, enabled = !working) { Text(stringResource(PlayerRes.string.watch_join)) }
            }
        },
        dismissButton = if (invite == null) null else ({ TextButton(close, enabled = !working) { Text(stringResource(CoreRes.string.common_cancel)) } }),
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
        title = { WatchDialogTitle(PlayerRes.string.watch_join_title) },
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
                }, enabled = !sent) { Text(stringResource(PlayerRes.string.watch_codes_match)) }
            } else {
                TextButton(close) { Text(stringResource(if (state is JoinState.Ended) CoreRes.string.common_close else CoreRes.string.common_cancel)) }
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
                    }, enabled = !sent) { Text(stringResource(PlayerRes.string.watch_codes_differ)) }
                }
                )
        },
    )
}

@Composable
private fun WatchRequestDialog(host: WatchHost, request: JoinRequest) {
    AlertDialog(
        onDismissRequest = { host.decline(request.id) },
        title = { WatchDialogTitle(PlayerRes.string.watch_join_request) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(PlayerRes.string.watch_compare, request.name))
                WatchCode(request.code)
            }
        },
        confirmButton = { FilledTonalButton({ host.accept(request.id) }) { Text(stringResource(PlayerRes.string.watch_accept)) } },
        dismissButton = { TextButton({ host.decline(request.id) }) { Text(stringResource(PlayerRes.string.watch_decline)) } },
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

/** [WatchControls] over [ui]: its running session, and a start only while none is active and the platform has Watch together. */
@Composable
fun rememberWatchControls(ui: WatchTogetherViewModel): WatchControls {
    val active by ui.watch.active.collectAsStateWithLifecycle()
    val session by ui.watch.session.collectAsStateWithLifecycle()
    return remember(ui, active, session) {
        WatchControls(session, ui::showParticipants, if (active == null && ui.watch.available) ui::start else null)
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
            WatchSheetTitle(PlayerRes.string.watch_invite)
            Text(stringResource(PlayerRes.string.watch_single_use))
            QrCode(encoded, stringResource(PlayerRes.string.watch_invite_qr), Modifier.align(Alignment.CenterHorizontally).widthIn(max = 240.dp).fillMaxWidth())
            Text(stringResource(PlayerRes.string.watch_expiry, expiry), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilledTonalButton({
                    copy(encoded)
                    copied = true
                }) { Text(stringResource(if (copied) PlayerRes.string.watch_link_copied else PlayerRes.string.watch_copy_link)) }
                TextButton(onNewInvite, enabled = !working) { Text(stringResource(PlayerRes.string.watch_new_invite)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchParticipantsSheet(
    session: SessionControl,
    creator: WatchHost?,
    working: Boolean,
    onCommand: (Command) -> Unit,
    onQueue: () -> Unit,
    onNewInvite: (WatchHost) -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val state by session.state.collectAsStateWithLifecycle()
    val snapshot = state ?: return
    val isHost = snapshot.hostId == session.selfId
    var action by remember(session, snapshot.hostId) { mutableStateOf<WatchParticipantAction?>(null) }
    val send = onCommand
    ModalBottomSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xl)) {
            WatchSheetTitle(PlayerRes.string.watch_participants, Modifier.padding(horizontal = Spacing.gutter))
            snapshot.participants.forEach { participant ->
                key(participant.id) {
                    val requested = participant.id in snapshot.controlRequests
                    ListItem(
                        headlineContent = { Text(participant.name) },
                        supportingContent = {
                            Column {
                                if (participant.id == snapshot.hostId) Text(stringResource(PlayerRes.string.watch_host_role))
                                Text(readinessText(participant.readiness))
                                if (participant.liveLimited) {
                                    Text(
                                        stringResource(PlayerRes.string.watch_live_unreachable),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (requested) Text(stringResource(PlayerRes.string.watch_control_requested))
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
                SwitchRow(stringResource(PlayerRes.string.watch_host_only), checked = snapshot.isHostOnlyPreset) { send(Command.SetHostOnly(it)) }
                SwitchRow(stringResource(PlayerRes.string.watch_guest_pause_not_ready), checked = snapshot.pauseMakesGuestNotReady) {
                    send(Command.SetPauseMakesGuestNotReady(it))
                }
                if (snapshot.holdingFor.isNotEmpty()) {
                    TextButton({ send(Command.StartNow) }, Modifier.padding(horizontal = Spacing.gutter)) {
                        Text(stringResource(PlayerRes.string.watch_start_now))
                    }
                }
            } else {
                val requested = session.selfId in snapshot.controlRequests
                TextButton({ send(Command.RequestControl) }, Modifier.padding(horizontal = Spacing.gutter), enabled = !requested) {
                    Text(stringResource(if (requested) PlayerRes.string.watch_control_requested else PlayerRes.string.watch_request_control))
                }
            }
            TextButton(onQueue, Modifier.padding(horizontal = Spacing.gutter)) {
                Text(stringResource(PlayerRes.string.watch_queue_button))
            }
            if (creator != null) {
                TextButton({ onNewInvite(creator) }, Modifier.padding(horizontal = Spacing.gutter), enabled = !working) {
                    Text(stringResource(PlayerRes.string.watch_new_invite))
                }
            }
            TextButton(onEnd, Modifier.align(Alignment.End).padding(horizontal = Spacing.gutter), enabled = !working) {
                Text(stringResource(if (creator != null) PlayerRes.string.watch_end else PlayerRes.string.watch_leave))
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
    val title = if (request.quit == null) PlayerRes.string.watch_end else PlayerRes.string.watch_end_and_quit
    AlertDialog(
        onDismissRequest = onCancel,
        title = { WatchDialogTitle(title) },
        text = { Text(stringResource(PlayerRes.string.watch_everyone_leaves)) },
        confirmButton = {
            TextButton(onConfirm, enabled = !working) { Text(stringResource(title)) }
        },
        dismissButton = { TextButton(onCancel) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
private fun readinessText(readiness: Readiness): String = when (readiness) {
    Readiness.Loading -> stringResource(PlayerRes.string.watch_loading)

    Readiness.Ready -> stringResource(PlayerRes.string.watch_ready)

    Readiness.Buffering -> stringResource(PlayerRes.string.watch_buffering)

    Readiness.Paused -> stringResource(PlayerRes.string.watch_paused)

    is Readiness.Failed -> {
        val reason = when (readiness.reason) {
            LoadFailure.EXTENSION_MISSING -> PlayerRes.string.watch_extension_missing
            LoadFailure.NOT_FOUND -> PlayerRes.string.watch_not_found
            LoadFailure.REGION_BLOCKED -> PlayerRes.string.watch_region_blocked
            LoadFailure.OTHER -> PlayerRes.string.watch_other_failure
        }
        stringResource(PlayerRes.string.watch_load_failed, stringResource(reason))
    }
}
