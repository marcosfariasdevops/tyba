package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatEndpoint
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.produce
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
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
public class KtorChatConnector(
    client: () -> HttpClient = {
        appHttpClient {
            engine { config { dns(PublicOnlyDns(AppNetwork.client.dns)) } }
            // why: a redirect could carry the socket off the manifest domains the URL was checked against
            followRedirects = false
            // why: with the OkHttp engine this is OkHttp's ping, which fails a half-open socket instead of stalling on it
            install(WebSockets) { pingIntervalMillis = CHAT_PING_INTERVAL_MILLIS }
        }
    },
) : ChatConnector {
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

/**
 * Runs chat for [itemId] on [rt] until cancelled or [ChatEvent.Failed]. Does not close [rt].
 * The failure count resets only when a connection stayed open at least [stableMillis] by the clock [now], so a server that sends one frame and closes does not loop forever.
 */
public fun chatSession(
    rt: ExtensionRuntime,
    itemId: String,
    connector: ChatConnector,
    backoffMillis: List<Long> = CHAT_BACKOFF_MILLIS,
    maxFailures: Int = CHAT_MAX_FAILURES,
    stableMillis: Long = CHAT_STABLE_MILLIS,
    now: () -> Long = { System.currentTimeMillis() },
): Flow<ChatEvent> = channelFlow {
    var failures = 0
    while (true) {
        send(ChatEvent.Connecting)
        var openedAt: Long? = null
        var stable = false
        var reason = "connection closed"
        try {
            val ep = rt.chat(itemId)
            ep.unavailable?.let {
                send(ChatEvent.Unavailable(it))
                return@channelFlow
            }
            val conn = connector.connect(checkNotNull(ep.url) { "chat endpoint has no url" }, ep.binary)
            try {
                ep.send.forEach { conn.sendFrame(it, ep.binary) }
                openedAt = now()
                send(ChatEvent.Connected)
                while (true) {
                    val batch = conn.frames.nextBatch() ?: break
                    val parsed = rt.chatParse(batch)
                    parsed.reply.forEach { conn.sendFrame(it, ep.binary) }
                    if (parsed.messages.isNotEmpty()) send(ChatEvent.Messages(parsed.messages))
                }
            } finally {
                stable = openedAt?.let { now() - it >= stableMillis } == true
                withContext(NonCancellable) { runCatching { conn.close() } }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ChatUrlRejected) {
            send(ChatEvent.Failed(e.message ?: "socket not allowed"))
            return@channelFlow
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            reason = e.errorText()
        }
        if (stable) failures = 0
        failures++
        if (failures > maxFailures) {
            send(ChatEvent.Failed(reason))
            return@channelFlow
        }
        val wait = backoffMillis[minOf(failures - 1, backoffMillis.lastIndex)]
        send(ChatEvent.Reconnecting(wait, reason))
        delay(wait)
    }
}

/** Sends [frame] as text, or, for a binary endpoint, as the bytes it holds base64-encoded. */
@OptIn(ExperimentalEncodingApi::class)
public suspend fun ChatConnection.sendFrame(frame: String, binary: Boolean) {
    if (binary) sendBinary(Base64.decode(frame)) else send(frame)
}

/** True when [source] (under [sourceId], API 1.14.0) is installed and declares [Capability.CHAT]. */
public suspend fun Library.hasChat(source: String, sourceId: String? = null): Boolean = db.extensions().installed(source)?.manifestOrNull()?.capabilitiesOf(sourceId)?.contains(Capability.CHAT) == true

/** Chat for one item: opens the source's runtime, runs [chatSession] with [Library.chatConnector], closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed or no longer loads. */
public fun Library.chat(source: String, itemId: String, sourceId: String? = null): Flow<ChatEvent> = flow {
    // why: not callSourceOrNull, which would count an exception thrown by the collector as a source failure and may reroute
    val rt = try {
        openRuntime(source, sourceId)
    } catch (e: ExtensionUnloadable) {
        emit(ChatEvent.Failed(e.errorText()))
        return@flow
    }
    if (rt == null) emit(ChatEvent.Failed(notInstalled(source).message.orEmpty())) else rt.use { emitAll(chatSession(it, itemId, chatConnector)) }
}
