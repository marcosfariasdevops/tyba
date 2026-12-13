package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * The seam between the watch together transport and the session on top of it (ADR 0020, docs/watch-together.md). Every frame is one JSON
 * object with a `type`: types that start with `w-` belong to the transport and never reach these links, types that start with `s-` belong
 * to the session. A frame whose type is a device sync message ends the connection; any other unknown type is ignored, so peers of a newer
 * version can add messages.
 */
public const val TRANSPORT_TYPE_PREFIX: String = "w-"
public const val SESSION_TYPE_PREFIX: String = "s-"

/** A participant as the transport knows it: [id] is the fingerprint of the key it made for this session, [name] the name it gave. */
public data class WatchPeer(val id: String, val name: String)

/** What the creating device's transport reports to the session, in order. */
public sealed interface HostEvent {
    /** A guest was admitted (invite, code compared, host accepted). */
    public data class Joined(val peer: WatchPeer) : HostEvent

    /** A guest left, was removed or lost its connection. */
    public data class Left(val id: String) : HostEvent

    /** A session frame from an admitted guest. */
    public data class Frame(val from: String, val frame: JsonObject) : HostEvent
}

/** The creating device's side of an open session. */
public interface HostLink {
    /** This device's participant id. */
    public val selfId: String

    /** Collected once; completes when the session ends. */
    public val events: Flow<HostEvent>

    /** Disconnects an admitted guest and reports its departure. */
    public fun remove(id: String)

    /** Sends to one admitted guest; does nothing when it is gone. */
    public suspend fun send(to: String, frame: JsonObject)

    /** Sends to every admitted guest. */
    public suspend fun broadcast(frame: JsonObject)
}

/** A guest's side of a session it joined. */
public interface GuestLink {
    public val selfId: String

    /** The creating device's participant id. */
    public val hostId: String

    /** Session frames from the creating device; collected once, completes when the connection ends. */
    public val frames: Flow<JsonObject>

    /** Throws an IOException once the connection has ended. */
    public suspend fun send(frame: JsonObject)
}
