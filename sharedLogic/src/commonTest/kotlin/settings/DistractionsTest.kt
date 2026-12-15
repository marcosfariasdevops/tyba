package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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

    @Test fun theFeedLeavesOutMembersOnlyWhenHidden() = runBlocking {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(items + FeedItem("a", "members", "c", "n", ContentType.VIDEO, "m", "u", publishedAtMillis = 0, membersOnly = true))
        assertEquals(listOf("video", "short", "live", "members"), l.ids())
        l.prefs.set(HideMembersOnlyPref, true)
        assertEquals(listOf("video", "short", "live"), l.ids())
    }

    @Test fun hidesMembersOnlyItemsAndPostsOnEverySurface() {
        val d = Distractions(hideMembersOnly = true)
        val members = Item("m", ContentType.VIDEO, "t", "u", membersOnly = true).candidate("")
        for (s in Surface.entries) assertTrue(d.hides(s, members), s.name)
        assertFalse(d.hides(Surface.FEED, Item("m", ContentType.VIDEO, "t", "u").candidate("")))
        assertFalse(Distractions().hides(Surface.FEED, members))
        assertTrue(d.hidesPost(Post("p", "u", membersOnly = true)))
        assertFalse(d.hidesPost(Post("p", "u")))
        assertFalse(Distractions().hidesPost(Post("p", "u", membersOnly = true)))
    }

    private suspend fun TestGraph.ids() = feed.items(FeedFilter()).first().map { it.itemId }

    @Test fun theFeedLeavesOutShortsAndLivesWhenHidden() = runBlocking {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(items)
        assertEquals(listOf("video", "short", "live"), l.ids())
        l.prefs.set(HideShortsPref, true)
        assertEquals(listOf("video", "live"), l.ids())
        l.prefs.set(HideLivesPref, true)
        assertEquals(listOf("video"), l.ids())
    }

    @Test fun hidesMatchesTheShortFlagAndTheLiveType() {
        val d = Distractions(hideShorts = true)
        assertTrue(d.hides(Surface.CHANNEL_PAGE, Item("s", ContentType.VIDEO, "t", "u", short = true).candidate("")))
        assertFalse(d.hides(Surface.CHANNEL_PAGE, Item("l", ContentType.LIVE, "t", "u").candidate("")))
        assertTrue(Distractions(hideLives = true).hides(Surface.CHANNEL_PAGE, Item("l", ContentType.LIVE, "t", "u").candidate("")))
    }

    @Test fun everythingShowsByDefault() = runBlocking {
        assertEquals(Distractions(), testGraph().channels.distractions().first())
        assertTrue(testGraph().prefs.prefValue(CommentsBelowPref))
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

    @Test fun upNextListsARepeatedRelatedIdOnce() {
        val twice = related.copy(related = related.related + related.related.first())
        assertEquals(listOf("v", "s", "l"), Distractions().upNext(twice).items.map { it.id })
    }

    @Test fun upNextFollowsThePref() = runBlocking {
        val l = testGraph()
        assertEquals(3, l.channels.upNext(related).first().items.size)
        l.prefs.set(HideUpNextPref, true)
        assertTrue(l.channels.upNext(related).first().hidden)
    }

    @Test fun hidesTabsForShortsAndLives() {
        assertTrue(Distractions(hideShorts = true).hidesTab(CreatorTab.SHORTS))
        assertFalse(Distractions(hideShorts = true).hidesTab(CreatorTab.LIVE))
        assertTrue(Distractions(hideLives = true).hidesTab(CreatorTab.LIVE))
        assertFalse(Distractions(hideShorts = true, hideLives = true).hidesTab(CreatorTab.VIDEOS))
    }

    @Test fun localChannelItemsLeaveOutHiddenOnes() = runBlocking {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c", "n")))
        l.db.feed().upsertAll(items)
        assertEquals(3, l.channels.visibleLocalItems("a", "c").first().size)
        l.prefs.set(HideShortsPref, true)
        assertEquals(listOf("video", "live"), l.channels.visibleLocalItems("a", "c").first().map { it.itemId })
    }
}
