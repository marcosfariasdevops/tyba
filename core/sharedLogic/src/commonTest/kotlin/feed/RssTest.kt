package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.encodeTranscripts
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val PODCAST = """<?xml version="1.0"?>
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel>
<title>Pod</title><link>https://pod.example</link><itunes:image href="https://pod.example/c.jpg"/>
<item><title>One</title><guid>g1</guid><enclosure url="https://pod.example/1.mp3" type="audio/mpeg"/>
<itunes:duration>1:02:03</itunes:duration><pubDate>Mon, 02 Jan 2023 10:00:00 GMT</pubDate></item>
<item><title>Two</title><enclosure url="https://pod.example/2.mp3" type="audio/mpeg"/>
<itunes:image href="https://pod.example/2.jpg"/><pubDate>Mon, 02 Jan 2023 10:00:00 PST</pubDate></item>
</channel></rss>"""

private const val ATOM = """<feed xmlns="http://www.w3.org/2005/Atom" xmlns:media="http://search.yahoo.com/mrss/">
<title>Chan</title><link rel="alternate" href="https://yt.example/c"/>
<entry><id>yt:1</id><title>Vid</title><link rel="alternate" href="https://yt.example/v1"/>
<published>2023-01-02T10:00:00+00:00</published>
<media:group><media:thumbnail url="https://yt.example/t.jpg"/></media:group></entry></feed>"""

private const val EVERY_FIELD = """<rss xmlns:itunes="i" xmlns:media="m" xmlns:podcast="p"><channel><title>Pod</title><link>https://pod.example</link>
<itunes:image href="https://pod.example/c.jpg"/>
<item><title>One</title><guid>g1</guid><link>https://pod.example/one</link><enclosure url="https://pod.example/1.mp3" type="audio/mpeg"/>
<itunes:duration>1:02:03</itunes:duration><pubDate>Mon, 02 Jan 2023 10:00:00 GMT</pubDate>
<podcast:chapters url="https://pod.example/1.json" type="application/json+chapters"/>
<podcast:transcript url="https://pod.example/1.vtt" type="text/vtt"/></item>
<item><title>Two</title><link>https://pod.example/two</link><media:content url="https://pod.example/2.mp4" type="video/mp4"/>
<media:thumbnail url="https://pod.example/2.jpg"/></item></channel></rss>"""

private const val NOW = 2_000_000_000_000L

class RssTest {
    @Test fun podcast() {
        val f = parseFeed("https://pod.example/feed", PODCAST, NOW)
        assertEquals("Pod", f.title)
        assertEquals("https://pod.example/c.jpg", f.image)
        val (a, b) = f.items
        assertEquals("https://pod.example/feed#g1", a.itemId)
        assertEquals(ContentType.PODCAST, a.type)
        assertEquals(3723L, a.durationSeconds)
        assertEquals(1_672_653_600_000L, a.publishedAtMillis)
        assertEquals("https://pod.example/c.jpg", a.thumbnail)
        assertEquals("https://pod.example/feed#https://pod.example/2.mp3", b.itemId)
        assertEquals("https://pod.example/2.jpg", b.thumbnail)
        assertEquals(1_672_653_600_000L + 8 * 3_600_000L, b.publishedAtMillis)
    }

    // why: rows of a feed that does not change are written again only when the version changes, so another result here needs a new version too
    @Test fun anotherResultNeedsAnotherParserVersion() {
        val feed = "https://pod.example/feed"
        val one = FeedItem(
            RSS_SOURCE, "$feed#g1", feed, "Pod", ContentType.PODCAST, "One", "https://pod.example/1.mp3", "https://pod.example/c.jpg", 3723, 1_672_653_600_000, NOW,
            chaptersUrl = "https://pod.example/1.json", transcripts = encodeTranscripts(listOf(TranscriptRef("https://pod.example/1.vtt", "text/vtt"))),
        )
        val two = FeedItem(RSS_SOURCE, "$feed#https://pod.example/2.mp4", feed, "Pod", ContentType.VIDEO, "Two", "https://pod.example/2.mp4", "https://pod.example/2.jpg", fetchedAtMillis = NOW)
        val atom = FeedItem(
            RSS_SOURCE, "$feed#yt:1", feed, "Chan", ContentType.VIDEO, "Vid", "https://yt.example/v1", "https://yt.example/t.jpg",
            publishedAtMillis = 1_672_653_600_000, fetchedAtMillis = NOW,
        )
        val message = "parseFeed gives other rows: raise FEED_PARSER_VERSION, or feeds that do not change keep the old ones, then change this test"
        assertEquals(1 to listOf(one, two, atom), FEED_PARSER_VERSION to listOf(EVERY_FIELD, ATOM).flatMap { parseFeed(feed, it, NOW).items }, message)
    }

    @Test fun futureDatesAreClampedToNow() {
        val xml = PODCAST.replace("Mon, 02 Jan 2023 10:00:00 GMT", "Fri, 02 Jan 2099 10:00:00 GMT")
        assertEquals(1_000L, parseFeed("https://pod.example/feed", xml, 1_000).items.first().publishedAtMillis)
    }

    @Test fun lenientDateShapes() {
        val expected = 1_672_653_600_000L
        fun at(d: String) = parseFeed("https://pod.example/feed", PODCAST.replace("Mon, 02 Jan 2023 10:00:00 GMT", d), NOW).items.first().publishedAtMillis
        assertEquals(expected, at("Tue, 02 Jan 2023 10:00:00 GMT"))
        assertEquals(expected, at("2023-01-02T10:00:00Z"))
        assertEquals(expected, at("2023-01-02T10:00:00"))
        assertEquals(expected, at("2023-01-02 10:00:00"))
        assertEquals(expected, at("02 January 2023 10:00:00 +0000"))
        assertEquals(expected, at("Mon, 02 Jan 2023 10:00:00 UTC"))
        assertEquals(1_672_617_600_000L, at("2023-01-02"))
        assertEquals(1_672_617_600_000L, at("2 January 2023"))
    }

    @Test fun atomEnclosureLink() {
        val xml = ATOM.replace("<published>", "<link rel=\"enclosure\" href=\"https://x/a.mp3\" type=\"audio/mpeg\"/><published>")
            .replace("<media:group><media:thumbnail url=\"https://yt.example/t.jpg\"/></media:group>", "")
        val i = parseFeed("https://yt.example/feed", xml, NOW).items.single()
        assertEquals("https://x/a.mp3", i.url)
        assertEquals(ContentType.PODCAST, i.type)
    }

    @Test fun futureDateKeepsTheFirstSeenTime() = runTest {
        val xml = PODCAST.replace("Mon, 02 Jan 2023 10:00:00 GMT", "Fri, 02 Jan 2099 10:00:00 GMT")
        var t = 5_000L
        val lib = testGraph(HttpClient(MockEngine { respond(xml) }) { expectSuccess = true }, clock = { t })
        lib.subscriptions.addRssFeed("https://pod.example/feed")
        t = 9_000L
        val again = lib.get<RssFeeds>().fetch("https://pod.example/feed").items.first()
        assertEquals(5_000L, again.publishedAtMillis)
    }

    @Test fun atomVideo() {
        val f = parseFeed("https://yt.example/feed", ATOM, NOW)
        assertEquals("https://yt.example/c", f.link)
        val i = f.items.single()
        assertEquals(ContentType.VIDEO, i.type)
        assertEquals("https://yt.example/v1", i.url)
        assertEquals("https://yt.example/t.jpg", i.thumbnail)
        assertEquals(1_672_653_600_000L, i.publishedAtMillis)
    }

    @Test fun nonFeedThrows() {
        assertFailsWith<IllegalArgumentException> { parseFeed("u", "<html><body/></html>", 0) }
    }

    @Test fun normalize() {
        assertEquals("https://a.com/x", normalizeFeedUrl(" a.com/x "))
        assertFailsWith<IllegalArgumentException> { normalizeFeedUrl("ftp://a.com") }
    }

    @Test fun failedStatusAndHugeBodyAreRejected() = runTest {
        val down = testGraph(HttpClient(MockEngine { respond("", io.ktor.http.HttpStatusCode.NotFound) }))
        assertTrue(assertFailsWith<IllegalArgumentException> { down.get<RssFeeds>().fetch("https://h/f") }.message!!.contains("404"))
        val huge = "x".repeat(8 * 1024 * 1024 + 1)
        val big = testGraph(HttpClient(MockEngine { respond(huge) }))
        assertTrue(assertFailsWith<IllegalArgumentException> { big.get<RssFeeds>().fetch("https://h/f") }.message!!.contains("8 MB"))
    }

    @Test fun addsFeed() = runTest {
        val lib = testGraph(HttpClient(MockEngine { respond(PODCAST) }) { expectSuccess = true })
        val sub = lib.subscriptions.addRssFeed("pod.example/feed")
        assertEquals("https://pod.example/feed", sub.creatorId)
        assertNotNull(lib.db.subscriptions().get(RSS_SOURCE, sub.creatorId))
        assertEquals(2, lib.db.feed().observe().first().size)
    }

    @Test fun addingAFollowedFeedAgainKeepsItHiddenFromTheInbox() = runTest {
        val lib = testGraph(HttpClient(MockEngine { respond(PODCAST) }) { expectSuccess = true })
        val sub = lib.subscriptions.addRssFeed("pod.example/feed")
        assertTrue(sub.showInInbox)
        lib.subscriptions.setShowInInbox(sub, false)
        assertFalse(lib.subscriptions.addRssFeed("pod.example/feed").showInInbox)
    }
}
