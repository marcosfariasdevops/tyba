package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** #1649: the list behind a channel's Media view. */
class ChannelMediaTest {
    private val asked = mutableListOf<Triple<MediaFilter, Boolean, String?>>()
    private var failure: IOException? = null
    private var wait: CompletableDeferred<Unit>? = null

    private fun post(id: String) = MediaPost(id, 0, "", emptyList())

    /** Two pages, whose posts are named after the filter and overlap by one. */
    private fun TestScope.media() = ChannelMedia(backgroundScope, { filter, oldest, cursor ->
        asked += Triple(filter, oldest, cursor)
        wait?.await()
        failure?.let { throw it }
        if (cursor == null) MediaPage(listOf(post("$filter 1"), post("$filter 2")), "next") else MediaPage(listOf(post("$filter 2"), post("$filter 3")), null)
    })

    private fun ChannelMedia.ids() = state.value.posts?.map { it.id }

    @Test fun pagesJoinWithoutRepeatingAPost() = runTest {
        val media = media()
        media.start()
        media.start()
        runCurrent()
        assertEquals(listOf("ALL 1", "ALL 2"), media.ids())
        assertEquals(ListEnd.AUTO, media.end.value)
        media.nearEnd()
        runCurrent()
        assertEquals(listOf("ALL 1", "ALL 2", "ALL 3"), media.ids())
        assertEquals(ListEnd.NONE, media.end.value)
        assertEquals(listOf(null, "next"), asked.map { it.third })
    }

    @Test fun anotherFilterStartsOverAndDropsTheAnswerOnItsWay() = runTest {
        val media = media()
        val slow = CompletableDeferred<Unit>()
        wait = slow
        media.start()
        runCurrent()
        wait = null
        media.show(MediaFilter.PICTURES, oldestFirst = true)
        assertNull(media.ids())
        runCurrent()
        slow.complete(Unit)
        runCurrent()
        assertEquals(listOf("PICTURES 1", "PICTURES 2"), media.ids())
        media.show(MediaFilter.PICTURES, oldestFirst = true)
        assertEquals(listOf<Triple<MediaFilter, Boolean, String?>>(Triple(MediaFilter.ALL, false, null), Triple(MediaFilter.PICTURES, true, null)), asked)
    }

    @Test fun aPageThatFailsKeepsTheOnesBeforeAndWaitsForThePerson() = runTest {
        val media = media()
        media.start()
        runCurrent()
        failure = IOException("no answer")
        media.nearEnd()
        runCurrent()
        assertNotNull(media.state.value.error)
        assertEquals(2, media.ids()?.size)
        media.nearEnd()
        runCurrent()
        assertEquals(2, asked.size)
        failure = null
        media.loadMore()
        runCurrent()
        assertNull(media.state.value.error)
        assertEquals(3, media.ids()?.size)
    }

    @Test fun aFirstPageThatFailsIsAskedForAgainOnRefresh() = runTest {
        val media = media()
        failure = IOException("no answer")
        media.start()
        runCurrent()
        media.start()
        runCurrent()
        assertEquals(1, asked.size)
        assertNull(media.ids())
        failure = null
        media.refresh()
        runCurrent()
        assertEquals(2, media.ids()?.size)
    }
}
