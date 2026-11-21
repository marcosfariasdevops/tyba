package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicInteger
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

    private suspend fun filtered(): Library {
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(items.map { Subscription(it.source, it.creatorId, it.creatorId) }.distinct())
        l.db.feed().upsertAll(items)
        return l
    }

    private suspend fun Library.ids(g: Group?, m: Set<SubKey> = emptySet(), f: FeedFilter = none): List<String> {
        val id = g?.let { createGroup(it.name, it.types, it.sources, it.allChannels, m) }
        val got = feed(f.copy(groupId = id)).first().map { it.itemId }.sorted()
        id?.let { deleteGroup(it) }
        return got
    }

    @Test fun groupIncludesAppliesSourcesToExplicitMembers() {
        val g = Group(1, "g", 0, sources = setOf("a"))
        assertTrue(g.includes("a", member = true))
        assertTrue(!g.includes("b", member = true))
        assertTrue(!g.includes("a", member = false))
        assertTrue(g.copy(allChannels = true).includes("a", member = false))
        assertTrue(!g.copy(allChannels = true).includes("b", member = false))
        assertTrue(Group(1, "g", 0).includes("b", member = true))
    }

    @Test fun filtering() = runBlocking<Unit> {
        val l = filtered()
        assertEquals(listOf("1", "2", "3", "4"), l.ids(null))
        assertEquals(listOf("1"), l.ids(Group(1, "g", 0), setOf(SubKey("a", "c1"))))
        assertEquals(listOf("2", "3"), l.ids(Group(1, "g", 0, types = setOf(ContentType.PODCAST), allChannels = true)))
        assertEquals(emptyList(), l.ids(Group(1, "g", 0)))
        assertEquals(listOf("3", "4"), l.ids(Group(1, "g", 0, sources = setOf("b"), allChannels = true)))
        val g = Group(1, "g", 0, sources = setOf("b"), allChannels = true)
        assertEquals(listOf("3"), l.ids(g, f = FeedFilter(types = setOf(ContentType.PODCAST))))
        assertEquals(listOf("4"), l.ids(g, f = FeedFilter(types = setOf(ContentType.VIDEO), sources = setOf("b"))))
        assertEquals(listOf("2"), l.ids(Group(1, "g", 0, types = setOf(ContentType.PODCAST)), setOf(SubKey("a", "c1"), SubKey("a", "c2"))))
        assertEquals(listOf("1", "4"), l.ids(null, f = FeedFilter(types = setOf(ContentType.VIDEO, ContentType.LIVE))))
        assertEquals(listOf("1", "2"), l.ids(null, f = FeedFilter(sources = setOf("a"))))
    }

    @Test fun textMatchesTitleOrChannelWithinTheFilter() = runBlocking<Unit> {
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "Cooking Club"), Subscription("a", "c2", "Tech"), Subscription("b", "c3", "Tech")))
        l.db.feed().upsertAll(listOf(
            FeedItem("a", "1", "c1", "Cooking Club", ContentType.VIDEO, "Pasta night", "u1", publishedAtMillis = 3),
            FeedItem("a", "2", "c2", "Tech", ContentType.PODCAST, "New pasta maker", "u2", publishedAtMillis = 2),
            FeedItem("b", "3", "c3", "Tech", ContentType.VIDEO, "Kernel 100% done", "u3", publishedAtMillis = 1),
        ))
        suspend fun ids(text: String, f: FeedFilter = none) = l.feed(f, text = text).first().map { it.itemId }
        assertEquals(listOf("1", "2"), ids("PASTA"))
        assertEquals(listOf("1"), ids("cooking"))
        assertEquals(listOf("2", "3"), ids("tech"))
        assertEquals(listOf("2"), ids("pasta", FeedFilter(types = setOf(ContentType.PODCAST))))
        assertEquals(listOf("3"), ids("100%"))
        assertEquals(emptyList(), ids("_"))
        assertEquals(listOf("1", "2", "3"), ids("  "))
    }

    @Test fun tiedItemsKeepTheirOrderAsTheLimitGrows() = runBlocking<Unit> {
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "c1", "c1"), Subscription("b", "c1", "c1")))
        l.db.feed().upsertAll((0 until 30).map { item("i$it", source = if (it % 2 == 0) "a" else "b", at = 5) })
        val all = l.feed(none, limit = 30).first()
        assertEquals(all.sortedWith(newestFirst), all)
        for (n in listOf(5, 10, 20)) assertEquals(all.take(n), l.feed(none, limit = n).first())
    }

    @Test fun nameMatchGroupFollowsSubscriptionNames() = runBlocking<Unit> {
        val l = filtered()
        val id = l.createGroup("C1", rule = GroupRule(setOf(RuleField.NAME), "C1"))
        val narrowed = l.createGroup("C1 on b", sources = setOf("b"), rule = GroupRule(setOf(RuleField.NAME), "c1"))
        suspend fun ids(g: Long) = l.feed(none.copy(groupId = g)).first().map { it.itemId }.sorted()
        assertEquals(listOf("1", "4"), ids(id))
        assertEquals(listOf("4"), ids(narrowed))
        l.db.subscriptions().insertIgnore(listOf(Subscription("a", "x9", "Another c1 fan")))
        l.db.feed().upsertAll(listOf(item("5", "a", "x9")))
        assertEquals(listOf("1", "4", "5"), ids(id))
        assertEquals(listOf("1", "4"), l.ids(Group(1, "g", 0), setOf(SubKey("a", "c1"), SubKey("b", "c1"))))
    }

    @Test fun feedHonoursTheLimitAndFollowsGroupEdits() = runBlocking<Unit> {
        val l = filtered()
        assertEquals(2, l.feed(none, limit = 2).first().map { it.itemId }.distinct().size)
        val id = l.createGroup("g", members = listOf(SubKey("a", "c1")))
        val group = l.feed(FeedFilter(groupId = id))
        assertEquals(listOf("1"), group.first().map { it.itemId })
        l.setGroupsOf(SubKey("b", "c3"), setOf(id))
        assertEquals(listOf("1", "3"), group.first().map { it.itemId }.sorted())
        l.deleteGroup(id)
        assertEquals(4, group.first().size)
    }

    @Test fun feedFlowOrdersAndUpdates() = runBlocking<Unit> {
        val l = testLibrary()
        for (k in listOf("c1", "c2")) l.db.subscriptions().upsert(Subscription("a", k, k))
        l.db.feed().upsertAll(listOf(item("old", at = 1), item("none", at = null), item("new", "a", "c2", at = 9)))
        assertEquals(listOf("new", "old", "none"), l.feed(none).first().map { it.itemId })
        assertEquals(listOf("new", "old"), l.feed(none, limit = 2).first().map { it.itemId })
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

    @Test fun refreshWritesInBatchesNotPerSubscription() = runBlocking<Unit> {
        val n = 120
        val l = testLibrary(HttpClient(MockEngine { req ->
            val p = req.url.encodedPath
            respond("<rss><channel><title>T</title><item><title>One</title><link>https://x$p</link><guid>g$p</guid></item></channel></rss>")
        }) { expectSuccess = true })
        l.db.subscriptions().insertIgnore((0 until n).map { Subscription(RSS_SOURCE, "https://h/$it", "S$it") })
        val emissions = AtomicInteger()
        val watch = launch(Dispatchers.Default) { l.feed(none, limit = n).collect { emissions.incrementAndGet() } }
        assertEquals(n, l.refresh().refreshed)
        withTimeout(5_000) { l.feed(none, limit = n).first { it.size == n } }
        delay(300)
        watch.cancel()
        assertTrue(emissions.get() <= 2 + n / WRITE_BATCH + 2, "feed emitted ${emissions.get()} times for $n subscriptions")
        assertTrue(l.db.subscriptions().list().all { it.lastRefreshMillis != null && it.lastError == null })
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

    @Test fun refreshTalliesTheSameWithSmartPlaylistsCollecting() = runBlocking<Unit> {
        val l = mixedLibrary()
        val all = l.createSmartPlaylist("All", SmartRules())
        val none = l.createSmartPlaylist("None", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "no such title"))))
        val r = l.refresh()
        assertEquals(RefreshResult(2, r.failed, 1), r)
        assertEquals(setOf(SubKey(RSS_SOURCE, "https://h/bad")), r.failed.keys)
        assertEquals(setOf("u1", "u2"), l.db.playlists().entries(all).filter { it.source == "test.ext" }.map { it.itemId }.toSet())
        assertEquals(3, l.db.playlists().entries(all).size)
        assertTrue(l.db.playlists().entries(none).isEmpty())
        val subs = l.db.subscriptions().list().associateBy { it.creatorId }
        assertNotNull(subs.getValue("https://h/bad").lastError)
        assertNotNull(subs.getValue("https://h/good").lastRefreshMillis)
        assertNotNull(subs.getValue("ch1").lastRefreshMillis)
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

    private fun rssLibrary(now: () -> Long): Library = testLibrary(
        HttpClient(MockEngine { respond(RSS) }) { expectSuccess = true }, clock = now,
    )

    @Test fun smartRefreshSkipsWhatIsNotDueAndRefreshAllDoesNot() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = rssLibrary { now }
        l.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/one", "One")))
        assertEquals(1, l.refresh().refreshed)
        now += 60_000
        val second = l.refresh()
        assertEquals(0, second.refreshed)
        assertEquals(1, second.skipped)
        assertEquals(1, l.refresh(RefreshMode.ALL).refreshed)
        l.set(SmartUpdatesPref, false)
        assertEquals(1, l.refresh().refreshed)
    }

    @Test fun refreshStateIsSharedWhileARoundRuns() = runBlocking<Unit> {
        val l = rssLibrary { 1_000_000L }
        l.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/one", "One")))
        val seen = mutableListOf<Boolean>()
        l.refresh { seen += l.updates.value.running }
        assertTrue(seen.all { it } && seen.isNotEmpty())
        assertTrue(!l.updates.value.running)
    }

    @Test fun sourceLimitStopsTheSourceWithoutFailing() = runBlocking<Unit> {
        val keys = Keys()
        val mb = lenientJson.encodeToString(manifest())
        val bundle = """globalThis.extension = { async uploads(id) {
            const res = await http.get("https://example.org/u/" + id);
            if (res.status !== 200) throw new Error("refused " + res.status);
            return { items: [] }; } };"""
        val l = testLibrary(extensionHttp = io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher {
            io.gitlab.marcosfariasdev.tyba.core.extension.HttpResponse(it.url, 429, mapOf("retry-after" to "120"), "")
        })
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
        )
        l.db.subscriptions().insertIgnore(listOf(Subscription("test.ext", "ch1", "One", addedAtMillis = 1), Subscription("test.ext", "ch2", "Two", addedAtMillis = 2)))
        val r = l.refresh()
        assertTrue(r.failed.isEmpty(), "a source limit is not a failure: ${r.failed}")
        val subs = l.db.subscriptions().list().associateBy { it.creatorId }
        val retryAt = assertNotNull(subs.getValue("ch1").sourceLimitRetryAt())
        assertTrue(retryAt in 1_000_000L + 60_000..1_000_000L + 120_000, "retry at $retryAt")
        assertNull(subs.getValue("ch2").lastRefreshMillis)
        assertTrue(l.subscriptions.failed().first().isEmpty())
        assertEquals(retryAt, l.sourceStats("test.ext").first().retryAtMillis)
        l.retries.values.forEach { it.cancel() }
    }
}
