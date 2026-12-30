package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.wallClockMillis
import io.gitlab.marcosfariasdev.tyba.testing.platformSyncSockets
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchSessionTest {
    @Test fun closingAnActiveGuestEndsItsSessionWithoutCallingEnd() = runBlocking {
        withTimeout(15_000) {
            val hostSide = WatchTogether("Host", ::wallClockMillis, platformSyncSockets())
            val guestSide = WatchTogether("Guest", ::wallClockMillis, platformSyncSockets())
            try {
                val host = hostSide.host()
                val invite = host.invite().copy(addresses = listOf("127.0.0.1:${host.port.value}"))
                val guest = guestSide.join(invite, "Guest")
                guest.state.filterIsInstance<JoinState.Compare>().first()
                guest.confirm(true)
                host.accept(host.requests.first { it.isNotEmpty() }.single().id)
                guestSide.session.filterNotNull().first()
                guestSide.close()
                assertNull(guestSide.active.value)
                assertEquals(JoinState.Ended(WatchEnd.LEFT), guest.state.value)
            } finally {
                withContext(NonCancellable) {
                    guestSide.close()
                    hostSide.close()
                }
            }
        }
    }

    @Test fun hostAndGuestShareOneSessionStateThroughTheTransport() = runBlocking {
        withTimeout(15_000) {
            val hostSide = WatchTogether("Host", ::wallClockMillis, platformSyncSockets())
            val guestSide = WatchTogether("Guest", ::wallClockMillis, platformSyncSockets())
            try {
                val host = hostSide.host()
                val hostSession = hostSide.session.filterNotNull().first()
                assertTrue(hostSession.isHost)
                val invite = host.invite().copy(addresses = listOf("127.0.0.1:${host.port.value}"))
                val guest = guestSide.join(invite, "Guest")
                guest.state.filterIsInstance<JoinState.Compare>().first()
                guest.confirm(true)
                host.accept(host.requests.first { it.isNotEmpty() }.single().id)
                val guestSession = guestSide.session.filterNotNull().first()
                assertFalse(guestSession.isHost)

                hostSession.command(Command.Open(watchItem))
                guestSession.state.first { it?.item == watchItem }
                guestSession.command(Command.Play)
                hostSession.state.first { it?.playing == true }
                guestSession.ready(Readiness.Ready)
                hostSession.state.first { s -> s?.participants?.any { it.id == guestSession.selfId && it.readiness == Readiness.Ready } == true }

                hostSession.command(Command.SetHostOnly(true))
                guestSession.state.first { it?.hostOnly == true }
                // why: rejections keeps no replay, so the collector must subscribe before the command or a fast reject is lost
                val rejection = async(start = CoroutineStart.UNDISPATCHED) { guestSession.rejections.first() }
                guestSession.command(Command.Pause)
                assertEquals(RejectReason.HOST_ONLY, rejection.await())

                hostSide.end()
                assertNull(hostSide.session.first { it == null })
                assertNull(guestSide.session.first { it == null })
            } finally {
                // why: a cancelled caller would rethrow the timeout from end() and hide the wait that actually timed out
                withContext(NonCancellable) {
                    guestSide.end()
                    hostSide.end()
                }
            }
        }
    }
}
