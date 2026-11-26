package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedsApiTest {
    private suspend fun load(code: String) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.5.0"), code), { error("no http") }, MemoryStore())

    @Test fun sectionsAndSectionArgument() = runTest {
        val code = """
        globalThis.extension = {
          feeds: () => [{ id: "trending", title: "Trending" }, { id: "recent", title: "Recent" }],
          feed: (cursor, section) => ({ items: [{ id: section + ":" + cursor, type: "video", title: "t", url: "https://example.org/" }] }),
        };
        """
        load(code).use {
            assertEquals(listOf(FeedSection("trending", "Trending"), FeedSection("recent", "Recent")), it.feeds())
            assertEquals("recent:c2", it.feed("c2", "recent").items.single().id)
        }
    }

    @Test fun olderExtensionHasNoSections() = runTest {
        load("""globalThis.extension = { feed: (cursor) => ({ items: [], nextCursor: cursor }) };""").use {
            assertEquals(emptyList(), it.feeds())
            assertEquals("x", it.feed("x").nextCursor)
        }
    }
}
