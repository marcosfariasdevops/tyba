package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.TimeSource

private const val ECHO_BUNDLE = """
globalThis.extension = {
  async uploads(id) {
    await http.get("https://example.org/c/" + id);
    return { items: [{ id, type: "video", title: "t", url: "https://example.org/v/" + id }], nextCursor: null };
  },
};
"""

/** docs/extensions.md, "Calls at the same time": an engine that opens or closes leaves the ones beside it alone. */
class RuntimesAtOnceTest {
    private val threads = TestThreads()
    private val fetcher = HttpFetcher { req -> HttpResponse(req.url, 200, emptyMap(), "") }

    @AfterTest
    fun closeThreads() = threads.close()

    private suspend fun load() = ExtensionRuntime.load(VerifiedExtension(manifest(), ECHO_BUNDLE), fetcher, MemoryStore())

    @Test fun aRuntimeThatOpensAsTheLastOneClosesAnswers() = runTest {
        threads.run {
            var last = load()
            repeat(1200) { i ->
                val next = async { load() }
                // why: the close meets every step of the opening, as each round starts it a little later
                val start = TimeSource.Monotonic.markNow()
                do {
                    val waited = start.elapsedNow().inWholeMicroseconds
                } while (waited < i % 400)
                last.close()
                last = next.await()
                assertEquals("a$i", last.uploads("a$i").items.single().id)
            }
            last.close()
        }
    }
}
