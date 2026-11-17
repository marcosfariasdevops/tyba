package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val BUNDLE = """globalThis.extension = {
  async search(q, cursor) { return { items: [{ id: "v-" + q, type: "video", title: "T", url: "https://e/v", creator: { id: "ch1", name: "Chan" } }], nextCursor: cursor ? null : "p2" }; },
  async uploads(id) { if (id === "dead") throw new Error("gone"); return { items: [{ id: "u1", type: "video", title: "U1", url: "https://e/1" }] }; } };"""

class BrowseTest {
    private suspend fun library(): Library {
        val keys = Keys()
        val mb = lenientJson.encodeToString(manifest())
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        return l
    }

    @Test fun searchPagesAndMapsToPlayItem() = runBlocking<Unit> {
        val l = library()
        val page = l.search("test.ext", "cats")
        assertEquals("p2", page.nextCursor)
        assertNull(l.search("test.ext", "cats", page.nextCursor).nextCursor)
        val play = page.items.single().toPlayItem("test.ext")
        assertEquals(listOf("test.ext", "v-cats", "ch1", "Chan"), listOf(play.source, play.itemId, play.creatorId, play.creatorName))
        assertFailsWith<Exception> { l.search("missing", "x") }
    }

    @Test fun subscribeFillsFeedAndKeepsExistingSettings() = runBlocking<Unit> {
        val l = library()
        l.subscribe("test.ext", CreatorRef("ch1", "Chan"))
        assertEquals(listOf("u1"), l.db.feed().observe().first().map { it.itemId })
        assertNull(l.db.subscriptions().get("test.ext", "ch1")!!.lastError)

        l.db.subscriptions().setAlwaysArchive("test.ext", "ch1", 7)
        l.subscribe("test.ext", CreatorRef("ch1", "Renamed"))
        assertEquals(7, l.db.subscriptions().get("test.ext", "ch1")!!.alwaysArchiveSinceMillis)

        l.subscribe("test.ext", CreatorRef("dead", "Dead"))
        assertNotNull(l.db.subscriptions().get("test.ext", "dead")!!.lastError)
    }
}
