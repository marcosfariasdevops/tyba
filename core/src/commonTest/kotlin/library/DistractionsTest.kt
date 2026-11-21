package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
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
        assertTrue(d.hides(Surface.CHANNEL_PAGE, Item("s", ContentType.VIDEO, "t", "u", short = true).candidate("")))
        assertFalse(d.hides(Surface.CHANNEL_PAGE, Item("l", ContentType.LIVE, "t", "u").candidate("")))
        assertTrue(Distractions(hideLives = true).hides(Surface.CHANNEL_PAGE, Item("l", ContentType.LIVE, "t", "u").candidate("")))
    }

    @Test fun everythingShowsByDefault() = runBlocking {
        assertEquals(Distractions(), testLibrary().distractions().first())
        assertTrue(testLibrary().prefValue(CommentsBelowPref))
    }

    private val related = Detail(
        Item("m", ContentType.VIDEO, "t", "u"),
        related = listOf(Item("v", ContentType.VIDEO, "v", "u"), Item("s", ContentType.VIDEO, "s", "u", short = true), Item("l", ContentType.LIVE, "l", "u")),
    )

    @Test fun upNextDropsHiddenItemsAndEmptiesWhenTurnedOff() {
        assertEquals(listOf("v", "s", "l"), Distractions().upNext(related).items.map { it.id })
        assertEquals(listOf("v", "l"), Distractions(hideShorts = true).upNext(related).items.map { it.id })
        assertEquals(listOf("v"), Distractions(hideShorts = true, hideLives = true).upNext(related).items.map { it.id })
        val off = Distractions(hideUpNext = true).upNext(related)
        assertTrue(off.hidden)
        assertEquals(emptyList(), off.items)
        assertFalse(Distractions().upNext(null).hidden)
    }

    @Test fun upNextFollowsThePref() = runBlocking {
        val l = testLibrary()
        assertEquals(3, l.upNext(related).first().items.size)
        l.set(HideUpNextPref, true)
        assertTrue(l.upNext(related).first().hidden)
    }

    @Test fun hidesTabsForShortsAndLives() {
        assertTrue(Distractions(hideShorts = true).hidesTab(CreatorTab.SHORTS))
        assertFalse(Distractions(hideShorts = true).hidesTab(CreatorTab.LIVE))
        assertTrue(Distractions(hideLives = true).hidesTab(CreatorTab.LIVE))
        assertFalse(Distractions(hideShorts = true, hideLives = true).hidesTab(CreatorTab.VIDEOS))
    }

    @Test fun localChannelItemsLeaveOutHiddenOnes() = runBlocking {
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(items)
        assertEquals(3, l.visibleLocalChannelItems("a", "c").first().size)
        l.set(HideShortsPref, true)
        assertEquals(listOf("video", "live"), l.visibleLocalChannelItems("a", "c").first().map { it.itemId })
    }
}
