package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CREATOR_BUNDLE = """globalThis.extension = {
  async creator(id) { if (id === "dead") throw new Error("gone"); return { id, name: "Chan", url: "https://e/c", avatar: "a", banner: "b", description: "d", subscribers: 1200 }; },
  async uploads(id, cursor) { return cursor
    ? { items: [{ id: "u2", type: "video", title: "U2", url: "https://e/2" }] }
    : { items: [{ id: "u1", type: "video", title: "U1", url: "https://e/1" }], nextCursor: "p2" }; } };"""

private const val TABS_BUNDLE = """globalThis.extension = {
  async creator(id) {
    if (id === "flaky") { const n = Number(store.get("n") ?? 0); store.set("n", String(n + 1)); if (n > 0) throw new Error("boom"); }
    return { id, name: "T", url: "https://e/t", tabs: ["videos","shorts","live","playlists","community"], tags: ["jazz", "live music"] }; },
  async uploads(id, cursor) { return { items: [{ id: "m1", type: "video", title: "M", url: "https://e/m", membersOnly: true }], nextCursor: cursor ? undefined : "p2" }; },
  async tabItems(id, tab, cursor) { return { items: [{ id: tab + "1", type: "video", title: tab, url: "https://e/" + tab, membersOnly: true }] }; },
  async playlists(id, cursor) { return { items: [{ id: "pl1", title: "PL", url: "https://e/pl" }] }; },
  async playlist(pid, cursor) { return cursor ? { items: [{ id: pid + "b", type: "video", title: "B", url: "https://e/b" }] } : { items: [{ id: pid + "a", type: "video", title: "A", url: "https://e/a" }], nextCursor: "p2" }; },
  async posts(id, cursor) { return cursor ? { items: [{ id: "post2", url: "https://e/p2" }] } : { items: [{ id: "post1", url: "https://e/p1", text: "hi" }], nextCursor: "p2" }; } };"""

private const val SEARCH_BUNDLE = """globalThis.extension = { async search(q) { return { items: [] }; } };"""

private const val REPO = "https://repo.test/index.json"

class ChannelTest {
    private suspend fun graph(clock: () -> Long = { 1_000_000L }): TestGraph {
        val keys = Keys()
        val l = testGraph(clock = clock)
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        suspend fun install(id: String, caps: Set<Capability>, code: String) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), caps, audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
        }
        install("c.ext", setOf(Capability.CREATOR), CREATOR_BUNDLE)
        install("t.ext", setOf(Capability.CREATOR), TABS_BUNDLE)
        install("s.ext", setOf(Capability.SEARCH), SEARCH_BUNDLE)
        return l
    }

    private fun feedItem(source: String, creatorId: String, id: String) = FeedItem(source, id, creatorId, creatorId, ContentType.VIDEO, id, "https://e/$id")

    @Test fun creatorChannel() = runBlocking<Unit> {
        val l = graph()
        assertTrue(l.channels.supportsCreator("c.ext"))
        assertEquals(
            ChannelInfo("c.ext", "ch1", "Chan", "https://e/c", "a", "b", "d", 1200, hasUploads = true, tabs = listOf(CreatorTab.VIDEOS)),
            l.channels.info("c.ext", "ch1"),
        )
        val first = l.channels.uploads("c.ext", "ch1")
        assertEquals(listOf("u1"), first.items.map { it.id })
        assertEquals("p2", first.nextCursor)
        val second = l.channels.uploads("c.ext", "ch1", first.nextCursor)
        assertEquals(listOf("u2"), second.items.map { it.id })
        assertNull(second.nextCursor)
        assertFailsWith<ExtensionRejected> { l.channels.uploads("missing", "ch1") }
    }

    @Test fun creatorFails() = runBlocking<Unit> {
        val info = graph().channels.info("c.ext", "dead", "Fallback")
        assertEquals("Fallback", info.name)
        assertTrue(info.hasUploads)
        assertNotNull(info.error)
    }

    @Test fun noCreatorCapability() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription("s.ext", "ch1", "Row", url = "https://e/row", avatar = "ra"))
        l.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod", avatar = "pa"))
        assertFalse(l.channels.supportsCreator("s.ext"))
        assertFalse(l.channels.supportsCreator(RSS_SOURCE))
        assertFalse(l.channels.supportsCreator("missing"))
        assertEquals(ChannelInfo("s.ext", "ch1", "Row", url = "https://e/row", avatar = "ra"), l.channels.info("s.ext", "ch1", "Fallback"))
        val rss = l.channels.info(RSS_SOURCE, "https://p/feed")
        assertEquals(listOf("Pod", "pa"), listOf(rss.name, rss.avatar))
        assertFalse(rss.hasUploads)
        assertNull(rss.error)
        assertEquals("x", l.channels.info("missing", "x").name)
    }

    @Test fun localItemsAndUnsubscribe() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription("s.ext", "a", "A"))
        l.db.subscriptions().upsert(Subscription("s.ext", "b", "B"))
        l.db.feed().upsertAll(listOf(feedItem("s.ext", "a", "a1"), feedItem("s.ext", "b", "b1")))
        assertEquals(listOf("a1"), l.channels.localItems("s.ext", "a").first().map { it.itemId })
        assertEquals("A", l.subscriptions.of("s.ext", "a").first()?.name)

        l.subscriptions.remove("s.ext", "a")
        assertNull(l.subscriptions.of("s.ext", "a").first())
        assertEquals(emptyList(), l.channels.localItems("s.ext", "a").first())
        assertEquals(listOf("b1"), l.db.feed().observe().first().map { it.itemId })
    }

    @Test fun tabsFromCreator() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod"))
        assertEquals(
            listOf(CreatorTab.VIDEOS, CreatorTab.SHORTS, CreatorTab.LIVE, CreatorTab.PLAYLISTS, CreatorTab.COMMUNITY),
            l.channels.info("t.ext", "tabs").tabs,
        )
        assertEquals(listOf(CreatorTab.VIDEOS), l.channels.info("c.ext", "ch1").tabs)
        assertEquals(emptyList(), l.channels.info(RSS_SOURCE, "https://p/feed").tabs)
    }

    @Test fun channelTabRoutes() = runBlocking<Unit> {
        val l = graph()
        assertEquals(listOf("m1"), l.channels.tab("t.ext", "tabs", CreatorTab.VIDEOS).items.map { it.id })
        assertEquals("p2", l.channels.tab("t.ext", "tabs", CreatorTab.VIDEOS).nextCursor)
        assertEquals(listOf("shorts1"), l.channels.tab("t.ext", "tabs", CreatorTab.SHORTS).items.map { it.id })
        assertEquals(listOf("live1"), l.channels.tab("t.ext", "tabs", CreatorTab.LIVE).items.map { it.id })
        assertEquals(listOf("pl1"), l.channels.tab("t.ext", "tabs", CreatorTab.PLAYLISTS).playlists.map { it.id })
        val posts = l.channels.tab("t.ext", "tabs", CreatorTab.COMMUNITY)
        assertEquals(listOf("post1"), posts.posts.map { it.id })
        assertEquals("p2", posts.nextCursor)
        assertNull(l.channels.tab("t.ext", "tabs", CreatorTab.COMMUNITY, "p2").nextCursor)
        val pl = l.channels.remotePlaylist("t.ext", "x")
        assertEquals(listOf("xa"), pl.items.map { it.id })
        assertEquals(listOf("xb"), l.channels.remotePlaylist("t.ext", "x", pl.nextCursor).items.map { it.id })
        assertFailsWith<ExtensionRejected> { l.channels.tab("missing", "tabs", CreatorTab.VIDEOS) }
    }

    @Test fun cacheStaleWhileRevalidate() = runBlocking<Unit> {
        var now = 1_000_000L
        val l = graph { now }
        assertNull(l.channels.cachedInfo("t.ext", "tabs"))
        assertNull(l.channels.cachedTab("t.ext", "tabs", CreatorTab.VIDEOS))
        val info = l.channels.info("t.ext", "tabs")
        val first = l.channels.tab("t.ext", "tabs", CreatorTab.VIDEOS)
        assertEquals(info, l.channels.cachedInfo("t.ext", "tabs"))
        assertEquals(listOf("jazz", "live music"), l.channels.cachedInfo("t.ext", "tabs")?.tags)
        assertEquals(first, l.channels.cachedTab("t.ext", "tabs", CreatorTab.VIDEOS))
        l.channels.tab("t.ext", "tabs", CreatorTab.VIDEOS, "p2")
        assertEquals(first, l.channels.cachedTab("t.ext", "tabs", CreatorTab.VIDEOS))

        val ok = l.channels.info("t.ext", "flaky")
        assertEquals(ok, l.channels.info("t.ext", "flaky"), "a fresh header does not ask the source")
        now += ReuseHeaders.DAY_1.minutes * 60_000
        val failed = l.channels.info("t.ext", "flaky")
        assertNotNull(failed.error)
        assertEquals(ok, failed.copy(error = null))
        assertEquals(5, failed.tabs.size)
    }

    @Test fun membersOnlyMapping() = runBlocking<Unit> {
        val l = graph()
        l.subscriptions.subscribe("t.ext", CreatorRef("tabs", "T"), emptySet())
        assertTrue(l.db.feed().observeByCreator("t.ext", "tabs").first().single().membersOnly)
        assertTrue(Item("i", ContentType.VIDEO, "t", "https://e/i", membersOnly = true).toPlayItem("s").membersOnly)
    }

    @Test fun aHeaderKeptFromBeforeStillSaysWhereItsMediaIs() = runBlocking {
        val own = FakeBuiltInSources("@own", listOf("harbor")).apply {
            media = object : MediaSource {
                override suspend fun place(creatorId: String) = MediaPlace.FIRST
                override suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?) = MediaPage(emptyList(), null)
            }
        }
        val l = testGraph(builtInSources = listOf(own))
        assertEquals(MediaPlace.FIRST, l.channels.info("@own", "harbor").media)
        val opened = own.opened
        assertEquals(MediaPlace.FIRST, l.channels.info("@own", "harbor").media)
        assertEquals(opened, own.opened)
    }
}
