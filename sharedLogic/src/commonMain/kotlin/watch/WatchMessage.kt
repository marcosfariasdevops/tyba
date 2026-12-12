package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.MAX_GREETING_FRAME_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Message
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.serializer
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** The version sent by current watch session peers. */
public const val WATCH_PROTOCOL: Int = 1

/** The oldest watch session protocol this transport accepts. */
public const val MIN_WATCH_PROTOCOL: Int = 1

/** Maximum size of an admitted connection's JSON payload. */
public const val MAX_WATCH_FRAME_BYTES: Int = 256 * 1024

@Serializable
internal sealed interface WatchMessage {
    @Serializable
    @SerialName("w-hello")
    data class Hello(val protocol: Int, val name: String, val token: String? = null, val app: String? = null) : WatchMessage

    @Serializable
    @SerialName("w-commit")
    data class Commit(val hash: String) : WatchMessage

    @Serializable
    @SerialName("w-nonce")
    data class Nonce(val nonce: String) : WatchMessage

    @Serializable
    @SerialName("w-reveal")
    data class Reveal(val nonce: String) : WatchMessage

    @Serializable
    @SerialName("w-confirm")
    data class Confirm(val accepted: Boolean) : WatchMessage

    @Serializable
    @SerialName("w-admitted")
    data class Admitted(val hostId: String, val hostName: String) : WatchMessage

    @Serializable
    @SerialName("w-bye")
    data class Bye(val reason: String) : WatchMessage

    @Serializable
    @SerialName("w-ping")
    data object Ping : WatchMessage
}

internal val watchJson = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
}

@OptIn(ExperimentalSerializationApi::class)
internal val syncTypes = Message.serializer().descriptor.getElementDescriptor(1).elementNames.toSet()

internal val JsonObject.watchType: String?
    get() = (get("type") as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun DataInputStream.readWatchFrame(maxBytes: Int): JsonObject {
    val size = readInt()
    if (size !in 1..maxBytes) throw IOException("Invalid watch frame size: $size")
    return watchJson.decodeFromString<JsonObject>(ByteArray(size).also { readFully(it) }.decodeToString())
}

internal fun DataOutputStream.writeWatchFrame(text: String, maxBytes: Int) {
    val bytes = text.encodeToByteArray()
    if (bytes.size > maxBytes) throw IOException("Watch frame too large: ${bytes.size}")
    writeInt(bytes.size)
    write(bytes)
    flush()
}

@OptIn(ExperimentalSerializationApi::class)
internal inline fun <reified T : WatchMessage> WatchConnection.expect(): T {
    val frame = read(MAX_GREETING_FRAME_BYTES)
    val type = frame.watchType
    if (type == "w-bye") throw WatchFailure(watchJson.decodeFromJsonElement<WatchMessage.Bye>(frame).reason.toWatchEnd())
    if (type != serializer<T>().descriptor.serialName) {
        close()
        throw IOException("Unexpected watch handshake frame")
    }
    return watchJson.decodeFromJsonElement<T>(frame)
}

internal fun String.toWatchEnd(): WatchEnd = when (this) {
    "invite" -> WatchEnd.INVITE_REFUSED
    "version" -> WatchEnd.TOO_OLD_HERE
    "declined" -> WatchEnd.DECLINED
    "mismatch" -> WatchEnd.MISMATCH
    "timeout" -> WatchEnd.TIMEOUT
    "full" -> WatchEnd.FULL
    "removed" -> WatchEnd.REMOVED
    "ended" -> WatchEnd.HOST_ENDED
    "left" -> WatchEnd.LEFT
    else -> WatchEnd.CONNECTION_LOST
}
