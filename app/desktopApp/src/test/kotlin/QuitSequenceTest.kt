package io.gitlab.marcosfariasdev.tyba.desktop

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuitSequenceTest {
    private class Session(val hosting: Boolean)

    private var active: Session? = null
    private val asked = mutableListOf<Session>()
    private val ended = mutableListOf<Session>()
    private var exits = 0
    private var onEnd: suspend (Session) -> Unit = {}

    private val quit = QuitSequence(
        active = { active },
        ask = { s -> s.hosting.also { if (it) asked += s } },
        end = { s ->
            ended += s
            onEnd(s)
        },
        exit = { exits++ },
    )

    @Test fun withNoSessionItExitsAtOnce() = runTest {
        quit.quit()
        assertTrue(asked.isEmpty())
        assertTrue(ended.isEmpty())
        assertEquals(1, exits)
    }

    @Test fun aGuestSessionEndsAndThenTheAppExits() = runTest {
        val guest = Session(hosting = false).also { active = it }
        onEnd = { active = null }
        quit.quit()
        assertEquals(listOf(guest), ended)
        assertEquals(1, exits)
    }

    @Test fun aHostIsAskedFirstAndExitsOnlyOnceConfirmed() = runTest {
        val host = Session(hosting = true).also { active = it }
        quit.quit()
        assertEquals(listOf(host), asked)
        assertEquals(0, exits)
        quit.finish(host)
        assertEquals(listOf(host), ended)
        assertEquals(1, exits)
    }

    @Test fun aConfirmationForASessionThatIsNoLongerActiveDoesNothing() = runTest {
        val host = Session(hosting = true).also { active = it }
        quit.quit()
        active = Session(hosting = true)
        quit.finish(host)
        assertTrue(ended.isEmpty())
        assertEquals(0, exits)
    }

    @Test fun aSecondConfirmationWhileTheFirstRunsIsIgnored() = runTest {
        val host = Session(hosting = true).also { active = it }
        // why: a second confirmation (another click) arriving while the first one sends its goodbye
        onEnd = { s -> quit.finish(s) }
        quit.finish(host)
        assertEquals(listOf(host), ended)
        assertEquals(1, exits)
    }

    @Test fun aSessionReplacedDuringTheGoodbyeKeepsTheAppOpenAndALaterQuitStillWorks() = runTest {
        val host = Session(hosting = true).also { active = it }
        val next = Session(hosting = false)
        onEnd = { s -> if (s === host) active = next else active = null }
        quit.finish(host)
        assertEquals(0, exits)
        quit.quit()
        assertEquals(listOf(host, next), ended)
        assertEquals(1, exits)
    }
}
