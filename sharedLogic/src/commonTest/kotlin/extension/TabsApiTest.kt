package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TabsApiTest {
    private val code = """
    const item = (id, extra) => Object.assign({ id, type: "video", title: id, url: "https://example.org/" + id }, extra || {});
    globalThis.extension = {
      creator(id) {
        return id === "plain"
          ? { id, name: "N", url: "https://example.org/c" }
          : { id, name: "N", url: "https://example.org/c", tabs: ["videos", "shorts", "live", "playlists", "community"] };
      },
      uploads(id, cursor) { return { items: [item("a", { membersOnly: true }), item("b")] }; },
      tabItems(id, tab, cursor) { return { items: [item("t", { title: "tab:" + tab })] }; },
      playlists(id, cursor) {
        return { items: [{ id: "pl", title: "P", url: "https://example.org/pl", thumbnail: "https://example.org/t.jpg", itemCount: 7, creator: { id, name: "N" } }], nextCursor: "n" };
      },
      playlist(id, cursor) { return { items: [item("in-" + id)] }; },
      posts(id, cursor) {
        return { items: [{
          id: "post", url: "https://example.org/post", creator: { id, name: "N" }, text: "hi", publishedAtMillis: 5,
          images: ["https://example.org/1.jpg", "https://example.org/2.jpg"], likes: 3, comments: 2,
          video: item("emb"), poll: { choices: [{ text: "x", votePercent: 60.5 }, { text: "y" }], totalVotes: 10 },
        }] };
      },
    };
    """

    private suspend fun <T> withRt(block: suspend (ExtensionRuntime) -> T): T =
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.2.0"), code), { error("no http") }, MemoryStore()).use { block(it) }

    @Test fun apiVersionGate() {
        requireLoadable(manifest(minApi = "1.2.0"))
        requireLoadable(manifest(minApi = "1.0.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.99.0")) }
    }

    @Test fun creatorTabs() = runTest {
        withRt {
            assertEquals(
                listOf(CreatorTab.VIDEOS, CreatorTab.SHORTS, CreatorTab.LIVE, CreatorTab.PLAYLISTS, CreatorTab.COMMUNITY),
                it.creator("full").tabs,
            )
            assertEquals(emptyList(), it.creator("plain").tabs)
        }
    }

    @Test fun membersOnlyFlag() = runTest {
        withRt {
            val (a, b) = it.uploads("c").items
            assertTrue(a.membersOnly)
            assertEquals(false, b.membersOnly)
        }
    }

    @Test fun tabItemsSendsWireName() = runTest {
        withRt {
            assertEquals("tab:live", it.tabItems("c", CreatorTab.LIVE).items.single().title)
            assertFailsWith<IllegalArgumentException> { it.tabItems("c", CreatorTab.PLAYLISTS) }
        }
    }

    @Test fun playlistsAndPosts() = runTest {
        withRt {
            val pls = it.playlists("c")
            assertEquals("n", pls.nextCursor)
            val pl = pls.items.single()
            assertEquals(7L, pl.itemCount)
            assertEquals("N", pl.creator?.name)
            assertEquals("in-pl", it.playlist("pl").items.single().id)

            val post = it.posts("c").items.single()
            assertEquals(2, post.images.size)
            assertEquals(3L, post.likes)
            assertEquals(2L, post.comments)
            assertEquals("emb", post.video?.id)
            val poll = post.poll!!
            assertEquals(listOf(60.5, null), poll.choices.map { c -> c.votePercent })
            assertEquals(10L, poll.totalVotes)
            assertNull(post.poll?.choices?.last()?.image)
        }
    }
}
