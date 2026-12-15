package io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions

import io.gitlab.marcosfariasdev.tyba.extensionapi.Creator
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TabPage
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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

class SubscriptionsTest {
    private suspend fun graph(): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(manifest().copy(id = "test.ext"))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        return l
    }

    private val chan = CreatorRef("ch1", "Chan")

    @Test fun tickedGroupsGetMemberAndAllChannelsDoesNot() = runBlocking<Unit> {
        val l = graph()
        val a = l.groups.create("A")
        val all = l.groups.create("All", allChannels = true)
        assertEquals(emptyList(), l.subscriptions.subscribe("test.ext", chan, setOf(a, all)))
        assertEquals(listOf(GroupMember(a, "test.ext", "ch1")), l.db.groups().listMembers())
        assertEquals(listOf("u1"), l.db.feed().observe().first().map { it.itemId })
    }

    @Test fun noGroupsTicked() = runBlocking<Unit> {
        val l = graph()
        l.subscriptions.subscribe("test.ext", chan, emptySet())
        assertNotNull(l.db.subscriptions().get("test.ext", "ch1"))
        assertEquals(emptyList(), l.db.groups().listMembers())
    }

    @Test fun newGroupIsCreatedAndTicked() = runBlocking<Unit> {
        val l = graph()
        val ids = l.subscriptions.subscribe("test.ext", chan, emptySet(), listOf("Fresh"))
        assertEquals(listOf(GroupMember(ids.single(), "test.ext", "ch1")), l.db.groups().listMembers())
        assertEquals("Fresh", l.db.groups().get(ids.single())!!.name)
    }

    @Test fun newGroupNameIsTrimmedAndBlankThrows() = runBlocking<Unit> {
        val l = graph()
        val ids = l.subscriptions.subscribe("test.ext", chan, emptySet(), listOf("  Fresh "))
        assertEquals("Fresh", l.db.groups().get(ids.single())!!.name)
        assertFailsWith<IllegalArgumentException> { l.subscriptions.subscribe("test.ext", CreatorRef("ch2", "Two"), emptySet(), listOf("  ")) }
        assertNull(l.db.subscriptions().get("test.ext", "ch2"))
    }

    @Test fun takenNameThrowsBeforeSubscribing() = runBlocking<Unit> {
        val l = graph()
        l.groups.create("Retro")
        assertFailsWith<IllegalArgumentException> { l.subscriptions.subscribe("test.ext", chan, emptySet(), listOf("retro")) }
        assertNull(l.db.subscriptions().get("test.ext", "ch1"))
    }

    @Test fun takenNameLeavesNothingBehind() = runBlocking<Unit> {
        val l = graph()
        l.groups.create("Retro")
        assertFailsWith<IllegalArgumentException> { l.subscriptions.subscribe("test.ext", chan, emptySet(), listOf("Fresh", "retro")) }
        assertEquals(listOf("Retro"), l.db.groups().list().map { it.name })
    }

    @Test fun removeDropsRowMembershipsAndFeedItems() = runBlocking<Unit> {
        val l = graph()
        val g = l.groups.create("A")
        l.subscriptions.subscribe("test.ext", chan, setOf(g))
        l.subscriptions.remove("test.ext", "ch1")
        assertNull(l.db.subscriptions().get("test.ext", "ch1"))
        assertEquals(emptyList(), l.db.groups().listMembers())
        assertEquals(emptyList(), l.db.feed().observe().first())
    }

    @Test fun ofEmitsOnChangeAndFailedListsErrors() = runBlocking<Unit> {
        val l = graph()
        assertNull(l.subscriptions.of("test.ext", "ch1").first())
        l.db.subscriptions().upsert(Subscription("test.ext", "ch1", "Chan"))
        assertEquals("Chan", l.subscriptions.of("test.ext", "ch1").first()?.name)
        assertEquals(emptyList(), l.subscriptions.failed().first())
        l.db.subscriptions().upsert(Subscription("test.ext", "bad", "Bad", lastError = "boom"))
        assertEquals(listOf("bad"), l.subscriptions.failed().first().map { it.creatorId })
    }

    @Test fun unsubscribingDropsTheChannelsCachedPages() = runBlocking<Unit> {
        val l = graph()
        l.subscriptions.subscribe("test.ext", chan, emptySet())
        l.subscriptions.subscribe("test.ext", CreatorRef("ch2", "Two"), emptySet())
        for (id in listOf("ch1", "ch2")) {
            l.sourceCalls.write(CacheEntry.channelHeader("test.ext", id), Creator(id, id, "https://e/$id"))
            l.sourceCalls.write(CacheEntry.channelTab("test.ext", id, CreatorTab.VIDEOS), TabPage())
        }
        l.sourceCalls.write(CacheEntry.exploreSections("test.ext"), listOf(FeedSection("s", "S")))
        l.subscriptions.remove("test.ext", "ch1")
        assertNull(l.db.channelCache().get("test.ext", "ch1", "creator"))
        assertNull(l.db.channelCache().get("test.ext", "ch1", "tab:videos"))
        assertNotNull(l.db.channelCache().get("test.ext", "ch2", "creator"))
        assertNotNull(l.db.channelCache().get("test.ext", "ch2", "tab:videos"))
        assertNotNull(l.db.channelCache().get("test.ext", "", "explore:sections"))
    }
}
