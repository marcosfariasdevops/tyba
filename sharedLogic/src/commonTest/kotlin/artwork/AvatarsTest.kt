package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// why: #789, the import below also starts a refresh round; without uploads() every call of that round failed, which marks the source
// as under heavy load, and when that landed before the avatar sweep read it, the sweep left the new channel for later (Avatars.kt)
private const val BUNDLE = """globalThis.extension = { async uploads(id) { return { items: [] }; }, async creator(id) {
  if (id === "bad") throw new Error("boom");
  return { id, name: "N", url: "https://example.org/c", avatar: "https://img/" + id, description: "about " + id, tags: ["t1", "t 2"] }; } };"""

class AvatarsTest {
    @Test fun fetchesMissingAvatars() = runBlocking<Unit> {
        val keys = Keys()
        val mb = lenientJson.encodeToString(manifest().copy(capabilities = setOf(Capability.CREATOR)))
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        l.db.subscriptions().insertIgnore(
            listOf(
                Subscription("test.ext", "a", "A"),
                Subscription("test.ext", "b", "B"),
                Subscription("test.ext", "c", "C", avatar = "keep"),
                Subscription("test.ext", "bad", "Bad"),
                Subscription(RSS_SOURCE, "https://h/x", "Rss"),
            ),
        )
        val dao = l.db.subscriptions()
        assertEquals(2, l.feed.fetchMissingAvatars())
        assertEquals("https://img/a", dao.get("test.ext", "a")?.avatar)
        assertEquals("https://img/b", dao.get("test.ext", "b")?.avatar)
        assertEquals("keep", dao.get("test.ext", "c")?.avatar)
        assertEquals("about c", dao.get("test.ext", "c")?.description)
        assertEquals(listOf("t1", "t 2"), dao.get("test.ext", "a")?.tagList)
        assertNull(dao.get("test.ext", "c")?.lastError)
        assertNull(dao.get("test.ext", "bad")?.avatar)
        assertNotNull(dao.get("test.ext", "bad")?.lastError)
        assertNull(dao.get(RSS_SOURCE, "https://h/x")?.avatar)
        assertNull(dao.get(RSS_SOURCE, "https://h/x")?.lastError)
        assertEquals(0, l.feed.fetchMissingAvatars())
        assertEquals("https://img/a", dao.get("test.ext", "a")?.avatar)

        l.subscriptions.importAll(listOf(Subscription("test.ext", "d", "D")))
        withTimeout(10_000) { while (dao.get("test.ext", "d")?.avatar == null) delay(50) }
        assertEquals("https://img/d", dao.get("test.ext", "d")?.avatar)
    }
}
