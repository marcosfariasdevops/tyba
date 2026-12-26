package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** #1632: how an adapter reads a long channel and a long list of chats. */
class TelegramLoadingTest {
    private val asked = mutableListOf<Long>()

    private fun media(message: Long) = TelegramMedia(-100, message, TelegramMediaKind.VIDEO)

    /** A channel whose newest message is [newest] and where only every [every]th carries media, answered [size] messages at a time from the one asked from on. */
    private fun channel(newest: Long, size: Int, every: Long = 1): suspend (Long) -> TelegramSearchPage = { from ->
        asked += from
        val messages = ((if (from == 0L) newest else from) downTo 1L).take(size)
        TelegramSearchPage(messages.filter { it % every == 0L }.map(::media), if (messages.last() == 1L) 0 else messages.last())
    }

    @Test fun aPageThatStartsWithTheLastOneDoesNotEndTheListEarly() = runTest {
        assertEquals((50L downTo 21L).toList(), newestMedia(0, null, 30, channel(50, 10)).map { it.message })
        assertEquals((20L downTo 1L).toList(), newestMedia(21, 21, 30, channel(50, 10)).map { it.message })
    }

    @Test fun messagesWithoutMediaArePassed() = runTest {
        assertEquals(listOf(50L, 25L), newestMedia(0, null, 30, channel(60, 5, every = 25)).map { it.message })
    }

    @Test fun aPageThatLeadsNowhereEndsTheList() = runTest {
        assertEquals(listOf(9L), newestMedia(9, null, 30) { TelegramSearchPage(listOf(media(9)), 9) }.map { it.message })
    }

    @Test fun theOldestOnesFollowEachOtherUpward() = runTest {
        // why: Telegram answers newest first, with the message asked from among them
        val page: suspend (Long) -> List<TelegramMedia> = { from -> (from..minOf(from + 9, 50)).filter { it > 0 }.reversed().map(::media) }
        assertEquals((1L..30L).toList(), oldestMedia(0, 30, page).map { it.message })
        assertEquals((31L..50L).toList(), oldestMedia(30, 30, page).map { it.message })
        assertEquals(emptyList(), oldestMedia(50, 30, page))
    }

    @Test fun aChatIsLookedForOnlyUntilItIsThere() = runTest {
        val loads = mutableListOf<String>()
        fun list(name: String, parts: Int): suspend () -> Boolean {
            var left = parts
            return {
                loads += name
                --left > 0
            }
        }
        assertEquals("found", findWhileLoading(listOf(list("main", 5), list("archive", 5))) { "found".takeIf { loads.size == 2 } })
        assertEquals(listOf("main", "main"), loads)
        loads.clear()
        assertNull(findWhileLoading(listOf(list("main", 2), list("archive", 1))) { null as String? })
        assertEquals(listOf("main", "main", "archive"), loads)
        loads.clear()
        assertEquals("known", findWhileLoading(listOf(list("main", 2))) { "known" })
        assertEquals(emptyList(), loads)
    }
}
