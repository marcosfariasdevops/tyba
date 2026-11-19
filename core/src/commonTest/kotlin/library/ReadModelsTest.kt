package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReadModelsTest {
    private val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
    private val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")
    private val r = Subscription(RSS_SOURCE, "feed", "R")
    private val r2 = Subscription(RSS_SOURCE, "feed2", "R2")
    private val subs = listOf(a, b, r, r2)

    private fun model(groups: List<Group>, members: List<GroupMember> = emptyList()) = GroupedSubscriptions(groups, members, subs, emptyList())
    private fun member(g: Long, s: Subscription) = GroupMember(g, s.source, s.creatorId)

    @Test fun explicitGroupMembers() {
        val m = model(listOf(Group(1, "X", 0)), listOf(member(1, b), member(1, a)))
        assertEquals(listOf(a, b), m.membersOf(1))
        assertEquals(2, m.countOf(1))
    }

    @Test fun allChannelsGroup() {
        assertEquals(subs, model(listOf(Group(1, "X", 0, allChannels = true))).membersOf(1))
    }

    @Test fun sourcesNarrowBoth() {
        val m = model(
            listOf(Group(1, "X", 0, sources = setOf(RSS_SOURCE)), Group(2, "Y", 1, sources = setOf(RSS_SOURCE), allChannels = true)),
            listOf(member(1, a), member(1, r)),
        )
        assertEquals(listOf(r), m.membersOf(1))
        assertEquals(listOf(r, r2), m.membersOf(2))
    }

    @Test fun unknownGroupIsEmpty() {
        assertTrue(model(emptyList()).membersOf(9).isEmpty())
        assertEquals(0, model(emptyList()).countOf(9))
    }

    @Test fun agreesWithFilterFeed() {
        val groups = listOf(
            Group(1, "X", 0), Group(2, "Y", 1, allChannels = true), Group(3, "Z", 2, sources = setOf(RSS_SOURCE)),
            Group(4, "W", 3, sources = setOf(RSS_SOURCE), allChannels = true),
        )
        val members = listOf(member(1, a), member(1, r), member(3, a), member(3, r2))
        val m = model(groups, members)
        val items = subs.map { FeedItem(it.source, "i-" + it.creatorId, it.creatorId, it.name, ContentType.VIDEO, "t", "u") }
        for (g in groups) {
            val keys = members.filter { it.groupId == g.id }.map { SubKey(it.source, it.creatorId) }.toSet()
            val kept = filterFeed(items, g, keys, FeedFilter()).map { SubKey(it.source, it.creatorId) }
            assertEquals(kept, m.membersOf(g.id).map { it.key }, g.name)
        }
    }

    @Test fun sourceNameRules() {
        val ext = InstalledExtension("ext", "repo", "Ext Name", "1", "", "", "")
        assertEquals("RSS", sourceName(RSS_SOURCE, listOf(ext), "RSS"))
        assertEquals("Ext Name", sourceName("ext", listOf(ext), "RSS"))
        assertEquals("gone", sourceName("gone", listOf(ext), "RSS"))
        assertEquals("missing gone", sourceName("gone", listOf(ext), "RSS", "missing gone"))
    }

    @Test fun flowCarriesMembers() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        val id = lib.createGroup("X", members = listOf(a.key))
        assertEquals(1, lib.groupedSubscriptions().first { g -> g.members.isNotEmpty() }.countOf(id))
    }
}
