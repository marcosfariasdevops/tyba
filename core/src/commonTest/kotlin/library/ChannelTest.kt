package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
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

private const val SEARCH_BUNDLE = """globalThis.extension = { async search(q) { return { items: [] }; } };"""

private const val REPO = "https://repo.test/index.json"

class ChannelTest {
    private suspend fun library(): Library {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        suspend fun install(id: String, caps: Set<Capability>, code: String) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "1.0.0", listOf("example.org"), caps))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
        }
        install("c.ext", setOf(Capability.CREATOR), CREATOR_BUNDLE)
        install("s.ext", setOf(Capability.SEARCH), SEARCH_BUNDLE)
        return l
    }

    private fun feedItem(source: String, creatorId: String, id: String) =
        FeedItem(source, id, creatorId, creatorId, ContentType.VIDEO, id, "https://e/$id")

    @Test fun creatorChannel() = runBlocking<Unit> {
        val l = library()
        assertTrue(l.supportsCreator("c.ext"))
        assertEquals(
            ChannelInfo("c.ext", "ch1", "Chan", "https://e/c", "a", "b", "d", 1200, hasUploads = true),
            l.channelInfo("c.ext", "ch1"),
        )
        val first = l.channelUploads("c.ext", "ch1")
        assertEquals(listOf("u1"), first.items.map { it.id })
        assertEquals("p2", first.nextCursor)
        val second = l.channelUploads("c.ext", "ch1", first.nextCursor)
        assertEquals(listOf("u2"), second.items.map { it.id })
        assertNull(second.nextCursor)
        assertFailsWith<ExtensionRejected> { l.channelUploads("missing", "ch1") }
    }

    @Test fun creatorFails() = runBlocking<Unit> {
        val info = library().channelInfo("c.ext", "dead", "Fallback")
        assertEquals("Fallback", info.name)
        assertTrue(info.hasUploads)
        assertNotNull(info.error)
    }

    @Test fun noCreatorCapability() = runBlocking<Unit> {
        val l = library()
        l.db.subscriptions().upsert(Subscription("s.ext", "ch1", "Row", url = "https://e/row", avatar = "ra"))
        l.db.subscriptions().upsert(Subscription(RSS_SOURCE, "https://p/feed", "Pod", avatar = "pa"))
        assertFalse(l.supportsCreator("s.ext"))
        assertFalse(l.supportsCreator(RSS_SOURCE))
        assertFalse(l.supportsCreator("missing"))
        assertEquals(ChannelInfo("s.ext", "ch1", "Row", url = "https://e/row", avatar = "ra"), l.channelInfo("s.ext", "ch1", "Fallback"))
        val rss = l.channelInfo(RSS_SOURCE, "https://p/feed")
        assertEquals(listOf("Pod", "pa"), listOf(rss.name, rss.avatar))
        assertFalse(rss.hasUploads)
        assertNull(rss.error)
        assertEquals("x", l.channelInfo("missing", "x").name)
    }

    @Test fun localItemsAndUnsubscribe() = runBlocking<Unit> {
        val l = library()
        l.db.subscriptions().upsert(Subscription("s.ext", "a", "A"))
        l.db.subscriptions().upsert(Subscription("s.ext", "b", "B"))
        l.db.feed().upsertAll(listOf(feedItem("s.ext", "a", "a1"), feedItem("s.ext", "b", "b1")))
        assertEquals(listOf("a1"), l.localChannelItems("s.ext", "a").first().map { it.itemId })
        assertEquals("A", l.subscription("s.ext", "a").first()?.name)

        l.unsubscribe("s.ext", "a")
        assertNull(l.subscription("s.ext", "a").first())
        assertEquals(emptyList(), l.localChannelItems("s.ext", "a").first())
        assertEquals(listOf("b1"), l.db.feed().observe().first().map { it.itemId })
    }
}
