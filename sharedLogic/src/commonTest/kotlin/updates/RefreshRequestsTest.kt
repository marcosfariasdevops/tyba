package io.gitlab.marcosfariasdev.tyba.sharedlogic.updates

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshRequestsTest {
    private class Requests(var waits: Boolean = false, var allowed: Boolean = true) : RefreshRequests {
        val asked = mutableListOf<BackgroundCheck>()
        var cancelled = 0

        override suspend fun isWaiting() = waits

        override fun ask(every: BackgroundCheck) {
            asked += every
            waits = allowed
        }

        override fun cancel() {
            cancelled++
            waits = false
        }
    }

    private val short = BackgroundCheck.entries.first()
    private val long = BackgroundCheck.entries.last()
    private val every = MutableStateFlow<BackgroundCheck?>(short)
    private val again = MutableStateFlow(0)

    private fun kept(requests: Requests, block: (step: (() -> Unit) -> Unit) -> Unit) = runTest {
        backgroundScope.launch { requests.keepAsked(every, again) }
        runCurrent()
        block { change ->
            change()
            runCurrent()
        }
    }

    @Test fun asksOnceAndLeavesTheOneThatWaits() {
        val requests = Requests()
        kept(requests) { step -> repeat(3) { step { again.value++ } } }
        assertEquals(listOf(short), requests.asked)
    }

    @Test fun oneOfAnEarlierRunKeepsItsTime() {
        val requests = Requests(waits = true)
        kept(requests) { step -> step { again.value++ } }
        assertEquals(emptyList(), requests.asked)
    }

    @Test fun asksAgainOnceTheSystemAllowsIt() {
        val requests = Requests(allowed = false)
        kept(requests) { step ->
            requests.allowed = true
            step { again.value++ }
            step { again.value++ }
        }
        assertEquals(listOf(short, short), requests.asked)
    }

    @Test fun anotherIntervalTakesThePlaceOfTheOneThatWaits() {
        val requests = Requests()
        kept(requests) { step -> step { every.value = long } }
        assertEquals(listOf(short, long), requests.asked)
    }

    @Test fun turningTheRefreshOffCancelsAndOnAsksAgain() {
        val requests = Requests()
        kept(requests) { step ->
            step { every.value = null }
            assertEquals(1, requests.cancelled)
            step { every.value = short }
        }
        assertEquals(listOf(short, short), requests.asked)
    }
}
