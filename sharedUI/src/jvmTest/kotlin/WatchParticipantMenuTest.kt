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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchParticipantAction
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchParticipantDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchParticipantMenu
import kotlin.test.Test
import kotlin.test.assertEquals

// why: opening the menu draws a Material 3 DropdownMenu. The Android compilation of the shared UI links its Android actual (a popup window), which the
// JVM Compose of the Android host run does not have, so this test runs on the JVM only (docs/testing.md)
class WatchParticipantMenuTest {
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
}
