package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readBuffer
import io.ktor.utils.io.readFully
import kotlinx.coroutines.test.runTest
import kotlinx.io.readByteArray
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val MIB = 1024 * 1024

class BodyPressureTest {
    private val pressure = BodyPressure()
    private val told = mutableListOf<String>()

    private fun came(bytes: Long) = pressure.came(bytes, pause = { told += "pause" }, resume = { told += "resume" })

    @Test fun theSenderWaitsUntilTheReaderTookMostOfIt() {
        came(MOST_WAITING - 1)
        assertEquals(emptyList(), told)
        came(1)
        // why: what was on its way still arrives after a pause, which must not count as a second one
        came(1)
        assertEquals(listOf("pause"), told)
        pressure.taken(MOST_WAITING - FEW_WAITING)
        assertEquals(listOf("pause"), told)
        pressure.taken(1)
        pressure.taken(FEW_WAITING)
        assertEquals(listOf("pause", "resume"), told)
        came(MOST_WAITING)
        assertEquals(listOf("pause", "resume", "pause"), told)
    }

    @Test fun onlyWhatTheReaderTakesLetsTheSenderGoOn() = runTest {
        val sent = ByteArray(8 * MIB) { it.toByte() }
        came(sent.size.toLong())
        val body = ByteReadChannel(sent).under(pressure, backgroundScope.coroutineContext)
        val start = ByteArray(MIB).also { body.readFully(it) }
        testScheduler.runCurrent()
        assertEquals(listOf("pause"), told)
        assertContentEquals(sent, start + body.readBuffer().readByteArray())
        assertEquals(listOf("pause", "resume"), told)
    }

    @Test fun aBodyThatBreaksOffStaysBroken() = runTest {
        val broken = ByteChannel().apply { cancel(IOException("gone")) }
        val body = broken.under(pressure, backgroundScope.coroutineContext)
        assertFailsWith<IOException> { body.readOrThrow(ByteArray(8)) }
    }
}
