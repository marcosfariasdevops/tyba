package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class WireTest {
    @Test fun aPaceRoundTrips() {
        val pace = Message.Pace(240_000)
        assertEquals(pace, wireJson.decodeFromString(Message.serializer(), wireJson.encodeToString(Message.serializer(), pace)))
    }

    @Test fun aFrameOverTheCapIsRefusedBeforeItIsRead() {
        val header = Buffer().writeInt(MAX_GREETING_FRAME_BYTES + 1)
        assertFailsWith<IllegalArgumentException> { header.readMessage(MAX_GREETING_FRAME_BYTES) }
    }

    @Test fun aHelloFromAnOlderVersionHasNoAppOrPlatform() {
        val old = """{"type":"hello","name":"Phone","dbVersion":24,"protocol":3,"pairing":false}"""
        val hello = wireJson.decodeFromString(Message.serializer(), old) as Message.Hello
        assertNull(hello.app)
        assertNull(hello.platform)
        val pull = wireJson.decodeFromString(Message.serializer(), """{"type":"pull","after":0,"tables":["queue"]}""") as Message.Pull
        assertNull(pull.handoff)
    }

    @Test fun aNewHelloReadsOnAnOlderDecoder() {
        // why: an older version knows only these fields; it ignores the rest, so pairing and sync still work with it
        val older = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val text = wireJson.encodeToString(Message.serializer(), Message.Hello("Desktop", 24, app = "0.14.2", platform = "Fedora Linux 45"))
        val fields = older.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject
        assertEquals("Desktop", (fields["name"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertEquals(24, (fields["dbVersion"] as kotlinx.serialization.json.JsonPrimitive).content.toInt())
    }

    @Test fun aFrameOverTheGreetingCapPassesTheSessionCap() {
        val big = Message.Bye("x".repeat(MAX_GREETING_FRAME_BYTES * 2))
        val bytes = Buffer().also { it.writeMessage(big) }
        assertEquals(big, bytes.readMessage())
    }

    @Test fun aNowFromAnOlderVersionHasNoAge() {
        val now = wireJson.decodeFromString(Message.serializer(), """{"type":"now","state":null}""") as Message.Now
        assertNull(now.ageMillis)
    }

    @Test fun aNowRoundTripsItsAge() {
        val now = Message.Now(null, ageMillis = 42)
        assertEquals(now, wireJson.decodeFromString(Message.serializer(), wireJson.encodeToString(Message.serializer(), now)))
    }
}
