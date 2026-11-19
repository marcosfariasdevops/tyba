package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(id: String, source: String = "a", creator: String = "c1", type: ContentType = ContentType.VIDEO, at: Long? = 1) =
    FeedItem(source, id, creator, "n", type, id, "https://x/$id", publishedAtMillis = at)

private const val RSS = """<rss><channel><title>T</title><item><title>One</title><link>https://x/1</link><guid>g1</guid></item></channel></rss>"""
private const val BUNDLE = """globalThis.extension = { async uploads(id) { return { items: [
  { id: "u1", type: "video", title: "U1", url: "https://e/1", publishedAtMillis: 5 },
  { id: "u2", type: "video", title: "U2", url: "https://e/2", creator: { id: "z", name: "Zed" } } ] }; } };"""

class FeedTest {
    private val items = listOf(
        item("1", "a", "c1", ContentType.VIDEO), item("2", "a", "c2", ContentType.PODCAST),
        item("3", "b", "c3", ContentType.PODCAST), item("4", "b", "c1", ContentType.VIDEO),
    )
    private val none = FeedFilter()

    private fun ids(g: Group?, m: Set<SubKey>, f: FeedFilter = none) = filterFeed(items, g, m, f).map { it.itemId }

    @Test fun groupIncludesAppliesSourcesToExplicitMembers() {
        val g = Group(1, "g", 0, sources = setOf("a"))
        assertTrue(g.includes("a", member = true))
        assertTrue(!g.includes("b", member = true))
        assertTrue(!g.includes("a", member = false))
        assertTrue(g.copy(allChannels = true).includes("a", member = false))
        assertTrue(!g.copy(allChannels = true).includes("b", member = false))
        assertTrue(Group(1, "g", 0).includes("b", member = true))
    }

    @Test fun filtering() {
        assertEquals(listOf("1", "2", "3", "4"), ids(null, emptySet()))
        assertEquals(listOf("1"), ids(Group(1, "g", 0), setOf(SubKey("a", "c1"))))
        assertEquals(listOf("2", "3"), ids(Group(1, "g", 0, types = setOf(ContentType.PODCAST), allChannels = true), emptySet()))
        assertEquals(emptyList(), ids(Group(1, "g", 0), emptySet()))
        assertEquals(listOf("3", "4"), ids(Group(1, "g", 0, sources = setOf("b"), allChannels = true), emptySet()))
        val g = Group(1, "g", 0, sources = setOf("b"), allChannels = true)
        assertEquals(listOf("3"), ids(g, emptySet(), FeedFilter(types = setOf(ContentType.PODCAST))))
        assertEquals(listOf("4"), ids(g, emptySet(), FeedFilter(types = setOf(ContentType.VIDEO), sources = setOf("b"))))
    }

    @Test fun feedFlowOrdersAndUpdates() = runBlocking<Unit> {
        val l = testLibrary()
        for (k in listOf("c1", "c2")) l.db.subscriptions().upsert(Subscription("a", k, k))
        l.db.feed().upsertAll(listOf(item("old", at = 1), item("none", at = null), item("new", "a", "c2", at = 9)))
        assertEquals(listOf("new", "old", "none"), l.feed(none).first().map { it.itemId })
        l.db.feed().upsertAll(listOf(item("newer", at = 20)))
        assertEquals("newer", l.feed(none).first().first().itemId)
        assertEquals(4, l.feed(FeedFilter(groupId = 99)).first().size) // deleted group acts as no group
    }

    private var badOk = false

    private suspend fun mixedLibrary(): Library {
        val keys = Keys()
        val man = manifest()
        val mb = lenientJson.encodeToString(man)
        val l = testLibrary(HttpClient(MockEngine { req ->
            if (req.url.encodedPath == "/good" || (badOk && req.url.encodedPath == "/bad")) respond(RSS) else respond("", HttpStatusCode.InternalServerError)
        }) { expectSuccess = true })
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        l.db.subscriptions().insertIgnore(listOf(
            Subscription(RSS_SOURCE, "https://h/good", "Good"), Subscription(RSS_SOURCE, "https://h/bad", "Bad"),
            Subscription("youtube", "yt1", "Yt"), Subscription("test.ext", "ch1", "Chan"),
        ))
        return l
    }

    @Test fun refreshPrunesOldItems() = runBlocking<Unit> {
        val day = 86_400_000L
        val l = testLibrary(now = 200 * day)
        l.db.subscriptions().upsert(Subscription("a", "c1", "c1"))
        l.db.feed().upsertAll(listOf(item("old").copy(fetchedAtMillis = 200 * day - 91 * day), item("fresh").copy(fetchedAtMillis = 200 * day - 1 * day)))
        l.refresh()
        assertEquals(listOf("fresh"), l.db.feed().observe().first().map { it.itemId })
    }

    @Test fun refreshReportsProgress() = runBlocking<Unit> {
        val seen = java.util.Collections.synchronizedList(mutableListOf<RefreshProgress>())
        mixedLibrary().refresh { seen += it }
        val all = seen.toList()
        assertEquals(RefreshProgress(0, 4), all.first())
        assertEquals(RefreshProgress(4, 4), all.last())
        assertTrue(all.all { it.total == 4 })
        assertTrue(all.zipWithNext().all { (a, b) -> a.done <= b.done })
    }

    @Test fun refreshMixed() = runBlocking<Unit> {
        val l = mixedLibrary()
        val r = l.refresh()
        assertEquals(2, r.refreshed)
        assertEquals(1, r.noExtension)
        assertEquals(setOf(SubKey(RSS_SOURCE, "https://h/bad")), r.failed.keys)
        val all = l.db.feed().observe().first()
        assertEquals(setOf("u1", "u2"), all.filter { it.source == "test.ext" }.map { it.itemId }.toSet())
        assertEquals("Zed", all.first { it.itemId == "u2" }.creatorName)
        assertEquals("Chan", all.first { it.itemId == "u1" }.creatorName)
        assertEquals(1, all.count { it.source == RSS_SOURCE })
        val subs = l.db.subscriptions().list().associateBy { it.creatorId }
        assertNotNull(subs.getValue("https://h/bad").lastError)
        assertNull(subs.getValue("https://h/good").lastError)
        assertNull(subs.getValue("ch1").lastError)
        assertNull(subs.getValue("yt1").lastRefreshMillis)
    }

    @Test fun failedListAndRetry() = runBlocking<Unit> {
        badOk = false
        val l = mixedLibrary()
        l.refresh()
        assertEquals(listOf("https://h/bad"), l.db.subscriptions().observeFailed().first().map { it.creatorId })
        badOk = true
        assertNull(l.refreshSubscription(RSS_SOURCE, "https://h/bad"))
        assertTrue(l.db.subscriptions().observeFailed().first().isEmpty())
        assertNotNull(l.refreshSubscription("youtube", "yt1"))
        assertEquals(listOf("yt1"), l.db.subscriptions().observeFailed().first().map { it.creatorId })
        assertEquals("not subscribed", l.refreshSubscription("youtube", "nope"))
    }

    @Test fun refreshSubscriptionMissingExtension() = runBlocking<Unit> {
        val l = mixedLibrary()
        assertEquals("extension not installed: youtube", l.refreshSubscription("youtube", "yt1"))
        assertEquals("extension not installed: youtube", l.db.subscriptions().list().first { it.creatorId == "yt1" }.lastError)
    }
}
