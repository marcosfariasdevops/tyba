package io.gitlab.marcosfariasdev.tyba.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchGuest
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class WatchNotificationTargetTest {
    @Test
    fun actionMustBelongToTheActiveSession() {
        val guest = WatchGuest(JsseSyncSockets())
        val session = ActiveWatch.Guesting(guest)
        val target = WatchNotificationTarget(session)
        val replacement = ActiveWatch.Guesting(guest)

        assertSame(session, target.match(target.token, session))
        assertNull(target.match(target.token, null))
        assertNull(target.match(target.token, replacement))
        assertNull(target.match(null, session))
        assertNull(target.match("another notification", session))
        assertNotEquals(target.token, WatchNotificationTarget(replacement).token)
    }
}
