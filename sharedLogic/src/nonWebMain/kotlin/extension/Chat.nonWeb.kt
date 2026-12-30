package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.ktor.websocket.close
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/**
 * Runs chat for [itemId] on [rt] until cancelled or [ChatEvent.Failed]. Does not close [rt].
 * The failure count resets only when a connection stayed open at least [stableMillis] by the clock [now], so a server that sends one frame and closes does not loop forever.
 */
public fun chatSession(
    rt: QuickJsRuntime,
    itemId: String,
    connector: ChatConnector,
    backoffMillis: List<Long> = CHAT_BACKOFF_MILLIS,
    maxFailures: Int = CHAT_MAX_FAILURES,
    stableMillis: Long = CHAT_STABLE_MILLIS,
    now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
): Flow<ChatEvent> = channelFlow {
    var failures = 0
    while (true) {
        send(ChatEvent.Connecting)
        var openedAt: Long? = null
        var stable = false
        var reason = "connection closed"
        val failure = runCatchingExceptions {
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
                // why: loop-bound (the reconnect loop): closing a socket that is already broken must not end it; a cancellation is not caught, and NonCancellable keeps this one from being raised
                withContext(NonCancellable) { runCatchingContained { conn.close() } }
            }
        }.exceptionOrNull()
        if (failure is ChatUrlRejected) {
            send(ChatEvent.Failed(failure.message ?: "socket not allowed"))
            return@channelFlow
        }
        // why: the failure is reported, never fatal here; a cancellation is not caught
        if (failure != null) reason = failure.errorText()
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
