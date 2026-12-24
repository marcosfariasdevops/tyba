package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class DialFailuresTest {
    private val time = TestTimeSource()
    private val failures = DialFailures(time)

    private suspend fun fail(host: String, reason: IOException = IOException("down")) = assertFailsWith<IOException> { failures.recording(host, 443) { throw reason } }

    @Test fun theReasonOfTheLastDialToATargetIsKeptForAMinute() = runTest {
        val reason = ProxyAuthException("login")
        assertSame(reason, fail("A.example", reason))
        assertSame(reason, failures.reason("a.example", 443))
        assertNull(failures.reason("a.example", 80))
        assertNull(failures.reason("b.example", 443))
        time += 60.seconds
        assertNull(failures.reason("a.example", 443))
    }

    @Test fun aLiteralIsTheSameTargetWithOrWithoutBrackets() = runTest {
        fail("::1")
        assertEquals("down", failures.reason("[::1]", 443)?.message)
    }

    @Test fun aSuccessForgetsTheFailure() = runTest {
        fail("a.example")
        assertEquals(1, failures.recording("a.example", 443) { 1 })
        assertNull(failures.reason("a.example", 443))
    }

    @Test fun onlyTheNewestFailuresAreKept() = runTest {
        repeat(33) { fail("h$it.example") }
        assertNull(failures.reason("h0.example", 443))
        assertTrue((1..32).all { failures.reason("h$it.example", 443) != null })
    }

    @Test fun onlyALiteralARequestNamesIsAdmitted() = runTest {
        val literals = NamedLiterals()
        assertTrue(literals.admits("a.example"))
        assertFalse(literals.admits("192.168.1.7"))
        literals.during("192.168.1.7") {
            literals.during("192.168.1.7") { assertTrue(literals.admits("192.168.1.7")) }
            assertTrue(literals.admits("192.168.1.7"))
            assertFalse(literals.admits("192.168.1.8"))
        }
        assertFalse(literals.admits("192.168.1.7"))
        literals.during("[::1]") { assertTrue(literals.admits("0:0:0:0:0:0:0:1")) }
        literals.during("a.example") { assertFalse(literals.admits("::1")) }
    }

    @Test fun aRequestThatFailsNamesItsLiteralNoLonger() = runTest {
        val literals = NamedLiterals()
        assertFailsWith<IOException> { literals.during("::1") { throw IOException("down") } }
        assertFalse(literals.admits("::1"))
    }
}
