package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatBadge
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatBatch
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEmote
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatPart
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatTest {
    private fun chatManifest(minApi: String = "1.9.0", domains: List<String> = listOf("chat.example.org"), userDomains: Boolean = false): Manifest = manifest(domains = domains, minApi = minApi, userDomains = userDomains).copy(capabilities = setOf(Capability.CHAT))

    private val code = """
    globalThis.extension = {
      chat(id) {
        if (id === "bad") return { url: "ws://chat.example.org" };
        if (id === "other") return { url: "wss://other.net" };
        if (id === "off") return { unavailable: "no realtime key" };
        if (id === "empty") return {};
        if (id === "bin") return { url: "wss://chat.example.org/bin", send: ["SEk="], binary: true };
        if (id === "peer") return { url: "wss://peer.example/c" };
        return { url: "wss://chat.example.org/" + id, send: ["HI " + id] };
      },
      chatParse(frames) {
        if (frames.length === 1 && frames[0] === "{}") return {};
        const reply = frames.includes("PING") ? ["PONG"] : [];
        const messages = frames.filter((f) => f !== "PING").map((f) => ({
          id: f, author: "a", color: "#112233", badges: [{ name: "moderator" }],
          parts: [{ text: "hi " }, { emote: { name: "wave", image: "https://example.org/wave.png" } }], timeMillis: 5,
        }));
        return { messages, reply };
      },
    };
    """

    private suspend fun runtime(m: Manifest = chatManifest(), grants: List<String> = emptyList()) = ExtensionRuntime.load(VerifiedExtension(m, code), { error("no http") }, MemoryStore(), grants)

    private fun msg(id: String) = ChatMessage(
        id,
        "a",
        "#112233",
        listOf(ChatBadge("moderator")),
        listOf(ChatPart(text = "hi "), ChatPart(emote = ChatEmote("wave", "https://example.org/wave.png"))),
        5,
    )

    @Test fun apiGate() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
        assertFailsWith<ExtensionRejected> { requireLoadable(chatManifest(minApi = "1.8.0")) }
        requireLoadable(chatManifest(minApi = "1.9.0"))
        val m = lenientJson.decodeFromString<Manifest>("""{"id":"a","name":"A","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":[],"capabilities":["chat"]}""")
        assertEquals(setOf(Capability.CHAT), m.capabilities)
    }

    @Test fun chatUrlRule() {
        val d = listOf("twitch.tv")
        fun ok(u: String) = isAllowedChatUrl(Url(u), d)
        assertTrue(ok("wss://irc-ws.chat.twitch.tv"))
        assertTrue(ok("wss://twitch.tv/x"))
        assertTrue(!ok("ws://irc-ws.chat.twitch.tv"))
        assertTrue(!ok("https://irc-ws.chat.twitch.tv"))
        assertTrue(!ok("wss://eviltwitch.tv"))
        assertTrue(!ok("wss://twitch.tv.evil.com"))
    }

    @Test fun runtimeChat() = runTest {
        runtime().use {
            assertEquals(ChatEndpoint("wss://chat.example.org/lv1", listOf("HI lv1")), it.chat("lv1"))
            assertFailsWith<ChatUrlRejected> { it.chat("bad") }
            assertFailsWith<ChatUrlRejected> { it.chat("other") }
        }
        runtime(chatManifest(domains = emptyList(), userDomains = true), listOf("peer.example")).use {
            assertEquals("wss://peer.example/c", it.chat("peer").url)
        }
    }

    @Test fun runtimeChatParse() = runTest {
        runtime().use {
            assertEquals(ChatBatch(listOf(msg("f1")), listOf("PONG")), it.chatParse(listOf("f1", "PING")))
            assertEquals(ChatBatch(), it.chatParse(listOf("{}")))
        }
    }

    @Test fun nextBatch() = runTest {
        val c = Channel<String>(10)
        listOf("a", "b", "c").forEach { c.trySend(it) }
        c.close()
        assertEquals(listOf("a", "b", "c"), c.nextBatch())
        assertNull(c.nextBatch())
        val d = Channel<String>(10)
        listOf("a", "b", "c").forEach { d.trySend(it) }
        d.close()
        assertEquals(listOf("a", "b"), d.nextBatch(max = 2))
        assertEquals(listOf("c"), d.nextBatch())

        val e = Channel<String>(10)
        e.trySend("a")
        val got = mutableListOf<List<String>?>()
        val job = launch { repeat(2) { got += e.nextBatch(windowMillis = 100) } }
        runCurrent()
        advanceTimeBy(150)
        e.trySend("b")
        runCurrent()
        advanceTimeBy(150)
        job.join()
        assertEquals<List<List<String>?>>(listOf(listOf("a"), listOf("b")), got)
    }

    @Test fun appendChat() {
        val out = appendChat(listOf(msg("1"), msg("2")), listOf(msg("2"), msg("3"), msg("4")), max = 3)
        assertEquals(listOf("2", "3", "4"), out.map { it.id })
    }

    private class Scripted : ChatConnector {
        val urls = mutableListOf<String>()
        val sent = mutableListOf<String>()
        val inboxes = mutableListOf<Channel<String>>()
        val connected = Channel<Unit>(Channel.UNLIMITED)
        var closed = 0
        var failing = false
        override suspend fun connect(url: String): ChatConnection {
            urls += url
            if (failing) error("down")
            val inbox = Channel<String>(100).also {
                inboxes += it
                connected.trySend(Unit)
            }
            return object : ChatConnection {
                override val frames: ReceiveChannel<String> = inbox
                override suspend fun send(frame: String) {
                    sent += frame
                }
                override suspend fun close() {
                    closed++
                }
            }
        }
    }

    @Test fun sessionRuns() = runTest {
        runtime().use { rt ->
            val c = Scripted()
            val flow = chatSession(rt, "lv1", c)
            val events = Channel<ChatEvent>(Channel.UNLIMITED)
            val first = launch { flow.take(4).collect { events.send(it) } }
            assertEquals(ChatEvent.Connecting, events.receive())
            assertEquals(ChatEvent.Connected, events.receive())
            c.connected.receive()
            c.inboxes[0].send("PING")
            c.inboxes[0].send("hello")
            assertEquals(ChatEvent.Messages(listOf(msg("hello"))), events.receive())
            c.inboxes[0].close()
            assertEquals(ChatEvent.Reconnecting(1_000, "connection closed"), events.receive())
            first.join()
            assertEquals(listOf("HI lv1", "PONG"), c.sent)
            assertEquals(1, c.closed)
        }
    }

    @Test fun sessionBinaryEndpointSendsDecodedBytes() = runTest {
        runtime().use { rt ->
            val sent = mutableListOf<ByteArray>()
            val binaryFlags = mutableListOf<Boolean>()
            val inbox = Channel<String>(10).also {
                it.trySend("AAE=")
                it.close()
            }
            val c = object : ChatConnector {
                override suspend fun connect(url: String): ChatConnection = error("text connect used")
                override suspend fun connect(url: String, binary: Boolean): ChatConnection {
                    binaryFlags += binary
                    return object : ChatConnection {
                        override val frames: ReceiveChannel<String> = inbox
                        override suspend fun send(frame: String) = error("text send used")
                        override suspend fun sendBinary(frame: ByteArray) {
                            sent += frame
                        }
                        override suspend fun close() {}
                    }
                }
            }
            chatSession(rt, "bin", c, maxFailures = 0).toList()
            assertEquals(listOf(true), binaryFlags)
            assertEquals(listOf("HI"), sent.map { it.decodeToString() })
        }
    }

    @Test fun textConnectorRefusesBinaryEndpoint() = runTest {
        val text = ChatConnector { error("unused") }
        assertFailsWith<UnsupportedOperationException> { text.connect("wss://x", true) }
    }

    @Test fun sessionReconnectsThenFails() = runTest {
        runtime().use { rt ->
            val c = Scripted().also { it.failing = true }
            val events = chatSession(rt, "lv1", c, maxFailures = 3).toList()
            assertEquals(3, events.count { it is ChatEvent.Reconnecting })
            assertEquals(ChatEvent.Failed("down"), events.last())
            assertEquals(4, c.urls.size)
        }
    }

    @Test fun sessionRejectsBadUrl() = runTest {
        runtime().use { rt ->
            val c = Scripted()
            val events = chatSession(rt, "bad", c).toList()
            assertEquals(2, events.size)
            assertEquals(ChatEvent.Connecting, events[0])
            assertTrue(events[1] is ChatEvent.Failed)
            assertTrue(c.urls.isEmpty())
        }
    }

    @Test fun sessionUnavailable() = runTest {
        runtime().use { rt ->
            val c = Scripted()
            val events = chatSession(rt, "off", c).toList()
            assertEquals(listOf(ChatEvent.Connecting, ChatEvent.Unavailable("no realtime key")), events)
            assertTrue(c.urls.isEmpty())
        }
    }

    @Test fun sessionNeitherUrlNorUnavailableFails() = runTest {
        runtime().use { rt ->
            val events = chatSession(rt, "empty", Scripted()).toList()
            assertTrue(events.last() is ChatEvent.Failed)
        }
    }

    @Test fun cancelClosesConnection() = runTest {
        runtime().use { rt ->
            val c = Scripted()
            val connected = CompletableDeferred<Unit>()
            val job = launch { chatSession(rt, "lv1", c).collect { if (it == ChatEvent.Connected) connected.complete(Unit) } }
            connected.await()
            job.cancel()
            job.join()
            assertEquals(1, c.closed)
        }
    }

    private class OneFrame : ChatConnector {
        var connects = 0
        override suspend fun connect(url: String): ChatConnection {
            connects++
            val inbox = Channel<String>(10).apply {
                trySend("hello")
                close()
            }
            return object : ChatConnection {
                override val frames: ReceiveChannel<String> = inbox
                override suspend fun send(frame: String) {}
                override suspend fun close() {}
            }
        }
    }

    @Test fun aServerThatSendsOneFrameAndClosesStillFails() = runTest {
        runtime().use { rt ->
            val c = OneFrame()
            val events = chatSession(rt, "lv1", c, maxFailures = 3, now = { testScheduler.currentTime }).toList()
            assertEquals(ChatEvent.Failed("connection closed"), events.last())
            assertEquals(4, c.connects)
        }
    }

    @Test fun aConnectionThatStaysUpResetsTheFailureCount() = runTest {
        runtime().use { rt ->
            val c = Scripted()
            val events = mutableListOf<ChatEvent>()
            val job = launch { chatSession(rt, "lv1", c, maxFailures = 1, stableMillis = 5_000, now = { testScheduler.currentTime }).toList(events) }
            repeat(2) { i ->
                while (c.inboxes.size <= i) delay(1)
                delay(5_000)
                c.inboxes[i].close()
            }
            while (c.inboxes.size <= 2) delay(1)
            c.inboxes[2].close()
            job.join()
            assertEquals(3, c.urls.size)
            assertEquals(ChatEvent.Failed("connection closed"), events.last())
        }
    }

    @Test fun anExceptionFromTheCollectorReachesTheCaller() = runBlocking<Unit> {
        val l = Library(testDatabase(), extensionHttp = { error("no http") }, chatConnector = OneFrame())
        val ext = parseUnsignedExtension(lenientJson.encodeToString(chatManifest()).encodeToByteArray(), code.encodeToByteArray())
        l.installUnsigned(ext, approved = setOf("chat.example.org"))
        val e = assertFailsWith<IllegalStateException> { l.chat("test.ext", "lv1").collect { if (it is ChatEvent.Messages) error("collector failed") } }
        assertEquals("collector failed", e.message)
        assertEquals(ChatEvent.Failed("extension not installed: nope"), l.chat("nope", "lv1").toList().single())
    }
}
