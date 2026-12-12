package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ControlRequestResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_compare
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_connecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_declined
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_there
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_waiting_for_host
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchTogetherUiTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aControlRequestCanGrantPlaybackOrConfirmATransferFromTheParticipantsMenu() = runDesktopComposeUiTest(800, 600) {
        val guest = Participant("guest", "Guest", Readiness.Ready)
        val state = SessionState(1, "host", participants = listOf(guest), controlRequests = setOf(guest.id))
        val commands = mutableListOf<Command>()
        var action by mutableStateOf<WatchParticipantAction?>(null)
        val send: (Command) -> Unit = { commands += it }
        setContent {
            MaterialTheme {
                WatchParticipantMenu(guest, requested = true, canRemove = true, { action = it }, send)
                action?.let { WatchParticipantDialog(it, state, { action = null }, send) }
            }
        }

        onNodeWithContentDescription("Manage Guest").performClick()
        onNodeWithText("Grant playback control").performClick()
        runOnIdle {
            assertEquals<List<Command>>(listOf(Command.ResolveControlRequest(guest.id, ControlRequestResolution.GRANT_PLAYBACK)), commands)
        }
        onNodeWithContentDescription("Manage Guest").performClick()
        onNodeWithText("Make host").performClick()
        onNodeWithText("Make Guest the host?").assertExists()
        onNodeWithText("Make host").performClick()
        runOnIdle {
            assertEquals(Command.ResolveControlRequest(guest.id, ControlRequestResolution.TRANSFER_HOST), commands.last())
        }
    }

    @Test
    fun aPastedOrScannedInvitePreservesTheNameForConfirmation() {
        val invite = WatchInvite("a".repeat(64), "A".repeat(22), 42L, "Alice & Bob", listOf("localhost:47111"))
        assertEquals(invite, parseWatchInvite("  ${invite.encode()}\n"))
    }

    @Test
    fun invalidLinksCannotReachConfirmation() {
        assertNull(parseWatchInvite("tyba://pair?n=Alice"))
        assertNull(parseWatchInvite("tyba://watch?n=Alice"))
        assertNull(parseWatchInvite(""))
    }

    @Test
    fun joiningMessagesUseTheHostAndAddressFromTheRightStep() {
        assertEquals(WatchMessage(Res.string.watch_connecting), watchJoinMessage(JoinState.Connecting("host"), "Alice"))
        assertEquals(WatchMessage(Res.string.watch_compare, listOf("Verified Alice")), watchJoinMessage(JoinState.Compare("123456", "Verified Alice"), "Alice"))
        assertEquals(WatchMessage(Res.string.watch_waiting_for_host, listOf("Alice")), watchJoinMessage(JoinState.Waiting, "Alice"))
    }

    @Test
    fun aFailedJoinExplainsTheRefusalOrWhoNeedsToUpdate() {
        assertEquals(WatchMessage(Res.string.watch_declined), watchJoinMessage(JoinState.Ended(WatchEnd.DECLINED), "Alice"))
        assertEquals(WatchMessage(Res.string.watch_invite_refused), watchJoinMessage(JoinState.Ended(WatchEnd.INVITE_REFUSED), "Alice"))
        assertEquals(WatchMessage(Res.string.watch_too_old_here), watchJoinMessage(JoinState.Ended(WatchEnd.TOO_OLD_HERE), "Alice"))
        assertEquals(WatchMessage(Res.string.watch_too_old_there, listOf("Alice")), watchJoinMessage(JoinState.Ended(WatchEnd.TOO_OLD_THERE), "Alice"))
    }
}
