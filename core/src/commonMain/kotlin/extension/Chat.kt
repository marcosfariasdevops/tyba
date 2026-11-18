package io.gitlab.marcosfariasdev.tyba.core.extension

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ChatMessage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.http.Url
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

public class ChatUrlRejected(message: String) : ExtensionRejected(message)

/** A chat socket URL is allowed when it is `wss` and its host is one of [domains] or a subdomain of one (same host rule as [isAllowed]). */
public fun isAllowedChatUrl(url: Url, domains: List<String>): Boolean {
    if (url.protocol.name != "wss") return false
    val host = url.host.lowercase().trimEnd('.')
    return domains.any { host == it || host.endsWith(".$it") }
}

/** An open chat socket: [frames] are the text frames received (closed when the socket drops); binary frames are ignored. */
public interface ChatConnection {
    public val frames: ReceiveChannel<String>
    public suspend fun send(frame: String)
    public suspend fun close()
}

public fun interface ChatConnector {
    public suspend fun connect(url: String): ChatConnection
}

/** Ktor WebSockets on the platform engine (OkHttp). The client is created on first use. */
public class KtorChatConnector(client: () -> HttpClient = { HttpClient { install(WebSockets) } }) : ChatConnector {
    private val client by lazy(client)

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun connect(url: String): ChatConnection {
        val s = client.webSocketSession(url)
        return object : ChatConnection {
            override val frames: ReceiveChannel<String> = s.produce { for (f in s.incoming) if (f is Frame.Text) send(f.readText()) }
            override suspend fun send(frame: String) = s.send(Frame.Text(frame))
            override suspend fun close() = s.close()
        }
    }
}

public const val CHAT_BATCH_MILLIS: Long = 250
public const val CHAT_BATCH_MAX: Int = 100
public const val CHAT_BUFFER: Int = 500
public val CHAT_BACKOFF_MILLIS: List<Long> = listOf(1_000, 2_000, 5_000, 10_000, 30_000)
public const val CHAT_MAX_FAILURES: Int = 8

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

/** Runs chat for [itemId] on [rt] until cancelled or [ChatEvent.Failed]. Does not close [rt]. */
public fun chatSession(
    rt: ExtensionRuntime, itemId: String, connector: ChatConnector,
    backoffMillis: List<Long> = CHAT_BACKOFF_MILLIS, maxFailures: Int = CHAT_MAX_FAILURES,
): Flow<ChatEvent> = channelFlow {
    var failures = 0
    while (true) {
        send(ChatEvent.Connecting)
        var delivered = false
        var reason = "connection closed"
        try {
            val ep = rt.chat(itemId)
            ep.unavailable?.let { send(ChatEvent.Unavailable(it)); return@channelFlow }
            val conn = connector.connect(ep.url!!)
            try {
                ep.send.forEach { conn.send(it) }
                send(ChatEvent.Connected)
                while (true) {
                    val batch = conn.frames.nextBatch() ?: break
                    val parsed = rt.chatParse(batch)
                    parsed.reply.forEach { conn.send(it) }
                    delivered = true
                    if (parsed.messages.isNotEmpty()) send(ChatEvent.Messages(parsed.messages))
                }
            } finally {
                withContext(NonCancellable) { runCatching { conn.close() } }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ChatUrlRejected) {
            send(ChatEvent.Failed(e.message ?: "socket not allowed"))
            return@channelFlow
        } catch (e: Exception) {
            reason = e.message ?: e::class.simpleName ?: "error"
        }
        if (delivered) failures = 0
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

/** True when [source] is installed and declares [Capability.CHAT]. */
public suspend fun Library.hasChat(source: String): Boolean =
    db.extensions().installed(source)?.parsedManifest()?.capabilities?.contains(Capability.CHAT) == true

/** Chat for one item: opens the source's runtime, runs [chatSession] with [Library.chatConnector], closes the runtime when the flow ends. Emits [ChatEvent.Failed] when the source is not installed. */
public fun Library.chat(source: String, itemId: String): Flow<ChatEvent> = flow {
    val rt = openRuntime(source) ?: run { emit(ChatEvent.Failed("extension not installed: $source")); return@flow }
    rt.use { emitAll(chatSession(it, itemId, chatConnector)) }
}
