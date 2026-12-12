package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchSessionTest {
    @Test fun hostAndGuestShareOneSessionStateThroughTheTransport() = runBlocking {
        withTimeout(15_000) {
            val hostSide = WatchTogether("Host", System::currentTimeMillis)
            val guestSide = WatchTogether("Guest", System::currentTimeMillis)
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
                guestSession.command(Command.Pause)
                assertEquals(RejectReason.HOST_ONLY, guestSession.rejections.first())

                hostSide.end()
                assertNull(hostSide.session.first { it == null })
                assertNull(guestSide.session.first { it == null })
            } finally {
                guestSide.end()
                hostSide.end()
            }
        }
    }
}
