package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.JoinState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_compare
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_connecting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_declined
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_invite_refused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_too_old_there
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.watch_waiting_for_host
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchMessage
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.parseWatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchJoinMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchTogetherUiTest {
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
