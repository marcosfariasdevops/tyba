package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class WatchChromeTest : UiTest() {
    @Test
    fun theChipCountsThreeTwoOneOnTheSharedClockThenDisappearsAndOpensParticipants() = runComposeUiTest(800, 600) {
        var now = 1_000L
        val session = FakeSessionControl("host") { now }
        val initial = SessionState(
            revision = 1,
            hostId = "host",
            item = WireItem("s", "i", ContentType.VIDEO, "Video", "https://example.org/v"),
            playing = true,
            positionMillis = 0,
            atMillis = 4_000,
            countdownEndsAtMillis = 4_000,
            participants = listOf(Participant("host", "Host", Readiness.Ready)),
        )
        session.state.value = initial
        var opened = 0
        setContent {
            MaterialTheme {
                WatchSessionChip(WatchControls(session, { opened++ }, null))
            }
        }
        onNodeWithTag("watch-countdown").assertIsDisplayed()
        onNodeWithText("3").assertIsDisplayed()

        runOnIdle {
            now = 2_000L
            session.state.value = initial.copy(revision = 2)
        }
        waitForIdle()
        onNodeWithText("2").assertIsDisplayed()
        runOnIdle {
            now = 3_000L
            session.state.value = initial.copy(revision = 3)
        }
        waitForIdle()
        onNodeWithText("1").assertIsDisplayed()
        onNodeWithTag("watch-countdown").performClick()
        runOnIdle { assertEquals(1, opened) }

        runOnIdle {
            now = 4_000L
            session.state.value = initial.copy(revision = 4)
        }
        waitForIdle()
        onNodeWithTag("watch-countdown").assertDoesNotExist()
        onNodeWithText("Watching with 0").assertIsDisplayed()
    }

    @Test
    fun liveLimitedWarningShowsOnTheChipAndParticipantSheet() = runComposeUiTest(800, 900) {
        val session = FakeSessionControl("host") { 1_000L }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = WireItem("s", "i", ContentType.LIVE, "Live", "https://example.org/live"),
            playing = true,
            participants = listOf(
                Participant("host", "Host", Readiness.Ready, liveLimited = true),
                Participant("guest", "Guest", Readiness.Ready, liveLimited = true),
            ),
        )
        setContent {
            MaterialTheme {
                WatchSessionChip(WatchControls(session, {}, null))
            }
        }
        onNodeWithText("Can’t reach the shared live position").assertIsDisplayed()
    }

    @Test
    fun theParticipantSheetShowsWhichGuestCannotReachTheLivePosition() = runComposeUiTest(800, 900) {
        val session = FakeSessionControl("host") { 1_000L }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = WireItem("s", "i", ContentType.LIVE, "Live", "https://example.org/live"),
            playing = true,
            participants = listOf(
                Participant("host", "Host", Readiness.Ready),
                Participant("guest", "Guest", Readiness.Ready, liveLimited = true),
            ),
        )
        setContent {
            MaterialTheme {
                WatchParticipantsSheet(
                    session = session,
                    creator = null,
                    working = false,
                    onCommand = {},
                    onQueue = {},
                    onNewInvite = {},
                    onEnd = {},
                    onDismiss = {},
                )
            }
        }
        onNodeWithText("Can’t reach the live position").assertIsDisplayed()
    }

    @Test
    fun hostStartNowAndGuestPauseSwitchSendTheirCommands() = runComposeUiTest(800, 900) {
        val session = FakeSessionControl("host") { 1_000L }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = WireItem("s", "i", ContentType.VIDEO, "Video", "https://example.org/v"),
            playing = true,
            stalled = true,
            positionMillis = 1_000,
            atMillis = 1_000,
            pauseMakesGuestNotReady = true,
            participants = listOf(
                Participant("host", "Host", Readiness.Ready),
                Participant("guest", "Guest", Readiness.Paused),
            ),
        )
        val commands = mutableListOf<Command>()
        setContent {
            MaterialTheme {
                WatchParticipantsSheet(
                    session = session,
                    creator = null,
                    working = false,
                    onCommand = { commands += it },
                    onQueue = {},
                    onNewInvite = {},
                    onEnd = {},
                    onDismiss = {},
                )
            }
        }
        onNodeWithText("Paused").assertIsDisplayed()
        onNodeWithText("Start now").assertIsDisplayed().performClick()
        runOnIdle { assertEquals(Command.StartNow, commands.last()) }
        onNode(hasText("Guest pause only marks them not ready") and hasClickAction()).performClick()
        runOnIdle { assertEquals(Command.SetPauseMakesGuestNotReady(false), commands.last()) }
    }
}
