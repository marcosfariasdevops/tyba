package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.writeOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.youtubeChannelFromFeedUrl
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val YT = "https://www.youtube.com/feeds/videos.xml?channel_id=UC1"
private const val OPML = """<opml version="2.0"><head/><body>
<outline text="Tech"><outline text="Deep"><outline type="rss" text="A" xmlUrl="https://a.com/rss"/></outline>
<outline type="rss" title="Y" text="y" xmlUrl="$YT"/></outline>
<outline type="rss" text="Solo &amp; Co" xmlUrl="https://s.com/rss" htmlUrl="https://s.com"/>
<outline type="rss" text="A again" xmlUrl="https://a.com/rss"/></body></opml>"""

class OpmlTest {
    @Test fun parses() {
        val o = parseOpml(OPML)
        assertEquals(3, o.feeds.size)
        assertEquals("Solo & Co", o.feeds[2].title)
        assertEquals(listOf("Deep" to listOf("https://a.com/rss"), "Tech" to listOf(YT)), o.folders)
        assertEquals("UC1", youtubeChannelFromFeedUrl(YT))
        assertNull(youtubeChannelFromFeedUrl("https://a.com/rss"))
        assertEquals(true, runCatching { parseOpml("<x/>") }.isFailure)
    }

    @Test fun imports() = runTest {
        val lib = testGraph()
        lib.backup.importOpml(OPML)
        assertEquals(setOf("Deep", "Tech"), lib.db.groups().list().map { it.name }.toSet())
        assertEquals(setOf(YOUTUBE_SOURCE, RSS_SOURCE), lib.db.subscriptions().list().map { it.source }.toSet())
    }

    @Test fun importNormalizesRssUrlsAndSkipsBadOnes() = runTest {
        val lib = testGraph()
        val r = lib.backup.importOpml("""<opml version="2.0"><body><outline text="A" xmlUrl="example.com/feed.xml"/><outline text="B" xmlUrl="ftp://b.com/x"/></body></opml>""")
        assertEquals(listOf("https://example.com/feed.xml"), lib.db.subscriptions().list().map { it.creatorId })
        assertEquals(1, r.skipped)
    }

    @Test fun roundTrip() {
        val a = Subscription(RSS_SOURCE, "https://a.com/rss", "A <1>")
        val y = Subscription(YOUTUBE_SOURCE, "UC1", "Y")
        val s = Subscription(RSS_SOURCE, "https://s.com/rss", "S", url = "https://s.com")
        val x = Subscription("other", "z", "Z")
        val g1 = Group(1, "One", 0)
        val g2 = Group(2, "Two", 1)
        val all = Group(3, "All", 2, allChannels = true)
        val subs = listOf(a, y, s, x)
        val model = GroupedSubscriptions(
            listOf(g2, g1, all),
            listOf(GroupMember(1, a.source, a.creatorId), GroupMember(2, a.source, a.creatorId), GroupMember(2, y.source, y.creatorId)),
            subs,
            emptyList(),
        )
        val out = writeOpml(subs, model.groups, model::membersOf)
        val o = parseOpml(out)
        assertEquals(listOf("One" to listOf(a.creatorId), "Two" to listOf(a.creatorId, YT)), o.folders)
        assertEquals(3, o.feeds.size)
        assertEquals("A <1>", o.feeds.first().title)
        assertEquals("https://s.com", o.feeds.last().htmlUrl)
    }

    @Test fun feedHostMustBeYoutubeOrSubdomain() {
        fun id(h: String) = youtubeChannelFromFeedUrl("https://$h/feeds/videos.xml?channel_id=UC1")
        assertNull(id("evilyoutube.com"))
        for (h in listOf("youtube.com", "www.youtube.com", "m.youtube.com", "www.YouTube.com:443")) assertEquals("UC1", id(h))
    }
}
