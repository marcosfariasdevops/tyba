package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkTotals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseOpml
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.watchStats
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0006: a group holds a media link only when it is ticked; ticking, banning and rules never reach a link on their own. */
class GroupMediaLinksTest {
    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "alice (PeerTube)")
    private val rss = Subscription(RSS_SOURCE, "http://alice", "Alice's blog")
    private val bob = Subscription(YOUTUBE_SOURCE, "UCb", "Bob")
    private val ghost = NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m1"), "Alice: the manga", type = ContentType.COMIC)

    private suspend fun seeded() = testGraph().also { it.db.subscriptions().insertIgnore(listOf(yt, pt, rss, bob)) }
    private suspend fun TestGraph.members(group: Long) = groups.grouped().first().membersOf(group).map { it.key }.toSet()

    @Test fun aTickedLinkBringsItsFollowedMembersAndNotTheUnfollowedOnes() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(link, ghost)
        lib.mediaLinkRepository.addToMediaLink(link, bob.asMember())
        lib.subscriptions.remove(bob.source, bob.creatorId)
        val g = lib.groups.create("G")
        assertEquals(emptySet(), lib.members(g))
        lib.groups.setMediaLinks(g, setOf(link))
        assertEquals(setOf(yt.key, pt.key), lib.members(g))
        lib.db.subscriptions().insertIgnore(listOf(bob))
        assertEquals(setOf(yt.key, pt.key, bob.key), lib.members(g))
    }

    @Test fun settingReplacesTheTickedLinks() = runTest {
        val lib = seeded()
        val one = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val two = lib.mediaLinkRepository.newMediaLink(rss.asMember(), bob.asMember())
        val g = lib.groups.create("G")
        lib.groups.setMediaLinks(g, setOf(one, two))
        assertEquals(setOf(yt.key, pt.key, rss.key, bob.key), lib.members(g))
        lib.groups.setMediaLinks(g, setOf(two))
        assertEquals(setOf(rss.key, bob.key), lib.members(g))
        lib.groups.setMediaLinks(g, emptySet())
        assertEquals(emptySet(), lib.members(g))
    }

    @Test fun aLinkTickedInOneGroupDoesNotReachAnother() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val a = lib.groups.create("A")
        val b = lib.groups.create("B")
        lib.groups.setMediaLinks(a, setOf(link))
        assertEquals(emptySet(), lib.members(b))
    }

    @Test fun aTickedSubscriptionDoesNotPullItsLinksOtherMembersIn() = runTest {
        val lib = seeded()
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val g = lib.groups.create("G")
        lib.groups.setGroupsOf(yt.key, setOf(g))
        assertEquals(setOf(yt.key), lib.members(g))
        val byHand = lib.groups.create("H", members = listOf(pt.key))
        assertEquals(setOf(pt.key), lib.members(byHand))
    }

    @Test fun aBanOfAMemberWinsOverTheTickedLinkAndBansNoOneElse() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val g = lib.groups.create("G", banned = listOf(pt.key))
        lib.groups.setMediaLinks(g, setOf(link))
        assertEquals(setOf(yt.key), lib.members(g))
        lib.db.groups().removeBan(g, pt.source, pt.creatorId)
        assertEquals(setOf(yt.key, pt.key), lib.members(g))
    }

    @Test fun groupRulesNeverMatchMediaLinks() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.renameMediaLink(link, "Zebra")
        val byName = lib.groups.create("Z", rule = GroupRule(setOf(RuleField.NAME), "zebra"))
        assertEquals(emptySet(), lib.members(byName))
        val byLink = lib.groups.create("Alice", rule = GroupRule(setOf(RuleField.NAME), "alice"))
        assertEquals(setOf(yt.key, pt.key, rss.key), lib.members(byLink))
        assertEquals(emptySet(), lib.groups.grouped().first().let { m -> m.matchedOf(byName) })
    }

    @Test fun aRuleGroupTakesTickedLinksOnTopOfItsMatches() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(bob.asMember(), rss.asMember())
        val g = lib.groups.create("G", rule = GroupRule(setOf(RuleField.NAME), "peertube"))
        assertEquals(setOf(pt.key), lib.members(g))
        lib.groups.setMediaLinks(g, setOf(link))
        assertEquals(setOf(pt.key, bob.key, rss.key), lib.members(g))
    }

    @Test fun sourceNarrowingStillAppliesToATickedLink() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val g = lib.groups.create("G", sources = setOf(YOUTUBE_SOURCE))
        lib.groups.setMediaLinks(g, setOf(link))
        assertEquals(setOf(yt.key), lib.members(g))
    }

    @Test fun deletingTheLinkOrTheGroupDropsTheTick() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val g = lib.groups.create("G")
        lib.groups.setMediaLinks(g, setOf(link))
        lib.mediaLinkRepository.removeFromMediaLink(link, pt.memberKey)
        assertEquals(emptySet(), lib.members(g))
        val again = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.groups.setMediaLinks(g, setOf(again))
        lib.groups.delete(g)
        assertEquals(setOf(again), lib.mediaLinkRepository.mediaLinks().first().links.map { it.id }.toSet())
    }

    @Test fun opmlListsTheFollowedMembersOfATickedLinkOnceEach() = runTest {
        val lib = seeded()
        val rss2 = Subscription(RSS_SOURCE, "http://alice2", "Alice's podcast")
        lib.db.subscriptions().insertIgnore(listOf(rss2))
        val link = lib.mediaLinkRepository.newMediaLink(rss.asMember(), rss2.asMember())
        lib.mediaLinkRepository.addToMediaLink(link, ghost)
        lib.mediaLinkRepository.addToMediaLink(link, yt.asMember())
        lib.subscriptions.remove(yt.source, yt.creatorId)
        val g = lib.groups.create("Mine", members = listOf(rss.key))
        lib.groups.setMediaLinks(g, setOf(link))
        val folder = parseOpml(lib.backup.exportOpml()).folders.single { it.first == "Mine" }
        assertEquals(2, folder.second.size)
        assertEquals(setOf(rss.creatorId, rss2.creatorId), folder.second.toSet())
    }

    @Test fun backupRestoresTheTickedLinks() = runTest {
        val src = seeded()
        val link = src.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        src.mediaLinkRepository.newMediaLink(rss.asMember(), bob.asMember())
        val g = src.groups.create("G")
        src.groups.create("Empty")
        src.groups.setMediaLinks(g, setOf(link))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val groups = dst.groups.grouped().first()
        val restored = groups.userGroups.single { it.name == "G" }
        assertEquals(setOf(yt.key, pt.key), groups.membersOf(restored.id).map { it.key }.toSet())
        assertEquals(emptyList(), groups.membersOf(groups.userGroups.single { it.name == "Empty" }.id))
        assertEquals(2, dst.mediaLinkRepository.mediaLinks().first().links.size)
    }

    @Test fun statsCountASubscriptionInTwoLinksUnderTheOldestSoTheShareAddsUp() = runTest {
        var now = 1_000L
        // why: links made in the same millisecond tie on createdAtMillis and fall back to their random ids
        val lib = testGraph(clock = { now++ }).also { it.db.subscriptions().insertIgnore(listOf(yt, pt, rss, bob)) }
        val older = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val newer = lib.mediaLinkRepository.newMediaLink(yt.asMember(), rss.asMember())
        lib.db.mediaLinks().rename(older, "Older")
        fun s(source: String, item: String, creator: String, start: Long, watched: Long) = WatchSession(source, item, ContentType.VIDEO, item, creator, creator, start, start + watched, watched)
        val stats = watchStats(
            listOf(s(yt.source, "a", yt.creatorId, 0, 60_000), s(pt.source, "b", pt.creatorId, 10, 30_000), s(rss.source, "c", rss.creatorId, 20, 10_000), s(bob.source, "d", bob.creatorId, 30, 100_000)),
            TimeZone.UTC,
            lib.mediaLinkRepository.mediaLinks().first(),
        )
        assertEquals(stats.watchedMillis, stats.channels.sumOf { it.watchedMillis })
        assertEquals(stats.items, stats.channels.sumOf { it.items })
        val rows = stats.channels.associateBy { it.mediaLinkId }
        assertEquals(90_000, rows.getValue(older).watchedMillis)
        assertEquals("link/$older", rows.getValue(older).key)
        assertEquals(10_000, rows.getValue(newer).watchedMillis)
        assertEquals(100_000, rows.getValue(null).watchedMillis)
    }

    @Test fun mediaLinkTotalsCountEveryMemberFollowedOrNotEachSessionOnce() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val other = lib.mediaLinkRepository.newMediaLink(yt.asMember(), rss.asMember())
        lib.mediaLinkRepository.addToMediaLink(link, ghost)
        lib.subscriptions.remove(pt.source, pt.creatorId)
        fun s(source: String, item: String, creator: String, start: Long, watched: Long) = WatchSession(source, item, ContentType.VIDEO, item, creator, creator, start, start + watched, watched)
        lib.db.watchSessions().upsert(s(yt.source, "a", yt.creatorId, 100, 60_000))
        lib.db.watchSessions().upsert(s(yt.source, "a", yt.creatorId, 200, 5_000))
        lib.db.watchSessions().upsert(s(pt.source, "b", pt.creatorId, 300, 30_000))
        lib.db.watchSessions().upsert(s(ghost.key.source, "m", ghost.key.refId, 400, 7_000))
        lib.db.watchSessions().upsert(s(rss.source, "c", rss.creatorId, 500, 9_000))
        lib.db.watchSessions().upsert(s(bob.source, "d", bob.creatorId, 600, 1_000))
        val t = lib.history.mediaLinkTotals(link, StatsPeriod.ALL, TimeZone.UTC).first()
        assertEquals(102_000, t.watchedMillis)
        assertEquals(3, t.items)
        assertEquals(60_100, t.lastAtMillis)
        val o = lib.history.mediaLinkTotals(other, StatsPeriod.ALL, TimeZone.UTC).first()
        assertEquals(74_000, o.watchedMillis)
        assertEquals(2, o.items)
    }

    @Test fun mediaLinkTotalsOfALinkWithNoSessionsAreEmpty() = runTest {
        val lib = seeded()
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val t = lib.history.mediaLinkTotals(link, StatsPeriod.ALL, TimeZone.UTC).first()
        assertEquals(MediaLinkTotals(0, 0, null), t)
    }
}
