package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class SharedReadTest {
    @Test fun collectorsAtTheSameTimeShareOneReadAndALaterOneStartsAnother() = runTest {
        var reads = 0
        val shared = SharedRead(
            backgroundScope,
            flow {
                emit(++reads)
                awaitCancellation()
            },
        )
        val seen = mutableListOf<Int>()
        val first = launch { shared.flow.collect { seen += it } }
        runCurrent()
        val second = launch { shared.flow.collect { seen += it } }
        runCurrent()
        assertEquals(listOf(1, 1), seen)

        first.cancelAndJoin()
        assertEquals(1, shared.flow.first())
        second.cancelAndJoin()

        assertEquals(2, shared.flow.first())
        assertEquals(3, shared.flow.first())
    }

    @Test fun aFailureOfTheReadReachesTheCollector() = runTest {
        val shared = SharedRead<Int>(backgroundScope, flow { throw IllegalStateException("gone") })
        assertFailsWith<IllegalStateException> { shared.flow.toList() }
    }
}
