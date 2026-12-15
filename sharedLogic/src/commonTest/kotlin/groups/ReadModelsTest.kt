package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sourceName
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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

    @Test fun nameMatchGroupTakesMatchingNamesInAnyCaseWithinItsSources() {
        val m1 = Subscription(YOUTUBE_SOURCE, "m1", "Música Boa")
        val m2 = Subscription(RSS_SOURCE, "m2", "MÚSICA pod")
        val n = Subscription(YOUTUBE_SOURCE, "n", "News")
        val model = GroupedSubscriptions(
            listOf(Group(1, "M", 0, ruleFields = setOf(RuleField.NAME), ruleText = "música"), Group(2, "Y", 1, sources = setOf(YOUTUBE_SOURCE), ruleFields = setOf(RuleField.NAME), ruleText = "música, zzz")),
            emptyList(),
            listOf(m1, m2, n),
            emptyList(),
        )
        assertEquals(listOf(m1, m2), model.membersOf(1))
        assertEquals(listOf(m1), model.membersOf(2))
        assertEquals(listOf("M", "Y"), model.userGroupsOf.getValue(m1.key).map { it.name })
        assertEquals(listOf("Y"), model.alsoIn(m1.key, 1))
        assertTrue(model.alsoIn(n.key, null).isEmpty())
    }

    @Test fun nameMatchGroupLooksAtSubscriptionsNotAtTheirMediaLinks() {
        val m = Subscription(YOUTUBE_SOURCE, "m", "Lofi Girl")
        val p = Subscription(RSS_SOURCE, "p", "Her podcast")
        val q = Subscription(RSS_SOURCE, "q", "Other")
        val s = Subscription(YOUTUBE_SOURCE, "s", "Someone")
        fun member(link: Long, x: Subscription, pos: Int) = MediaLinkMember(link, x.source, SubscriptionKind.CHANNEL, x.creatorId, x.name, position = pos)
        val links = mediaLinks(
            listOf(MediaLink(1, "Lofi Girl", m.source, SubscriptionKind.CHANNEL, m.creatorId), MediaLink(2, "Lofi Two", q.source, SubscriptionKind.CHANNEL, q.creatorId)),
            listOf(member(1, m, 0), member(1, p, 1), member(2, q, 0), member(2, s, 1)),
            listOf(m, p, q, s),
        )
        val model = GroupedSubscriptions(listOf(Group(1, "L", 0, ruleFields = setOf(RuleField.NAME), ruleText = "lofi")), emptyList(), listOf(m, p, q, s), emptyList(), links)
        assertEquals(listOf(m), model.membersOf(1))
    }

    @Test fun unknownGroupIsEmpty() {
        assertTrue(model(emptyList()).membersOf(9).isEmpty())
        assertEquals(0, model(emptyList()).countOf(9))
    }

    @Test fun agreesWithTheFeed() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(subs)
        lib.db.feed().upsertAll(subs.map { FeedItem(it.source, "i-" + it.creatorId, it.creatorId, it.name, ContentType.VIDEO, "t", "u") })
        val groups = listOf(
            Group(1, "X", 0) to listOf(a, r),
            Group(2, "Y", 1, allChannels = true) to emptyList(),
            Group(3, "Z", 2, sources = setOf(RSS_SOURCE)) to listOf(a, r2),
            Group(4, "W", 3, sources = setOf(RSS_SOURCE), allChannels = true) to emptyList(),
        ).map { (g, ms) -> g.copy(id = lib.groups.create(g.name, g.types, g.sources, g.allChannels, ms.map { it.key })) }
        val m = lib.groups.grouped().first()
        for (g in groups) {
            val kept = lib.feed.items(FeedFilter(groupId = g.id)).first().map { SubKey(it.source, it.creatorId) }.toSet()
            assertEquals(kept, m.membersOf(g.id).map { it.key }.toSet(), g.name)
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
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        val id = lib.groups.create("X", members = listOf(a.key))
        assertEquals(1, lib.groups.grouped().first { g -> g.members.isNotEmpty() }.countOf(id))
    }
}
