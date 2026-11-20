package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DistractionsTest {
    private val items = listOf(
        FeedItem("a", "video", "c", "n", ContentType.VIDEO, "v", "u", publishedAtMillis = 3),
        FeedItem("a", "short", "c", "n", ContentType.VIDEO, "s", "u", publishedAtMillis = 2, short = true),
        FeedItem("a", "live", "c", "n", ContentType.LIVE, "l", "u", publishedAtMillis = 1),
    )

    private suspend fun Library.ids() = feed(FeedFilter()).first().map { it.itemId }

    @Test fun theFeedLeavesOutShortsAndLivesWhenHidden() = runBlocking {
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(items)
        assertEquals(listOf("video", "short", "live"), l.ids())
        l.set(HideShortsPref, true)
        assertEquals(listOf("video", "live"), l.ids())
        l.set(HideLivesPref, true)
        assertEquals(listOf("video"), l.ids())
    }

    @Test fun hidesMatchesTheShortFlagAndTheLiveType() {
        val d = Distractions(hideShorts = true)
        assertTrue(d.hides(Item("s", ContentType.VIDEO, "t", "u", short = true)))
        assertFalse(d.hides(Item("l", ContentType.LIVE, "t", "u")))
        assertTrue(Distractions(hideLives = true).hides(Item("l", ContentType.LIVE, "t", "u")))
    }

    @Test fun everythingShowsByDefault() = runBlocking {
        assertEquals(Distractions(), testLibrary().distractions().first())
        assertTrue(testLibrary().prefValue(CommentsBelowPref))
    }
}
