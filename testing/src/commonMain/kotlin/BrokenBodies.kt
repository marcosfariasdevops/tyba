package io.gitlab.marcosfariasdev.tyba.testing

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.statement.HttpResponseContainer
import io.ktor.client.statement.HttpResponsePipeline
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okio.IOException

/**
 * Makes every body this client reads break off after its last byte, always between two reads: the channel is then closed with a cause, but
 * a read gives the same -1 as at the end. A body that the engine breaks is copied by Ktor in a job of its own, so when that shows is chance.
 */
fun HttpClientConfig<*>.breakBodiesOff() = install("breakBodiesOff") {
    responsePipeline.intercept(HttpResponsePipeline.Transform) { (type, body) ->
        if (body is ByteReadChannel) proceedWith(HttpResponseContainer(type, BrokenBody(body)))
    }
}

/**
 * Answers with a body that broke off before its first read, for code that keeps only a client's engine and so drops [breakBodiesOff].
 * Unconfined, Ktor's copy of the body is over, and closed with the cause, before the reader gets it.
 */
fun brokenBodyEngine(unconfined: CoroutineDispatcher = Dispatchers.Unconfined): MockEngine = MockEngine(
    MockEngineConfig().apply {
        dispatcher = unconfined
        addHandler { respond(ByteChannel().apply { cancel(IOException("gone")) }) }
    },
)

@OptIn(InternalAPI::class)
private class BrokenBody(private val sent: ByteReadChannel) : ByteReadChannel by sent {
    override val closedCause: Throwable? get() = sent.closedCause ?: if (sent.isClosedForRead) IOException("gone") else null
}
