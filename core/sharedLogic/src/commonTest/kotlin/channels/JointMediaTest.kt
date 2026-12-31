package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** #1816: the media of all the chosen channels as one list. */
class JointMediaTest {
    private val asked = mutableListOf<String>()
    private val failing = mutableSetOf<String>()
    private val closed = mutableSetOf<String>()

    /** What each channel published, newest first, by the time of each post. */
    private val sent = mutableMapOf<String, List<Long>>()

    private val joint = JointMedia({ sent.keys.toList() }) { id, filter, oldestFirst, cursor ->
        asked += "$id $filter $cursor"
        if (id in closed) throw Left()
        if (id in failing) throw IOException("$id is closed")
        val all = sent.getValue(id).let { if (oldestFirst) it.reversed() else it }
        val from = cursor?.toInt() ?: 0
        MediaPage(all.drop(from).take(SIZE).map { MediaPost("$id/$it", it, "", emptyList()) }, (from + SIZE).takeIf { it < all.size }?.toString())
    }

    private suspend fun everything(oldestFirst: Boolean = false): List<Long> {
        val found = mutableListOf<Long>()
        var cursor: String? = null
        do {
            val page = joint.page(MediaFilter.VIDEOS, oldestFirst, cursor)
            found += page.posts.map { it.publishedAtMillis }
            cursor = page.nextCursor
        } while (cursor != null)
        return found
    }

    @Test fun postsOfEveryChannelComeByDate() = runTest {
        sent["harbor"] = (200L downTo 1L).filter { it % 2 == 0L }
        sent["buses"] = (200L downTo 1L).filter { it % 2 == 1L }
        sent["quiet"] = listOf(150L)
        sent["empty"] = emptyList()
        val all = (listOf(150L) + (1L..200L)).sorted()
        assertEquals(all.reversed(), everything())
        assertEquals(all, everything(oldestFirst = true))
    }

    @Test fun aChannelIsAskedForAPageOnlyWhenItsPostsRunOut() = runTest {
        sent["busy"] = (1000L downTo 901L).toList()
        sent["old"] = (100L downTo 1L).toList()
        val first = joint.page(MediaFilter.VIDEOS, oldestFirst = false, cursor = null)
        assertEquals(first.posts.first().id, "busy/1000")
        assertEquals(1, asked.count { it.startsWith("old") })
        assertNotNull(first.nextCursor)
    }

    @Test fun aChannelThatLetsNobodyInIsLeftOutOfTheRest() = runTest {
        sent["left"] = listOf(9L)
        sent["harbor"] = listOf(8L, 7L)
        closed += "left"
        assertEquals(listOf(8L, 7L), everything())
    }

    @Test fun whenAllFailItSaysWhyAndCanBeAskedAgain() = runTest {
        sent["harbor"] = listOf(8L, 7L)
        failing += "harbor"
        assertFailsWith<IOException> { everything() }
        failing.clear()
        assertEquals(listOf(8L, 7L), everything())
    }

    @Test fun oneThatFailsFurtherDownIsAskedAgainOnceTheOthersEnd() = runTest {
        sent["harbor"] = (300L downTo 201L).toList()
        sent["buses"] = (300L downTo 261L).toList()
        val first = joint.page(MediaFilter.VIDEOS, oldestFirst = false, cursor = null)
        failing += "harbor"
        val second = joint.page(MediaFilter.VIDEOS, oldestFirst = false, first.nextCursor)
        assertNotNull(second.nextCursor)
        assertFailsWith<IOException> { joint.page(MediaFilter.VIDEOS, oldestFirst = false, second.nextCursor) }
        failing.clear()
        val rest = joint.page(MediaFilter.VIDEOS, oldestFirst = false, second.nextCursor)
        assertEquals(140, (first.posts + second.posts + rest.posts).distinctBy { it.id }.size)
        assertNull(rest.nextCursor)
    }

    @Test fun oneWithNothingDoesNotHideThatTheOthersFail() = runTest {
        sent["quiet"] = emptyList()
        sent["harbor"] = listOf(8L)
        failing += "harbor"
        assertFailsWith<IOException> { everything() }
    }

    @Test fun aChannelThatLetsNobodyInDoesNotHoldTheOthers() = runTest {
        sent["left"] = listOf(9L)
        sent["quiet"] = emptyList()
        closed += "left"
        assertEquals(emptyList(), everything())
        sent["harbor"] = listOf(8L)
        failing += "harbor"
        assertFalse(assertFailsWith<IOException> { everything() } is ChannelClosed)
    }

    @Test fun aRefreshThatFailsLeavesTheListWhereItWas() = runTest {
        sent["harbor"] = (100L downTo 1L).toList()
        val first = joint.page(MediaFilter.VIDEOS, oldestFirst = false, cursor = null)
        failing += "harbor"
        assertFailsWith<IOException> { joint.page(MediaFilter.VIDEOS, oldestFirst = false, cursor = null) }
        failing.clear()
        assertEquals(40L, joint.page(MediaFilter.VIDEOS, oldestFirst = false, first.nextCursor).posts.first().publishedAtMillis)
    }

    @Test fun noChannelsHaveNothing() = runTest {
        val page = joint.page(MediaFilter.ALL, oldestFirst = false, cursor = null)
        assertEquals(emptyList(), page.posts)
        assertNull(page.nextCursor)
    }

    private class Left :
        IOException("the account left it"),
        ChannelClosed

    private companion object {
        const val SIZE = 30
    }
}
