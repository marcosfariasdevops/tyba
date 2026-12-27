package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private fun answered(status: HttpStatusCode, retryAfterMillis: Long? = null) = HttpStatusException("HTTP ${status.value}", status.value, retryAfterMillis)

private val failures = listOf(
    answered(HttpStatusCode.TooManyRequests, 0),
    answered(HttpStatusCode.ServiceUnavailable, 0),
    answered(HttpStatusCode.Forbidden),
    okio.IOException("cut"),
)

/** Pages sent through one gate, each held until the test answers it. All of it runs on the test's one thread, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Sent(private val scope: TestScope) {
    private val gate = PageGate()
    private val requests = mutableListOf<Pair<Int, CompletableDeferred<Unit>>>()

    /** The pages in the order they were asked for. */
    val asked get() = requests.map { it.first }

    fun send(vararg pages: Int) {
        for (page in pages) {
            scope.launch {
                gate.fetch {
                    val answer = CompletableDeferred<Unit>()
                    requests += page to answer
                    answer.await()
                }
            }
        }
        scope.runCurrent()
    }

    fun ok(page: Int) = answer(page) { complete(Unit) }

    fun fail(page: Int, failure: Throwable) = answer(page) { completeExceptionally(failure) }

    private fun answer(page: Int, with: CompletableDeferred<Unit>.() -> Unit) {
        requests.last { it.first == page }.second.with()
        scope.runCurrent()
    }
}

class PageGateTest {
    @Test fun aRefusedPageIsAskedAgainOnceNothingElseIsOnItsWay() = runTest {
        for (failure in failures) {
            val sent = Sent(this)
            sent.send(1, 2, 3, 4)
            (2..4).forEach { sent.fail(it, failure) }
            assertEquals(listOf(1, 2, 3, 4), sent.asked)
            sent.ok(1)
            assertEquals(listOf(1, 2, 3, 4, 2), sent.asked)
            sent.ok(2)
            assertEquals(listOf(1, 2, 3, 4, 2, 3), sent.asked)
            sent.ok(3)
            sent.ok(4)
            assertEquals(listOf(1, 2, 3, 4, 2, 3, 4), sent.asked)
        }
    }

    // why: a refusal can come back before the pages after it were asked for
    @Test fun aPageThatComesAfterARefusalIsAskedAlone() = runTest {
        for (failure in failures) {
            val sent = Sent(this)
            sent.send(1, 2)
            sent.fail(2, failure)
            sent.send(3, 4)
            assertEquals(listOf(1, 2), sent.asked)
            sent.ok(1)
            assertEquals(listOf(1, 2, 2), sent.asked)
            sent.ok(2)
            assertEquals(listOf(1, 2, 2, 3), sent.asked)
            sent.ok(3)
            sent.ok(4)
            assertEquals(listOf(1, 2, 2, 3, 4), sent.asked)
        }
    }
}
