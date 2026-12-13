package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

// why: the expected frames freeze today's watch wire format: a 4-byte big-endian length, then the JSON of the message. The hex was computed outside
// Kotlin with python (struct.pack('>I', len(json)) + json bytes, written out by hand from watchJson's output) so a refactor of the stream code keeps every byte.
class WatchWireFormatsTest {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun watchFrame(m: WatchMessage): String = hex(
        ByteArrayOutputStream().also { DataOutputStream(it).writeWatchFrame(watchJson.encodeToString(WatchMessage.serializer(), m), 1024) }.toByteArray(),
    )

    private fun assertWatchFrame(expected: String, message: WatchMessage) {
        assertEquals(expected, watchFrame(message))
        val read = DataInputStream(expected.chunked(2).map { it.toInt(16).toByte() }.toByteArray().inputStream()).readWatchFrame(1024)
        assertEquals(message, watchJson.decodeFromJsonElement(WatchMessage.serializer(), read))
    }

    @Test fun watchFramesAreABigEndianLengthThenJson() {
        assertWatchFrame("0000002e7b2274797065223a22772d68656c6c6f222c2270726f746f636f6c223a312c226e616d65223a224775657374227d", WatchMessage.Hello(1, "Guest"))
        assertWatchFrame("000000117b2274797065223a22772d70696e67227d", WatchMessage.Ping)
        assertWatchFrame("000000357b2274797065223a22772d61646d6974746564222c22686f73744964223a226831222c22686f73744e616d65223a22486f7374227d", WatchMessage.Admitted("h1", "Host"))
    }
}
