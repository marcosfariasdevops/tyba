package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.produce
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

public class ChatUrlRejected(message: String) : ExtensionRejected(message)

/**
 * An open chat socket: [frames] are the frames received (closed when the socket drops). Text sockets deliver text frames and ignore binary ones;
 * a binary socket (API 1.14.0, [ChatEndpoint.binary]) delivers every frame base64-encoded and sends with [sendBinary].
 */
public interface ChatConnection {
    public val frames: ReceiveChannel<String>
    public suspend fun send(frame: String)
    public suspend fun sendBinary(frame: ByteArray): Unit = throw UnsupportedOperationException("binary frames")
    public suspend fun close()
}

public fun interface ChatConnector {
    public suspend fun connect(url: String): ChatConnection
    public suspend fun connect(url: String, binary: Boolean): ChatConnection = if (binary) throw UnsupportedOperationException("binary frames") else connect(url)
}

/** Ktor WebSockets on the platform engine (OkHttp). The client is created on first use. */
public class KtorChatConnector(client: () -> HttpClient) : ChatConnector {
    /** The chat sockets on [network]: a public name keeps only its public addresses (ADR 0004). */
    public constructor(network: AppNetwork) : this({
        network.httpClient(publicOnlyDns = true) {
            // why: a redirect could carry the socket off the manifest domains the URL was checked against
            followRedirects = false
            // why: with the OkHttp engine this is OkHttp's ping, which fails a half-open socket instead of stalling on it
            install(WebSockets) { pingIntervalMillis = CHAT_PING_INTERVAL_MILLIS }
        }
    })

    private val client by lazy(client)

    override suspend fun connect(url: String): ChatConnection = connect(url, false)

    @OptIn(ExperimentalCoroutinesApi::class, ExperimentalEncodingApi::class)
    override suspend fun connect(url: String, binary: Boolean): ChatConnection {
        val s = client.webSocketSession(url)
        return object : ChatConnection {
            override val frames: ReceiveChannel<String> = s.produce {
                for (f in s.incoming) {
                    when {
                        binary && (f is Frame.Binary || f is Frame.Text) -> send(Base64.encode(f.data))
                        f is Frame.Text -> send(f.readText())
                    }
                }
            }
            override suspend fun send(frame: String) = s.send(Frame.Text(frame))
            override suspend fun sendBinary(frame: ByteArray) = s.send(Frame.Binary(true, frame))
            override suspend fun close() = s.close()
        }
    }
}

public const val CHAT_BATCH_MILLIS: Long = 250

public const val CHAT_BATCH_MAX: Int = 100

public const val CHAT_BUFFER: Int = 500

public val CHAT_BACKOFF_MILLIS: List<Long> = listOf(1_000, 2_000, 5_000, 10_000, 30_000)

public const val CHAT_MAX_FAILURES: Int = 8

public const val CHAT_STABLE_MILLIS: Long = 30_000

private const val CHAT_PING_INTERVAL_MILLIS = 20_000L

/** Waits for one frame, then takes more for up to [windowMillis] or until [max] frames. Null when the channel closed before any frame. */
public suspend fun ReceiveChannel<String>.nextBatch(windowMillis: Long = CHAT_BATCH_MILLIS, max: Int = CHAT_BATCH_MAX): List<String>? {
    val batch = mutableListOf(receiveCatching().getOrNull() ?: return null)
    withTimeoutOrNull(windowMillis) {
        while (batch.size < max) batch += receiveCatching().getOrNull() ?: break
    }
    return batch
}

/** [old] + [new] without messages whose id is already in [old], keeping the last [max]. */
public fun appendChat(old: List<ChatMessage>, new: List<ChatMessage>, max: Int = CHAT_BUFFER): List<ChatMessage> {
    val seen = old.mapTo(HashSet()) { it.id }
    return (old + new.filter { it.id !in seen }).takeLast(max)
}

public sealed interface ChatEvent {
    public data object Connecting : ChatEvent
    public data object Connected : ChatEvent
    public data class Messages(val messages: List<ChatMessage>) : ChatEvent
    public data class Reconnecting(val inMillis: Long, val reason: String) : ChatEvent
    public data class Failed(val reason: String) : ChatEvent

    /** The extension declares chat but has it switched off: no socket, no retry. */
    public data class Unavailable(val reason: String) : ChatEvent
}

/** Sends [frame] as text, or, for a binary endpoint, as the bytes it holds base64-encoded. */
@OptIn(ExperimentalEncodingApi::class)
public suspend fun ChatConnection.sendFrame(frame: String, binary: Boolean) {
    if (binary) sendBinary(Base64.decode(frame)) else send(frame)
}
