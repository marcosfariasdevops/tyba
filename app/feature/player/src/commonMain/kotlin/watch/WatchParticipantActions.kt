package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_decline_control
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_grant_playback
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_make_host
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_manage_participant
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_permission_add_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_permission_change
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_permission_playback
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_permissions
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_permissions_for
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_remove
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_transfer_host_body
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_transfer_host_title
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ControlRequestResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.guestPermissions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

sealed interface WatchParticipantAction {
    val participantId: String

    data class Permissions(override val participantId: String) : WatchParticipantAction
    data class Transfer(override val participantId: String, val requested: Boolean) : WatchParticipantAction
}

@Composable
fun WatchParticipantMenu(
    participant: Participant,
    requested: Boolean,
    canRemove: Boolean,
    onAction: (WatchParticipantAction) -> Unit,
    onCommand: (Command) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val id = participant.id
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(PlayerRes.string.watch_manage_participant, participant.name), { open = true })
        DropdownMenu(open, { open = false }) {
            WatchParticipantMenuItem(PlayerRes.string.watch_permissions) {
                open = false
                onAction(WatchParticipantAction.Permissions(id))
            }
            WatchParticipantMenuItem(PlayerRes.string.watch_make_host) {
                open = false
                onAction(WatchParticipantAction.Transfer(id, requested))
            }
            if (requested) {
                WatchParticipantMenuItem(PlayerRes.string.watch_grant_playback) {
                    open = false
                    onCommand(Command.ResolveControlRequest(id, ControlRequestResolution.GRANT_PLAYBACK))
                }
                WatchParticipantMenuItem(PlayerRes.string.watch_decline_control) {
                    open = false
                    onCommand(Command.ResolveControlRequest(id, ControlRequestResolution.DENY))
                }
            }
            if (canRemove) {
                WatchParticipantMenuItem(PlayerRes.string.watch_remove) {
                    open = false
                    onCommand(Command.RemoveGuest(id))
                }
            }
        }
    }
}

@Composable
private fun WatchParticipantMenuItem(label: StringResource, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

@Composable
fun WatchParticipantDialog(
    action: WatchParticipantAction,
    state: SessionState,
    onDismiss: () -> Unit,
    onCommand: (Command) -> Unit,
) {
    val participant = state.participants.firstOrNull { it.id == action.participantId } ?: return
    val apply = { command: Command ->
        onDismiss()
        onCommand(command)
    }
    when (action) {
        is WatchParticipantAction.Permissions -> WatchPermissionsDialog(state, participant, onDismiss, apply)
        is WatchParticipantAction.Transfer -> WatchTransferDialog(action, participant, onDismiss, apply)
    }
}

@Composable
private fun WatchPermissionsDialog(
    state: SessionState,
    participant: Participant,
    onDismiss: () -> Unit,
    onCommand: (Command) -> Unit,
) {
    var permissions by remember(participant.id) { mutableStateOf(state.guestPermissions(participant.id)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(PlayerRes.string.watch_permissions_for, participant.name), Modifier.semantics { heading() })
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SwitchRow(stringResource(PlayerRes.string.watch_permission_playback), checked = permissions.playback) {
                    permissions = permissions.copy(playback = it)
                }
                SwitchRow(stringResource(PlayerRes.string.watch_permission_change), checked = permissions.changeItem) {
                    permissions = permissions.copy(changeItem = it)
                }
                SwitchRow(stringResource(PlayerRes.string.watch_permission_add_queue), checked = permissions.addToQueue) {
                    permissions = permissions.copy(addToQueue = it)
                }
            }
        },
        confirmButton = {
            TextButton({ onCommand(Command.SetGuestPermissions(participant.id, permissions)) }) {
                Text(stringResource(CoreRes.string.common_save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
private fun WatchTransferDialog(
    action: WatchParticipantAction.Transfer,
    participant: Participant,
    onDismiss: () -> Unit,
    onCommand: (Command) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(PlayerRes.string.watch_transfer_host_title, participant.name), Modifier.semantics { heading() })
        },
        text = { Text(stringResource(PlayerRes.string.watch_transfer_host_body)) },
        confirmButton = {
            TextButton({
                val command = if (action.requested) {
                    Command.ResolveControlRequest(participant.id, ControlRequestResolution.TRANSFER_HOST)
                } else {
                    Command.TransferHost(participant.id)
                }
                onCommand(command)
            }) { Text(stringResource(PlayerRes.string.watch_make_host)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
