package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.withoutTorrentLink
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource
import okio.EOFException

/** 2: the pull names the tables the receiver takes and those it wants in full (ADR 0007). 3: tunnels and relay offers (ADR 0007). 4: pace (docs/sync.md). */
public const val SYNC_PROTOCOL: Int = 4
internal const val MAX_FRAME_BYTES: Int = 32 * 1024 * 1024

/** The largest frame read before the peer is admitted (hellos, pairing): a stranger cannot make this device hold a big buffer. */
internal const val MAX_GREETING_FRAME_BYTES: Int = 16 * 1024

/** One frame of the sync protocol: a 4-byte length, then this as JSON. */
@Serializable
public sealed interface Message {
    /**
     * First frame both ways. [pairing]: the sender wants to pair, not sync. [app]: the sender's tyba version; [platform]: its system,
     * as "Android 16 · Google Pixel 8"; both null from a version before they were sent, which also ignores them.
     */
    @Serializable
    @SerialName("hello")
    public data class Hello(
        val name: String,
        val dbVersion: Int,
        val protocol: Int = SYNC_PROTOCOL,
        val pairing: Boolean = false,
        val app: String? = null,
        val platform: String? = null,
    ) : Message

    /**
     * Send me your changes of [tables] after [after], and those of [full] from the start. [handoff]: whether the sender takes now-playing; null from an older version.
     * [fullFrom]: per table, the last `seq` of that table's full pull this side already stored; the sender starts each table after it.
     */
    @Serializable
    @SerialName("pull")
    public data class Pull(
        val after: Long,
        val tables: List<String>,
        val full: List<String> = emptyList(),
        val handoff: Boolean? = null,
        val fullFrom: Map<String, Long> = emptyMap(),
    ) : Message

    /**
     * A page of changes; [more]: further pages follow; each page is applied on its own.
     * [remaining]: how many changes the pages still to come of this batch carry, for a progress bar.
     * [fullTable]: set on a full-pull page, the one table it carries.
     */
    @Serializable
    @SerialName("changes")
    public data class Changes(val changes: List<Change>, val more: Boolean, val upTo: Long, val remaining: Long = 0, val fullTable: String? = null) : Message

    /**
     * What the sender plays. [ageMillis]: how long before sending [RemotePlayback.atMillis] was, on the sender's clock; the receiver dates
     * the playback that long before its own now. Null from a version before it was sent: the receiver dates it on arrival.
     */
    @Serializable
    @SerialName("now")
    public data class Now(val state: RemotePlayback?, val ageMillis: Long? = null) : Message

    @Serializable
    @SerialName("commit")
    public data class Commit(val hash: String) : Message

    @Serializable
    @SerialName("nonce")
    public data class Nonce(val nonce: String) : Message

    @Serializable
    @SerialName("reveal")
    public data class Reveal(val nonce: String) : Message

    /** The user's answer to "do the codes match?". */
    @Serializable
    @SerialName("confirm")
    public data class Confirm(val accepted: Boolean) : Message

    /** How often the sender pings from now on; the receiver waits [readTimeoutFor] that long before it gives the connection up. */
    @Serializable
    @SerialName("pace")
    public data class Pace(val pingEveryMillis: Long) : Message

    /** Keeps an idle connection's read timeout from firing; a peer silent for longer is gone. */
    @Serializable
    @SerialName("ping")
    public data object Ping : Message

    /**
     * Sent instead of the sender's hello on a new connection: open a byte tunnel to [host]:[port] (ADR 0007). The peer answers
     * [TunnelOpen], after which the socket carries raw bytes, or [Bye].
     */
    @Serializable
    @SerialName("tunnel")
    public data class Tunnel(val host: String, val port: Int) : Message

    @Serializable
    @SerialName("tunnel-open")
    public data object TunnelOpen : Message

    /**
     * What the sender offers as a relay, sent when a session starts and whenever it changes. [relay]: it accepts tunnels now;
     * [extensions]: the ids installed there; [port]: where it listens, for the tunnel connection.
     */
    @Serializable
    @SerialName("offer")
    public data class Offer(val relay: Boolean, val extensions: List<String> = emptyList(), val port: Int = 0) : Message

    /** Why the sender closes, for the other side's status line. */
    @Serializable
    @SerialName("bye")
    public data class Bye(val reason: String) : Message
}

/** An item as it travels in a [RemotePlayback]. */
@Serializable
public data class WireItem(
    override val source: String,
    override val itemId: String,
    override val type: ContentType,
    override val title: String,
    override val url: String,
    override val creatorId: String? = null,
    override val creatorName: String? = null,
    override val thumbnail: String? = null,
    override val durationSeconds: Long? = null,
    @SerialName("episode") override val entry: EntryRef? = null,
    override val thumbnails: List<SizedImage> = emptyList(),
    // why: optional, so a peer that does not send it still parses
    override val contentRating: ContentRating? = null,
    @SerialName("kind") override val itemKind: ItemKind = ItemKind.MEDIA,
) : ItemRow

public fun PlayItem.toWire(): WireItem = WireItem(source, itemId, type, title, withoutTorrentLink().url, creatorId, creatorName, thumbnail, durationSeconds, entry, thumbnails, contentRating, kind)

/** What a device plays, as its peers see it. [atMillis]: when [positionMillis] was read, on the clock of the device that holds it (the sender's when sent, the receiver's once received, see [Message.Now]). */
@Serializable
public data class RemotePlayback(
    val deviceId: String,
    val deviceName: String,
    val item: WireItem,
    val positionMillis: Long,
    val playing: Boolean,
    val atMillis: Long,
)

internal val wireJson = Json {
    ignoreUnknownKeys = true
    classDiscriminator = "type"
    encodeDefaults = true
}

/** A 4-byte big-endian length, then the JSON; flushed. */
internal fun BufferedSink.writeMessage(m: Message) {
    val bytes = wireJson.encodeToString(Message.serializer(), m).encodeToByteArray()
    writeInt(bytes.size)
    write(bytes)
    flush()
}

/** Null at the end of the stream. Throws on a frame over [maxBytes] before reading it. */
internal fun BufferedSource.readMessage(maxBytes: Int = MAX_FRAME_BYTES): Message? {
    val size = try {
        readInt()
    } catch (_: EOFException) {
        return null
    }
    require(size in 0..maxBytes) { "Frame of $size bytes" }
    val bytes = readByteArray(size.toLong())
    return wireJson.decodeFromString(Message.serializer(), bytes.decodeToString())
}
