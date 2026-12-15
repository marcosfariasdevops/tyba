package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.subscriptionRows
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.watchStats
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaLinksTest {
    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice", avatar = "yt-av")
    private val pt = Subscription("peertube", "alice@pt", "alice (PeerTube)", avatar = "pt-av")
    private val rss = Subscription(RSS_SOURCE, "http://alice", "Alice's blog")
    private val yt2 = Subscription(YOUTUBE_SOURCE, "UCb", "Bob")
    private val anime = Subscription("anime.ext", "s1", "Alice: the anime", avatar = "anime-av", kind = SubscriptionKind.SERIES)
    private val ghost = NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m1"), "Alice: the manga", avatar = "manga-av", type = ContentType.COMIC)

    private suspend fun seeded(): TestGraph = testGraph().also { it.db.subscriptions().insertIgnore(listOf(yt, pt, rss, yt2, anime)) }
    private suspend fun TestGraph.links() = mediaLinkRepository.mediaLinks().first()

    @Test fun newLinkIsNamedAfterTheFirstAndTakesItsAvatar() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val v = lib.links().byId(id)!!
        assertEquals("Alice", v.name)
        assertEquals(listOf(yt.memberKey, pt.memberKey), v.keys)
        assertEquals("yt-av", v.avatar)
        assertEquals(yt.memberKey, v.avatarMember)
        assertEquals(yt.memberKey, v.link.avatarKey)
        assertEquals(listOf(0, 1), v.members.map { it.member.position })
        assertEquals(listOf(v), lib.links().of(pt.memberKey))
        assertEquals(v, lib.mediaLinkRepository.mediaLink(id).first())
    }

    @Test fun anyMixOfKindsSourcesAndTypesIsAllowed() = runTest {
        val lib = seeded()
        val mixed = lib.mediaLinkRepository.newMediaLink(anime.asMember(ContentType.VIDEO), yt.asMember())
        assertEquals(listOf(anime.memberKey, yt.memberKey), lib.links().byId(mixed)!!.keys)
        assertEquals(ContentType.VIDEO, lib.links().byId(mixed)!!.members[0].member.type)
        val sameSource = lib.mediaLinkRepository.newMediaLink(yt.asMember(), yt2.asMember())
        assertEquals(listOf(YOUTUBE_SOURCE), lib.links().byId(sameSource)!!.sources)
        val twoSources = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        assertEquals(listOf(YOUTUBE_SOURCE, "peertube"), lib.links().byId(twoSources)!!.sources)
    }

    @Test fun membersNeedNotBeFollowed() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(anime.asMember(), ghost)
        val v = lib.links().byId(id)!!
        val m = v.members[1]
        assertFalse(m.followed)
        assertNull(m.subscription)
        assertEquals("Alice: the manga", m.name)
        assertEquals("manga-av", m.avatar)
        assertEquals(listOf(anime), v.followed)
        assertEquals(ContentType.COMIC, m.member.type)
    }

    @Test fun theSameKeyTwiceIsRefused() = runTest {
        val lib = seeded()
        assertFailsWith<IllegalArgumentException> { lib.mediaLinkRepository.newMediaLink(yt.asMember(), yt.asMember()) }
        assertTrue(lib.links().isEmpty())
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, yt.asMember())
        assertEquals(listOf(yt.memberKey, pt.memberKey), lib.links().byId(id)!!.keys)
    }

    @Test fun addAppendsAndUnknownIdIsRefused() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, rss.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, ghost)
        val v = lib.links().byId(id)!!
        assertEquals(listOf(yt.memberKey, pt.memberKey, rss.memberKey, ghost.key), v.keys)
        assertEquals(listOf(0, 1, 2, 3), v.members.map { it.member.position })
        assertFailsWith<IllegalArgumentException> { lib.mediaLinkRepository.addToMediaLink(id + 12345, rss.asMember()) }
    }

    @Test fun aKeyCanBeInSeveralLinksAndLinkingNeverMerges() = runTest {
        val lib = seeded()
        val a = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val b = lib.mediaLinkRepository.newMediaLink(yt.asMember(), anime.asMember())
        val again = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        assertEquals(3, lib.links().links.size)
        assertEquals(setOf(a, b, again), lib.links().links.map { it.id }.toSet())
        assertEquals(setOf(a, b, again), lib.links().of(yt.memberKey).map { it.id }.toSet())
        assertEquals(setOf(b), lib.links().of(anime.memberKey).map { it.id }.toSet())
        assertEquals(lib.links().of(yt.memberKey), lib.links().of(yt.key))
        assertEquals(emptyList(), lib.links().of(yt2.memberKey))
        lib.mediaLinkRepository.addToMediaLink(a, rss.asMember())
        lib.mediaLinkRepository.addToMediaLink(b, rss.asMember())
        assertEquals(setOf(a, b), lib.links().of(rss.memberKey).map { it.id }.toSet())
    }

    @Test fun unfollowingKeepsTheMemberAndTheLink() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.subscriptions.remove(pt.source, pt.creatorId)
        var v = lib.links().byId(id)!!
        assertEquals(listOf(yt.memberKey, pt.memberKey), v.keys)
        assertEquals(listOf(true, false), v.members.map { it.followed })
        assertEquals(listOf(yt), v.followed)
        assertEquals("alice (PeerTube)", v.members[1].name)
        lib.subscriptions.remove(yt.source, yt.creatorId)
        v = lib.links().byId(id)!!
        assertEquals(emptyList(), v.followed)
        assertEquals(2, v.members.size)
    }

    @Test fun subscribingAgainFollowsTheSameMemberAgain() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.subscriptions.remove(pt.source, pt.creatorId)
        lib.db.subscriptions().insertIgnore(listOf(pt))
        val v = lib.links().byId(id)!!
        assertEquals(listOf(true, true), v.members.map { it.followed })
        assertEquals(listOf(yt, pt), v.followed)
        assertEquals(2, v.members.size)
    }

    @Test fun aFollowedMemberShowsItsSubscriptionsNameAndAvatar() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.db.subscriptions().upsert(pt.copy(name = "Renamed", avatar = "new-av"))
        val m = lib.links().byId(id)!!.members[1]
        assertEquals("Renamed", m.name)
        assertEquals("new-av", m.avatar)
        assertEquals("alice (PeerTube)", m.member.name)
    }

    @Test fun removingAMemberPrunesALinkLeftWithOne() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, rss.asMember())
        lib.mediaLinkRepository.removeFromMediaLink(id, pt.memberKey)
        assertEquals(listOf(yt.memberKey, rss.memberKey), lib.links().byId(id)!!.keys)
        lib.mediaLinkRepository.removeFromMediaLink(id, rss.memberKey)
        assertNull(lib.links().byId(id))
        assertNull(lib.mediaLinkRepository.mediaLink(id).first())
        assertTrue(lib.links().isEmpty())
        assertEquals(emptyList(), lib.links().of(yt.memberKey))
    }

    @Test fun removingFromOneLinkLeavesTheOthers() = runTest {
        val lib = seeded()
        val a = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val b = lib.mediaLinkRepository.newMediaLink(yt.asMember(), rss.asMember())
        lib.mediaLinkRepository.removeFromMediaLink(a, yt.memberKey)
        assertNull(lib.links().byId(a))
        assertEquals(listOf(yt.memberKey, rss.memberKey), lib.links().byId(b)!!.keys)
    }

    @Test fun moveMemberReordersAndRenumbers() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, rss.asMember())
        lib.mediaLinkRepository.moveMember(id, rss.memberKey, 0)
        assertEquals(listOf(rss.memberKey, yt.memberKey, pt.memberKey), lib.links().byId(id)!!.keys)
        lib.mediaLinkRepository.moveMember(id, rss.memberKey, 1)
        assertEquals(listOf(yt.memberKey, rss.memberKey, pt.memberKey), lib.links().byId(id)!!.keys)
        lib.mediaLinkRepository.moveMember(id, yt.memberKey, 99)
        val v = lib.links().byId(id)!!
        assertEquals(listOf(rss.memberKey, pt.memberKey, yt.memberKey), v.keys)
        assertEquals(listOf(0, 1, 2), v.members.map { it.member.position })
    }

    @Test fun renameAndAvatar() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(rss.asMember(), pt.asMember())
        assertEquals("pt-av", lib.links().byId(id)!!.avatar)
        lib.mediaLinkRepository.setMediaLinkAvatar(id, pt.memberKey)
        lib.mediaLinkRepository.renameMediaLink(id, "  Alice ")
        val v = lib.links().byId(id)!!
        assertEquals("Alice", v.name)
        assertEquals(pt.memberKey, v.avatarMember)
        assertEquals("pt-av", v.avatar)
        lib.mediaLinkRepository.setMediaLinkAvatar(id, rss.memberKey)
        assertEquals(rss.memberKey, lib.links().byId(id)!!.link.avatarKey)
        assertFailsWith<IllegalArgumentException> { lib.mediaLinkRepository.renameMediaLink(id, " ") }
        assertEquals("Alice", lib.links().byId(id)!!.name)
    }

    @Test fun preferredSourceIsSetAndCleared() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        assertNull(lib.links().byId(id)!!.link.preferredSource)
        lib.mediaLinkRepository.setPreferredSource(id, "peertube")
        assertEquals("peertube", lib.links().byId(id)!!.link.preferredSource)
        lib.mediaLinkRepository.setPreferredSource(id, null)
        assertNull(lib.links().byId(id)!!.link.preferredSource)
    }

    @Test fun uploadsMergeFollowedMembersOfBothKindsNewestFirst() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), anime.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, pt.asMember())
        lib.mediaLinkRepository.addToMediaLink(id, rss.asMember())
        lib.subscriptions.remove(rss.source, rss.creatorId)
        lib.db.feed().upsertAll(
            listOf(
                FeedItem(yt.source, "old", yt.creatorId, "Alice", ContentType.VIDEO, "old", "u", publishedAtMillis = 1),
                FeedItem(anime.source, "ep", anime.creatorId, "Alice: the anime", ContentType.VIDEO, "ep", "u", publishedAtMillis = 5),
                FeedItem(yt.source, "mid", yt.creatorId, "Alice", ContentType.VIDEO, "mid", "u", publishedAtMillis = 3),
                FeedItem(yt2.source, "bob", yt2.creatorId, "Bob", ContentType.VIDEO, "bob", "u", publishedAtMillis = 9),
            ),
        )
        assertEquals(listOf("ep", "mid", "old"), lib.mediaLinkRepository.mediaLinkUploads(id).first().map { it.itemId })
    }

    @Test fun aSubscriptionNotInAnyLinkChangesNothing() = runTest {
        val lib = seeded()
        assertTrue(lib.links().isEmpty())
        assertNull(lib.links().byId(1))
        assertEquals(emptyList(), lib.links().of(yt.memberKey))
        assertTrue(MediaLinks.EMPTY.isEmpty())
    }

    @Test fun groupHoldsOnlyTheMemberAddedUntilItsLinkIsTicked() = runTest {
        val lib = seeded()
        val g = lib.groups.create("G", members = listOf(yt.key))
        lib.db.feed().upsertAll(
            listOf(
                FeedItem(yt.source, "v1", yt.creatorId, "Alice", ContentType.VIDEO, "v1", "u", publishedAtMillis = 3),
                FeedItem(pt.source, "v2", pt.creatorId, "alice", ContentType.VIDEO, "v2", "u", publishedAtMillis = 2),
                FeedItem(yt2.source, "v3", yt2.creatorId, "Bob", ContentType.VIDEO, "v3", "u", publishedAtMillis = 1),
            ),
        )
        suspend fun ids() = lib.feed.items(FeedFilter(groupId = g)).first().map { it.itemId }
        assertEquals(listOf("v1"), ids())
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        assertEquals(listOf("v1"), ids())
        lib.groups.setMediaLinks(g, setOf(link))
        assertEquals(listOf("v1", "v2"), ids())
        assertEquals(setOf(yt.key, pt.key), lib.groups.grouped().first().membersOf(g).map { it.key }.toSet())
        lib.groups.setGroupsOfAll(listOf(yt.key, pt.key), emptySet())
        assertEquals(listOf("v1", "v2"), ids())
        lib.groups.setMediaLinks(g, emptySet())
        assertEquals(emptyList(), ids())
    }

    // why: the join is pure, so the ordering, pruning and fallback rules are checked without a database
    @Test fun theJoinKeepsUnfollowedMembersOrdersLinksAndDropsThinOnes() {
        val old = MediaLink(id = 9, name = "Old", createdAtMillis = 1)
        val tieA = MediaLink(id = 2, name = "TieA", createdAtMillis = 5)
        val tieB = MediaLink(id = 3, name = "TieB", createdAtMillis = 5)
        val thin = MediaLink(id = 4, name = "Thin", createdAtMillis = 0)
        fun member(link: MediaLink, s: Subscription, pos: Int) = MediaLinkMember(link.id, s.source, SubscriptionKind.CHANNEL, s.creatorId, s.name, position = pos)
        val members = listOf(
            member(tieB, yt, 1),
            member(tieB, pt, 0),
            member(tieA, yt, 0),
            member(tieA, rss, 1),
            member(old, yt, 0),
            member(old, pt, 1),
            member(thin, yt, 0),
        )
        val links = mediaLinks(listOf(tieB, thin, tieA, old), members, listOf(yt, rss))
        assertEquals(listOf(9L, 2L, 3L), links.links.map { it.id })
        assertNull(links.byId(4))
        assertEquals(listOf(pt.memberKey, yt.memberKey), links.byId(3)!!.keys)
        assertEquals(listOf(false, true), links.byId(3)!!.members.map { it.followed })
        assertEquals(listOf(yt), links.byId(3)!!.followed)
        assertEquals(listOf(9L, 2L, 3L), links.of(yt.memberKey).map { it.id })
        assertEquals(listOf(9L, 3L), links.of(pt.key).map { it.id })
    }

    @Test fun memberKeysKnowTheirSourceAndReferences() {
        assertEquals(MemberKey(yt.source, SubscriptionKind.CHANNEL, yt.creatorId), yt.memberKey)
        assertEquals(SubKey(yt.source, yt.creatorId), yt.memberKey.subKey)
        assertFalse(yt.memberKey.isReference)
        val ref = MemberKey.reference(SubscriptionKind.SERIES, "tmdb:1")
        assertTrue(ref.isReference)
        assertEquals(MemberKey.REFERENCE_SOURCE, ref.source)
        assertEquals("tmdb:1", ref.refId)
        assertEquals(yt.memberKey, yt.asMember().key)
        assertEquals("Alice", yt.asMember().name)
        assertEquals("yt-av", yt.asMember().avatar)
    }

    @Test fun statsCountAChannelUnderItsLink() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        fun s(source: String, item: String, creator: String?, start: Long, watched: Long) = WatchSession(source, item, ContentType.VIDEO, item, creator, creator, start, start + watched, watched)
        val stats = watchStats(
            listOf(
                s(yt.source, "a", yt.creatorId, 0, 60_000),
                s(pt.source, "a", pt.creatorId, 10, 50_000),
                s(yt2.source, "b", yt2.creatorId, 20, 100_000),
                s(RSS_SOURCE, "c", null, 30, 10_000),
            ),
            TimeZone.UTC,
            lib.links(),
        )
        assertEquals(listOf("Alice", yt2.creatorId, null), stats.channels.map { it.name })
        val alice = stats.channels[0]
        assertEquals(110_000, alice.watchedMillis)
        assertEquals(2, alice.items)
        assertEquals(id, alice.mediaLinkId)
        assertEquals(pt.creatorId, alice.creatorId)
        assertEquals("link/$id", alice.key)
        assertNull(stats.channels[1].mediaLinkId)
        assertEquals(4, stats.channels.sumOf { it.items })
    }

    @Test fun statsCountASubscriptionUnderItsOldestLinkOnly() {
        val newer = MediaLink(id = 1, name = "Newer", createdAtMillis = 20)
        val older = MediaLink(id = 2, name = "Older", createdAtMillis = 10)
        fun m(link: MediaLink, s: Subscription, pos: Int) = MediaLinkMember(link.id, s.source, SubscriptionKind.CHANNEL, s.creatorId, s.name, position = pos)
        val links = mediaLinks(listOf(newer, older), listOf(m(newer, yt, 0), m(newer, rss, 1), m(older, yt, 0), m(older, pt, 1)), listOf(yt, pt, rss))
        val stats = watchStats(
            listOf(WatchSession(yt.source, "a", ContentType.VIDEO, "a", yt.creatorId, "Alice", 0, 60_000, 60_000)),
            TimeZone.UTC,
            links,
        )
        assertEquals(1, stats.channels.size)
        assertEquals(2L, stats.channels.single().mediaLinkId)
    }

    @Test fun rowsHideASubscriptionThatIsInAnyLinkAndShowTheLinkInstead() = runTest {
        val lib = seeded()
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val rows = subscriptionRows(lib.db.subscriptions().list(), lib.links())
        assertEquals(listOf("Alice", "Alice's blog", "Alice: the anime", "Bob"), rows.map { it.name })
        assertEquals(id, (rows[0] as SubscriptionRow.Linked).link.id)
        assertEquals("link" + Char(0) + id, rows[0].key)
        assertEquals(rss.source + Char(0) + rss.creatorId, rows[1].key)
        assertTrue(rows[1] is SubscriptionRow.Single)
    }
}
