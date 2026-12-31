package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private fun answered(status: HttpStatusCode, retryAfterMillis: Long? = null) = HttpStatusException("HTTP ${status.value}", status.value, retryAfterMillis)

private val refusals = listOf(
    answered(HttpStatusCode.TooManyRequests, 0),
    answered(HttpStatusCode.ServiceUnavailable, 0),
    answered(HttpStatusCode.Forbidden),
)

private val lost = listOf(okio.IOException("cut"), HttpRequestTimeoutException("http://img/2", 1L))

private val failures = refusals + lost

// why: the most pages that arrive one at a time before four go together again, and as many together make the source as good as new
private const val MOST_ALONE = 64

private const val MORE = 1_000

/** Pages sent through one gate, each held until the test answers it. All of it runs on the test's one thread, in virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Sent(private val scope: TestScope) {
    private val gate = PageGate(scope.testTimeSource)
    private val requests = mutableListOf<Pair<Int, CompletableDeferred<Unit>>>()

    /** The pages in the order they were asked for. */
    val asked get() = requests.map { it.first }

    private val onItsWay get() = requests.filterNot { it.second.isCompleted }.map { it.first }

    private var sent = 0

    fun send(vararg pages: Int) {
        for (page in pages) {
            scope.launch {
                runCatchingExceptions {
                    gate.fetch {
                        val answer = CompletableDeferred<Unit>()
                        requests += page to answer
                        answer.await()
                        true
                    }
                }
            }
        }
        scope.runCurrent()
    }

    fun ok(page: Int) = answer(page) { complete(Unit) }

    fun fail(page: Int, failure: Throwable) = answer(page) { completeExceptionally(failure) }

    /** Sends [n] pages with numbers of their own. */
    fun sendMore(n: Int) = send(*IntArray(n) { MORE + sent + it }).also { sent += n }

    /** Sends [n] pages that turn out not to be needed, so nothing is asked for them. */
    fun sendSkipped(n: Int) {
        repeat(n) { scope.launch { gate.fetch { false } } }
        scope.runCurrent()
    }

    /** Answers the first [n] of the pages on their way. */
    fun okFirst(n: Int) = onItsWay.take(n).forEach { ok(it) }

    /** Answers pages, each after [each], for as long as one is asked for at a time, and gives how many that were. */
    fun okWhileAlone(each: Duration = Duration.ZERO): Int {
        var pages = 0
        while (onItsWay.size == 1) {
            scope.advanceTimeBy(each)
            okFirst(1)
            pages++
        }
        return pages
    }

    /**
     * Loses, after [lostAfter], one of the pages on their way together, and gives how many arrive one at a time, that one included and [each]
     * after the one before, until pages go together again.
     */
    fun aloneAfterALoss(lostAfter: Duration = Duration.ZERO, each: Duration = Duration.ZERO): Int {
        scope.advanceTimeBy(lostAfter)
        val together = onItsWay
        fail(together.first(), okio.IOException("cut"))
        together.drop(1).forEach { ok(it) }
        sendMore(MOST_ALONE + 2)
        return okWhileAlone(each)
    }

    fun okAll() {
        while (onItsWay.isNotEmpty()) okFirst(1)
    }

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

    @Test fun afterALostPageFourGoTogetherAgainOnceNothingIsOnItsWay() = runTest {
        for (failure in lost) {
            val sent = Sent(this)
            sent.send(1, 2)
            sent.fail(2, failure)
            sent.ok(1)
            sent.ok(2)
            sent.send(3, 4, 5, 6)
            assertEquals(listOf(1, 2, 2, 3, 4, 5, 6), sent.asked)
            (3..6).forEach { sent.ok(it) }
        }
    }

    @Test fun afterARefusalOnePageGoesAtATimeForGood() = runTest {
        for (failure in refusals) {
            val sent = Sent(this)
            sent.send(1, 2)
            sent.fail(2, failure)
            sent.ok(1)
            sent.ok(2)
            sent.send(3, 4)
            assertEquals(listOf(1, 2, 2, 3), sent.asked)
            sent.ok(3)
            sent.ok(4)
        }
    }

    @Test fun aBusyAnswerToALostPageAskedAgainLastsForGood() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        sent.fail(2, okio.IOException("cut"))
        sent.ok(1)
        sent.fail(2, answered(HttpStatusCode.TooManyRequests, 0))
        sent.send(3, 4)
        assertEquals(listOf(1, 2, 2, 3), sent.asked)
        sent.ok(3)
        sent.ok(4)
    }

    // why: two chapters at once keep pages on their way until the whole queue is done
    @Test fun afterALostPageFourGoTogetherAgainOnceFourArrivedAlone() = runTest {
        for (failure in lost) {
            val sent = Sent(this)
            sent.send(1, 2)
            sent.fail(2, failure)
            sent.ok(1)
            sent.send(3, 4, 5, 6, 7, 8)
            listOf(2, 3, 4).forEach { sent.ok(it) }
            assertEquals(listOf(1, 2, 2, 3, 4, 5), sent.asked)
            sent.ok(5)
            assertEquals(listOf(1, 2, 2, 3, 4, 5, 6, 7, 8), sent.asked)
            (6..8).forEach { sent.ok(it) }
        }
    }

    @Test fun everyPageThatWasLostIsAskedAgainBeforeFourGoTogether() = runTest {
        val sent = Sent(this)
        sent.send(1, 2, 3, 4)
        (1..4).forEach { sent.fail(it, okio.IOException("cut")) }
        sent.send(5, 6, 7)
        assertEquals(listOf(1, 2, 3, 4, 1), sent.asked)
        (1..3).forEach { sent.ok(it) }
        assertEquals(listOf(1, 2, 3, 4, 1, 2, 3, 4), sent.asked)
        sent.ok(4)
        assertEquals(listOf(1, 2, 3, 4, 1, 2, 3, 4, 5, 6, 7), sent.asked)
        (5..7).forEach { sent.ok(it) }
    }

    @Test fun aPageLostAloneStartsTheCountAgain() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        sent.fail(2, okio.IOException("cut"))
        sent.ok(1)
        sent.send(3, 4, 5)
        sent.sendMore(8)
        listOf(2, 3, 4).forEach { sent.ok(it) }
        sent.fail(5, okio.IOException("cut"))
        assertEquals(4, sent.okWhileAlone())
        sent.okAll()
    }

    // why: when a chapter fails, its pages that wait are let go without a request
    @Test fun aPageThatIsNotAskedForDoesNotCount() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        sent.fail(2, okio.IOException("cut"))
        sent.ok(1)
        sent.sendSkipped(3)
        sent.sendMore(8)
        sent.fail(2, okio.IOException("cut"))
        assertEquals(4, sent.okWhileAlone())
        sent.okAll()
    }

    @Test fun pagesThatArriveAloneAfterARefusalDoNotEndIt() = runTest {
        for (failure in refusals) {
            val sent = Sent(this)
            sent.send(1, 2)
            sent.fail(2, failure)
            sent.ok(1)
            sent.sendMore(2 * MOST_ALONE)
            assertEquals(2 * MOST_ALONE + 1, sent.okWhileAlone())
        }
    }

    // why: a source that never takes requests beside each other loses pages each time they go together again
    @Test fun aSourceThatKeepsLosingPagesIsAskedAloneForLongerEachTime() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        assertEquals(listOf(4, 8, 16, 32, 64, 64), List(6) { sent.aloneAfterALoss() })
        sent.okAll()
    }

    // why: a request that hangs until it times out costs more than many pages one at a time do
    @Test fun aSourceThatLetsPagesHangIsAskedAloneForLongerAfterTheFirstTime() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        assertEquals(listOf(4, 50, 50), List(3) { sent.aloneAfterALoss(lostAfter = 10.seconds, each = 4.seconds) })
        sent.okAll()
    }

    @Test fun aSourceThatGaveManyPagesTogetherStartsOver() = runTest {
        for ((together, alone) in listOf(MOST_ALONE - 1 to 16, MOST_ALONE to 4)) {
            val sent = Sent(this)
            sent.send(1, 2)
            assertEquals(listOf(4, 8), List(2) { sent.aloneAfterALoss() })
            sent.sendMore(MOST_ALONE)
            sent.okFirst(together)
            assertEquals(alone, sent.aloneAfterALoss())
            sent.okAll()
        }
    }

    // why: chapters that download one after the other leave nothing on its way between them
    @Test fun manyPagesTogetherInShortChaptersStartOverToo() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        assertEquals(listOf(4, 8), List(2) { sent.aloneAfterALoss() })
        sent.okAll()
        repeat(4) {
            sent.sendMore(MOST_ALONE / 4)
            sent.okAll()
        }
        sent.sendMore(2)
        assertEquals(4, sent.aloneAfterALoss())
        sent.okAll()
    }

    @Test fun aLongLossIsForgottenOncePagesGoTogether() = runTest {
        val sent = Sent(this)
        sent.send(1, 2)
        assertEquals(4, sent.aloneAfterALoss(lostAfter = 10.seconds))
        // why: all of them arrive at once, long before twenty times ten seconds, so it ends with nothing on its way
        assertEquals(MOST_ALONE + 3, sent.aloneAfterALoss(lostAfter = 10.seconds))
        sent.sendMore(MOST_ALONE)
        sent.okAll()
        sent.sendMore(2)
        assertEquals(4, sent.aloneAfterALoss())
        sent.okAll()
    }
}
