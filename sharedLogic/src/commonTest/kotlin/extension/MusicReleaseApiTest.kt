package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toFeedItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MusicReleaseApiTest {
    @Test fun extensionItemsStoreTheirOptionalReleaseKindsOnFeedRows() = runBlocking<Unit> {
        val extensionManifest = manifest(minApi = "2.1.0")
        val code = """
            globalThis.extension = {
              uploads: () => ({ items: [
                { id: "album", type: "music", title: "Album", url: "https://example.org/album", releaseKind: "album" },
                { id: "untyped", type: "music", title: "Untyped", url: "https://example.org/untyped" },
              ] }),
            };
        """
        val sub = Subscription(extensionManifest.id, "c", "Chan")
        val db = testGraph().db
        db.subscriptions().insertIgnore(listOf(sub))
        ExtensionRuntime.load(VerifiedExtension(extensionManifest, code), { error("no http") }, MemoryStore()).use { runtime ->
            db.feed().upsertAll(runtime.uploads(sub.creatorId).items.map { it.toFeedItem(sub, 1) })
        }

        val rows = db.feed().observe().first().associateBy { it.itemId }
        assertEquals(ReleaseKind.ALBUM, rows.getValue("album").releaseKind)
        assertNull(rows.getValue("untyped").releaseKind)
    }
}
