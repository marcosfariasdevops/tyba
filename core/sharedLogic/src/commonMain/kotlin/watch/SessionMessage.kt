package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** A frame exchanged between the host and a guest after admission. */
@Serializable
public sealed interface SessionMessage {
    /** A full authoritative session snapshot. */
    @Serializable
    @SerialName("s-state")
    public data class State(val state: SessionState) : SessionMessage

    /** A guest's proposed change for the host to consider. */
    @Serializable
    @SerialName("s-command")
    public data class Propose(val command: Command) : SessionMessage

    /** A guest's readiness for the current item. */
    @Serializable
    @SerialName("s-ready")
    public data class Ready(val readiness: Readiness) : SessionMessage

    /** The host's reply to the guest whose command it rejected. */
    @Serializable
    @SerialName("s-reject")
    public data class Reject(val reason: RejectReason, val revision: Long) : SessionMessage

    /** A clock sample request, timestamped by the guest at send. */
    @Serializable
    @SerialName("s-clock-ping")
    public data class ClockPing(val t0: Long) : SessionMessage

    /** The host's receipt and send timestamps for the guest's request. */
    @Serializable
    @SerialName("s-clock-pong")
    public data class ClockPong(val t0: Long, val t1: Long, val t2: Long) : SessionMessage

    /** Whether the sender can reach the live distance; false shows it as limited in the participants list. */
    @Serializable
    @SerialName("s-live-status")
    public data class LiveStatus(val reachable: Boolean) : SessionMessage

    /** This participant probed a queue entry or suggestion on its device; null failure means it can load it. */
    @Serializable
    @SerialName("s-probe")
    public data class ProbeResult(val entryId: Long, val failure: LoadFailure? = null) : SessionMessage
}

private val sessionJson = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Encodes this message as a frame for a watch link. */
public fun SessionMessage.toFrame(): JsonObject = sessionJson.encodeToJsonElement(SessionMessage.serializer(), this).jsonObject

/** Decodes a session frame, returning null for unknown or malformed messages. */
public fun sessionMessageOf(frame: JsonObject): SessionMessage? = try {
    sessionJson.decodeFromJsonElement(SessionMessage.serializer(), frame)
} catch (_: IllegalArgumentException) {
    null
}
