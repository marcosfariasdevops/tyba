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
  async uploads(id) { return { items: [{ id: "u1", type: "video", title: "U1", url: "https://e/1" }] }; } };"""

class SubscribeTest {
    private suspend fun library(): Library {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(manifest().copy(id = "test.ext"))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        return l
    }

    private val chan = CreatorRef("ch1", "Chan")

    @Test fun tickedGroupsGetMemberAndAllChannelsDoesNot() = runBlocking<Unit> {
        val l = library()
        val a = l.createGroup("A")
        val all = l.createGroup("All", allChannels = true)
        assertEquals(emptyList(), l.subscribe("test.ext", chan, setOf(a, all)))
        assertEquals(listOf(GroupMember(a, "test.ext", "ch1")), l.db.groups().listMembers())
        assertEquals(listOf("u1"), l.db.feed().observe().first().map { it.itemId })
    }

    @Test fun noGroupsTicked() = runBlocking<Unit> {
        val l = library()
        l.subscribe("test.ext", chan, emptySet())
        assertNotNull(l.db.subscriptions().get("test.ext", "ch1"))
        assertEquals(emptyList(), l.db.groups().listMembers())
    }

    @Test fun newGroupIsCreatedAndTicked() = runBlocking<Unit> {
        val l = library()
        val ids = l.subscribe("test.ext", chan, emptySet(), listOf("Fresh"))
        assertEquals(listOf(GroupMember(ids.single(), "test.ext", "ch1")), l.db.groups().listMembers())
        assertEquals("Fresh", l.db.groups().get(ids.single())!!.name)
    }

    @Test fun takenNameThrowsBeforeSubscribing() = runBlocking<Unit> {
        val l = library()
        l.createGroup("Retro")
        assertFailsWith<IllegalArgumentException> { l.subscribe("test.ext", chan, emptySet(), listOf("retro")) }
        assertNull(l.db.subscriptions().get("test.ext", "ch1"))
    }
}
