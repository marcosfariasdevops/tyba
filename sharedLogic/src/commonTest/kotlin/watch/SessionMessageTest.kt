package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionMessageTest {
    @Test
    fun roundTripsSessionFramesAndUsesSessionDiscriminators() {
        val position = ReaderPosition(1, 2)
        val readiness = listOf(Readiness.Loading, Readiness.Ready, Readiness.Buffering, Readiness.Paused, Readiness.Failed(LoadFailure.EXTENSION_MISSING))
        val commands = listOf(
            Command.Play,
            Command.Pause,
            Command.Seek(850),
            Command.Speed(1.5),
            Command.Page(position),
            Command.Open(watchItem, 600, position),
            Command.SetHostOnly(true),
            Command.SetGuestPermissions("guest", GuestPermissions(playback = true, addToQueue = true)),
            Command.TransferHost("guest"),
            Command.RequestControl,
            Command.ResolveControlRequest("host", ControlRequestResolution.DENY),
            Command.RemoveGuest("host"),
            Command.StartNow,
            Command.SetPauseMakesGuestNotReady(true),
            Command.SetLive(1_500, 30_000),
            Command.SeekLive(0),
            Command.AddToQueue(watchItem),
            Command.SuggestToQueue(watchItem),
            Command.ResolveSuggestion(1, accept = true),
            Command.RemoveQueueEntry(1),
            Command.SetQueueOrder(listOf(1)),
            Command.SetRepeat(SessionRepeat.ITEM),
            Command.SetAutoplay(false),
            Command.PlayEntry(1, autoplay = true),
            Command.Open(watchItem, 100, position, autoplay = true),
        )
        val state = SessionState(
            revision = 2,
            hostId = "guest",
            creatorId = "host",
            hostOnly = true,
            item = watchItem,
            playing = true,
            positionMillis = 300,
            atMillis = 5_000,
            speed = 1.5,
            reader = position,
            controlRequests = setOf("host"),
            pauseMakesGuestNotReady = true,
            countdownEndsAtMillis = 8_000,
            bypassed = setOf("guest"),
            live = true,
            liveEdgeDistanceMillis = 1_500,
            liveWindowMillis = 30_000,
            queue = listOf(SessionQueueEntry(1, watchItem, "host", mapOf("guest" to LoadFailure.NOT_FOUND))),
            currentQueueId = 1,
            suggestions = listOf(QueueSuggestion(2, watchItem.copy(itemId = "next"), "guest", mapOf("host" to null))),
            nextQueueId = 3,
            repeat = SessionRepeat.QUEUE,
            autoplay = false,
            participants = listOf(
                Participant("host", "Host", Readiness.Ready, GuestPermissions(changeItem = true)),
                Participant("guest", "Guest", Readiness.Ready, liveLimited = true),
            ),
        )
        val messages = listOf(
            "s-state" to SessionMessage.State(state),
            "s-reject" to SessionMessage.Reject(RejectReason.HOST_ONLY, 2),
            "s-reject" to SessionMessage.Reject(RejectReason.PERMISSION_DENIED, 2),
            "s-clock-ping" to SessionMessage.ClockPing(10),
            "s-clock-pong" to SessionMessage.ClockPong(10, 20, 21),
            "s-live-status" to SessionMessage.LiveStatus(false),
            "s-probe" to SessionMessage.ProbeResult(1, LoadFailure.NOT_FOUND),
            "s-probe" to SessionMessage.ProbeResult(2, null),
        ) + commands.map { "s-command" to SessionMessage.Propose(it) } +
            readiness.map { "s-ready" to SessionMessage.Ready(it) }
        messages.forEach { (type, message) ->
            val frame = parse(message.toFrame().toString())
            assertEquals(JsonPrimitive(type), frame["type"])
            assertEquals(message, sessionMessageOf(frame))
        }
    }

    @Test
    fun ignoresUnknownTypesAndMalformedFrames() {
        listOf(
            "{}",
            """{"type":"s-unknown"}""",
            """{"type":"pull"}""",
            """{"type":[]}""",
            """{"type":"s-state","state":{"revision":1}}""",
            """{"type":"s-command","command":{"type":"s-seek","positionMillis":[]}}""",
            """{"type":"s-ready","readiness":{"type":"s-future"}}""",
        ).forEach { assertNull(sessionMessageOf(parse(it)), it) }
    }

    @Test
    fun stateIgnoresExtraFieldsAndDefaultsOmittedFields() {
        val message = SessionMessage.State(SessionState(revision = 2, hostId = "host"))
        val frame = parse("""{"type":"s-state","extra":null,"state":{"revision":2,"hostId":"host","extra":[]}}""")
        assertEquals(message, sessionMessageOf(frame))
        assertEquals(JsonPrimitive(false), message.toFrame().getValue("state").jsonObject["playing"])
    }

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
}
