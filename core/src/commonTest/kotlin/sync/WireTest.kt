package io.gitlab.marcosfariasdev.tyba.core.sync

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WireTest {
    @Test fun aFrameOverTheCapIsRefusedBeforeItIsRead() {
        val header = ByteArrayOutputStream().also { DataOutputStream(it).writeInt(MAX_GREETING_FRAME_BYTES + 1) }.toByteArray()
        assertFailsWith<IllegalArgumentException> { DataInputStream(header.inputStream()).readMessage(MAX_GREETING_FRAME_BYTES) }
    }

    @Test fun aFrameOverTheGreetingCapPassesTheSessionCap() {
        val big = Message.Bye("x".repeat(MAX_GREETING_FRAME_BYTES * 2))
        val bytes = ByteArrayOutputStream().also { DataOutputStream(it).writeMessage(big) }.toByteArray()
        assertEquals(big, DataInputStream(bytes.inputStream()).readMessage())
    }
}
