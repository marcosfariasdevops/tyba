package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"

// why: one bundle serves every fake source; DATA (keyed by creator or series id) is what a test wants the source to answer, and each call asks the fake http so a test can see what was really fetched
private fun bundle(data: String) = """
const DATA = $data;
const entry = (id, e) => ({ seriesId: id, seriesTitle: DATA[id].title, sectionId: "s1", section: 1, number: e.n });
globalThis.extension = {
  async creator(id) {
    await http.get("https://example.org/creator/" + id);
    const d = DATA[id];
    if (!d || d.fail) throw new Error("gone");
    return { id, name: d.name, url: "https://example.org/c/" + id, avatar: d.avatar };
  },
  async uploads(id, cursor) {
    await http.get("https://example.org/uploads/" + id);
    const d = DATA[id];
    if (!d || d.fail) throw new Error("gone");
    return { items: d.items.map(i => ({ id: i.id, type: "video", title: i.title, url: "https://example.org/" + i.id, durationSeconds: i.dur, publishedAtMillis: i.at })) };
  },
  async series(id) {
    await http.get("https://example.org/series/" + id);
    const d = DATA[id];
    if (!d || d.fail) throw new Error("gone");
    return { id, title: d.title, url: "https://example.org/s/" + id, poster: d.poster, contentRating: d.rating, sections: [{ id: "s1", title: "S1", number: 1 }] };
  },
  async section(id, sectionId, cursor) {
    await http.get("https://example.org/section/" + id);
    const d = DATA[id];
    return { items: d.entries.map(e => ({ id: e.id, type: "video", title: "Ep " + e.n, url: "https://example.org/" + e.id, durationSeconds: 1400, publishedAtMillis: e.at, entry: entry(id, e) })) };
  } };"""

/** The media link page read model (ADR 0006 "The page"): the merged recent list, copies, Continue per series, member state and following from the page. */
class MediaLinkPageTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L

    private val calls = copyOnWriteList<String>()

    /** The url that never answers. */
    private var held: String? = null

    private val yt = Subscription("ch.yt", "UCa", "Alice")
    private val ptKey = MemberKey("ch.pt", SubscriptionKind.CHANNEL, "alice")
    private val pt = Subscription("ch.pt", "alice", "Alice")
    private val seriesA = Subscription("se.a", "sa", "Show A", kind = SubscriptionKind.SERIES)
    private val seriesB = Subscription("se.b", "sb", "Show B", kind = SubscriptionKind.SERIES)
    private val seriesC = Subscription("se.c", "sc", "Show C", kind = SubscriptionKind.SERIES)

    private fun quoted(s: String?) = if (s == null) "null" else "\"" + s + "\""

    private fun chan(id: String, name: String = "Alice", avatar: String? = null, fail: Boolean = false, items: String = "[]"): String {
        val a = quoted(avatar)
        return """"$id": {"name": "$name", "avatar": $a, "fail": $fail, "items": $items}"""
    }

    private fun ser(id: String, title: String = "Show", poster: String? = null, fail: Boolean = false, entries: String = "[]", rating: String? = null): String {
        val p = quoted(poster)
        val r = quoted(rating)
        return """"$id": {"title": "$title", "poster": $p, "fail": $fail, "entries": $entries, "rating": $r}"""
    }

    private fun upload(id: String, title: String, at: Long, dur: Long = 600) = """{"id": "$id", "title": "$title", "at": $at, "dur": $dur}"""
    private fun episode(id: String, n: Int, at: Long) = """{"id": "$id", "n": $n, "at": $at}"""

    private suspend fun graph(vararg data: String): TestGraph {
        val keys = Keys()
        val l = testGraph(
            extensionHttp = HttpFetcher {
                calls.add(it.url)
                if (it.url == held) awaitCancellation()
                HttpResponse(it.url, 200, emptyMap(), "{}")
            },
        )
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        val code = bundle(data.joinToString(prefix = "{", postfix = "}"))
        for (id in listOf("ch.yt", "ch.pt", "se.a", "se.b", "se.c")) {
            val mb = lenientJson.encodeToString(Manifest(id, id, "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
            l.db.extensions().upsertInstalled(InstalledExtension(id, REPO, id, "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
        }
        return l
    }

    private fun video(sub: Subscription, id: String, title: String, at: Long, duration: Long = 600) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://example.org/$id", durationSeconds = duration, publishedAtMillis = at)

    private fun episodeItem(sub: Subscription, id: String, n: Double, at: Long) = FeedItem(
        sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, "Ep $n", "https://example.org/$id", durationSeconds = 1400, publishedAtMillis = at,
        entry = EntryRef(sub.creatorId, sub.name, "s1", 1, n),
    )

    /** A page whose unfollowed members are done loading (the fetch happens once per collection, so this waits for it). */
    private suspend fun TestGraph.settled(id: Long, until: (MediaLinkPage) -> Boolean = { true }): MediaLinkPage = withTimeout(10_000) { mediaLinkRepository.mediaLinkPage(id).filterNotNull().first { p -> p.members.none { it.loading } && until(p) } }

    private fun MediaLinkPage.ids() = recent.map { it.item.itemId }

    private fun watch(sub: Subscription, id: String, n: Double) = PlayItem(
        sub.source,
        id,
        ContentType.VIDEO,
        "Ep $n",
        "https://example.org/$id",
        entry = EntryRef(sub.creatorId, sub.name, "s1", 1, n),
    )

    @Test fun aMissingLinkIsNull() = runBlocking<Unit> {
        assertNull(withTimeout(10_000) { graph().mediaLinkRepository.mediaLinkPage(9_999).first() })
    }

    @Test fun recentKeepsTheFirstOwnerOfRepeatedItemsAndSeparatesSameIdsFromOtherSources() {
        val a = Subscription("ch.a", "a", "A", kind = SubscriptionKind.CHANNEL)
        val b = Subscription("ch.a", "b", "B", kind = SubscriptionKind.CHANNEL)
        val c = Subscription("ch.b", "x", "X", kind = SubscriptionKind.CHANNEL)
        fun member(s: Subscription, position: Int) = MemberView(
            MediaLinkMember(1, s.source, s.kind, s.creatorId, s.name, type = ContentType.VIDEO, position = position),
            s,
        )
        val view = MediaLinkView(MediaLink(1, "L"), listOf(member(a, 0), member(b, 1), member(c, 2)))
        fun item(s: Subscription, id: String, title: String, at: Long) = FeedItem(s.source, id, s.creatorId, s.name, ContentType.VIDEO, title, "https://e/$id", publishedAtMillis = at)
        val repeated = item(a, "twice", "Twice", 200)
        val uploads = listOf(
            item(a, "same", "Alpha", 100),
            item(a, "same", "Alpha", 100),
            item(b, "same", "Beta", 500),
            item(c, "same", "Gamma", 300),
            repeated,
            repeated,
        )
        val page = page(view, uploads, emptyMap(), Distractions(), emptyList(), emptyList())
        assertEquals(listOf("ch.b" to "same", "ch.a" to "twice", "ch.a" to "same"), page.recent.map { it.item.source to it.item.itemId })
        assertEquals(listOf(c.memberKey, a.memberKey, a.memberKey), page.recent.map { it.member })
        assertTrue(page.recent.none { it.item.title == "Beta" })
    }

    @Test fun aSeriesMemberHasTheRatingItsSourceGaveIt() = runBlocking<Unit> {
        val lib = graph(ser("sb", "Show B", rating = "erotica"), chan("alice"))
        val id = lib.mediaLinkRepository.newMediaLink(NewMember(seriesB.memberKey, "Show B", type = ContentType.VIDEO), NewMember(ptKey, "Alice", type = ContentType.VIDEO))
        assertEquals(mapOf(seriesB.memberKey to ContentRating.EROTICA, ptKey to null), lib.settled(id).members.associate { it.view.key to it.rating })
    }

    @Test fun recentMergesAFollowedMembersFeedAndAnUnfollowedMembersFirstPageNewestFirst() = runBlocking<Unit> {
        val lib = graph(chan("alice", items = "[" + upload("p1", "Beta", t0 + day) + "]"))
        lib.db.subscriptions().insertIgnore(listOf(yt))
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), NewMember(ptKey, "Alice", type = ContentType.VIDEO))
        lib.feedWrites.store(listOf(video(yt, "y1", "Alpha", t0), video(yt, "y2", "Gamma", t0 + 2 * day)))
        val page = lib.settled(id)
        assertEquals(listOf("y2", "p1", "y1"), page.ids())
        assertEquals(ptKey, page.recent.first { it.item.itemId == "p1" }.member)
        assertEquals(yt.memberKey, page.recent.first { it.item.itemId == "y1" }.member)
        // why: an unfollowed member's page is shown, never written to the feed
        assertTrue(lib.db.feed().observeByCreator(pt.source, pt.creatorId).first().isEmpty())
        assertEquals(listOf(ptKey), page.members.filter { !it.view.followed }.map { it.view.key })
    }

    @Test fun copiesOfAFollowedAndAnUnfollowedChannelShowOnceWithTheOtherInOtherCopies() = runBlocking<Unit> {
        val lib = graph(chan("alice", items = "[" + upload("p1", "Rockets explained", t0 + day, 601) + "]"))
        lib.db.subscriptions().insertIgnore(listOf(yt))
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), NewMember(ptKey, "Alice", type = ContentType.VIDEO))
        lib.mediaLinkRepository.setSourceOrder(listOf("ch.yt", "ch.pt"))
        lib.feedWrites.store(listOf(video(yt, "y1", "Rockets explained", t0)))
        val page = lib.settled(id)
        assertEquals(listOf("y1"), page.ids())
        assertEquals(listOf("p1"), page.recent.single().otherCopies.map { it.itemId })
        lib.mediaLinkRepository.setPreferredSource(id, "ch.pt")
        val other = lib.settled(id)
        assertEquals(listOf("p1"), other.ids())
        assertEquals(listOf("y1"), other.recent.single().otherCopies.map { it.itemId })
        assertEquals(ptKey, other.recent.single().member)
    }

    @Test fun copiesOfAFollowedAndAnUnfollowedSeriesMatchByEntryNumber() = runBlocking<Unit> {
        val lib = graph(ser("sb", "Show B", entries = "[" + episode("b1", 1, t0 + day) + "," + episode("b2", 2, t0 + 2 * day) + "]"))
        lib.db.subscriptions().insertIgnore(listOf(seriesA))
        val id = lib.mediaLinkRepository.newMediaLink(seriesA.asMember(ContentType.VIDEO), NewMember(seriesB.memberKey, "Show B", type = ContentType.VIDEO))
        lib.mediaLinkRepository.setSourceOrder(listOf("se.a", "se.b"))
        lib.feedWrites.store(listOf(episodeItem(seriesA, "a1", 1.0, t0)))
        val page = lib.settled(id)
        assertEquals(listOf("b2", "a1"), page.ids())
        assertEquals(listOf("b1"), page.recent.last().otherCopies.map { it.itemId })
    }

    @Test fun continueGivesOneEntryPerSeriesMemberWithHistoryAndNoneForOneWithout() = runBlocking<Unit> {
        val lib = graph(
            ser("sa", entries = "[" + episode("a1", 1, t0) + "]"),
            ser("sb", entries = "[" + episode("b1", 1, t0) + "]"),
            ser("sc", entries = "[" + episode("c1", 1, t0) + "]"),
        )
        lib.db.subscriptions().insertIgnore(listOf(seriesA, seriesC))
        val id = lib.mediaLinkRepository.newMediaLink(seriesA.asMember(ContentType.VIDEO), NewMember(seriesC.memberKey, "Show C", type = ContentType.VIDEO))
        lib.mediaLinkRepository.addToMediaLink(id, NewMember(seriesB.memberKey, "Show B", type = ContentType.VIDEO))
        lib.history.recordProgress(watch(seriesA, "a1", 1.0), 30_000, 60_000, live = false)
        lib.history.recordProgress(watch(seriesB, "b1", 1.0), 30_000, 60_000, live = false)
        val page = lib.settled(id) { it.continues.size == 2 }
        assertEquals(listOf(seriesA.memberKey, seriesB.memberKey), page.continues.map { it.key })
        assertEquals(listOf("a1", "b1"), page.continues.map { it.next.item.itemId })
        assertEquals(listOf(ContentType.VIDEO, ContentType.VIDEO), page.continues.map { it.type })
        assertTrue(page.continues.all { it.next.resume })
    }

    @Test fun aSeriesThatTakesLongHoldsBackNoOtherContinue() = runBlocking<Unit> {
        val lib = graph(
            ser("sa", entries = "[" + episode("a1", 1, t0) + "," + episode("a2", 2, t0) + "]"),
            ser("sb", entries = "[" + episode("b1", 1, t0) + "," + episode("b2", 2, t0) + "]"),
        )
        held = "https://example.org/section/sa"
        lib.db.subscriptions().insertIgnore(listOf(seriesA, seriesB))
        val id = lib.mediaLinkRepository.newMediaLink(seriesA.asMember(ContentType.VIDEO), seriesB.asMember(ContentType.VIDEO))
        lib.history.markWatched(watch(seriesA, "a1", 1.0))
        lib.history.markWatched(watch(seriesB, "b1", 1.0))
        assertEquals(listOf("b2"), lib.settled(id) { it.continues.isNotEmpty() }.continues.map { it.next.item.itemId })
    }

    @Test fun aFailingUnfollowedMemberShowsItsErrorAndTheOthersItemsStillShow() = runBlocking<Unit> {
        val lib = graph(chan("alice", fail = true))
        lib.db.subscriptions().insertIgnore(listOf(yt))
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), NewMember(ptKey, "Alice", type = ContentType.VIDEO))
        lib.feedWrites.store(listOf(video(yt, "y1", "Alpha", t0)))
        val page = lib.settled(id)
        assertEquals(listOf("y1"), page.ids())
        assertNotNull(page.members.first { it.view.key == ptKey }.error)
        assertNull(page.members.first { it.view.key == yt.memberKey }.error)
        assertEquals(listOf(yt.memberKey, ptKey), page.members.map { it.view.key })
    }

    @Test fun openingThePageUpdatesAnUnfollowedMembersCachedNameAndAvatar() = runBlocking<Unit> {
        val lib = graph(
            chan("alice", name = "Fresh Alice", avatar = "https://example.org/alice.png"),
            ser("sa", title = "Fresh Show", poster = "https://example.org/sa.png"),
        )
        val id = lib.mediaLinkRepository.newMediaLink(
            NewMember(ptKey, "Old Alice", type = ContentType.VIDEO),
            NewMember(seriesA.memberKey, "Old Show", type = ContentType.VIDEO),
        )
        lib.settled(id) { p -> p.link.members.all { it.name.startsWith("Fresh") } }
        val rows = lib.db.mediaLinks().members(id).associateBy { it.key }
        assertEquals("Fresh Alice", rows.getValue(ptKey).name)
        assertEquals("https://example.org/alice.png", rows.getValue(ptKey).avatar)
        assertEquals("Fresh Show", rows.getValue(seriesA.memberKey).name)
        assertEquals("https://example.org/sa.png", rows.getValue(seriesA.memberKey).avatar)
    }

    @Test fun followMemberSubscribesAChannelAndASeriesAndUnfollowMemberKeepsTheMember() = runBlocking<Unit> {
        val lib = graph(
            chan("alice", name = "Fresh Alice", avatar = "https://example.org/alice.png"),
            ser("sb", title = "Show B", poster = "https://example.org/sb.png", entries = "[" + episode("b1", 1, t0) + "]"),
        )
        val id = lib.mediaLinkRepository.newMediaLink(NewMember(ptKey, "Alice", type = ContentType.VIDEO), NewMember(seriesB.memberKey, "Show B", type = ContentType.VIDEO))
        lib.mediaLinkRepository.followMember(id, ptKey)
        lib.mediaLinkRepository.followMember(id, seriesB.memberKey)
        val channel = lib.db.subscriptions().get("ch.pt", "alice")
        assertNotNull(channel)
        assertEquals(SubscriptionKind.CHANNEL, channel.kind)
        val series = lib.db.subscriptions().get("se.b", "sb")
        assertNotNull(series)
        assertEquals(SubscriptionKind.SERIES, series.kind)
        assertEquals(listOf(true, true), lib.settled(id).members.map { it.view.followed })
        assertTrue(lib.db.tracked().list().isEmpty(), "following a member does not save it to the library")
        lib.tracking.save(TrackedWork("se.b", "sb", ContentType.VIDEO, "Show B", addedAtMillis = 1, updatedAtMillis = 1))
        lib.mediaLinkRepository.unfollowMember(id, ptKey)
        lib.mediaLinkRepository.unfollowMember(id, seriesB.memberKey)
        assertNotNull(lib.db.tracked().get("se.b", "sb"), "unfollowing a member keeps it in the library")
        assertNull(lib.db.subscriptions().get("ch.pt", "alice"))
        assertNull(lib.db.subscriptions().get("se.b", "sb"))
        assertEquals(setOf(ptKey, seriesB.memberKey), lib.db.mediaLinks().members(id).map { it.key }.toSet())
        assertEquals(1, lib.db.mediaLinks().list().size)
    }

    @Test fun followMemberRefusesAReferenceMember() = runBlocking<Unit> {
        val lib = graph()
        val ref = MemberKey.reference(SubscriptionKind.CHANNEL, "youtube:abc")
        lib.db.subscriptions().insertIgnore(listOf(yt))
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), NewMember(ref, "Not on your sources"))
        assertFailsWith<IllegalArgumentException> { lib.mediaLinkRepository.followMember(id, ref) }
    }

    @Test fun followedAndReferenceMembersAreNeverFetched() = runBlocking<Unit> {
        val lib = graph(chan("UCa"), ser("sa", entries = "[" + episode("a1", 1, t0) + "]"))
        lib.db.subscriptions().insertIgnore(listOf(yt, seriesA))
        val ref = MemberKey.reference(SubscriptionKind.CHANNEL, "youtube:abc")
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), seriesA.asMember(ContentType.VIDEO))
        lib.mediaLinkRepository.addToMediaLink(id, NewMember(ref, "Not on your sources"))
        lib.feedWrites.store(listOf(video(yt, "y1", "Alpha", t0)))
        lib.history.recordProgress(watch(seriesA, "a1", 1.0), 30_000, 60_000, live = false)
        val page = lib.settled(id) { it.continues.size == 1 }
        assertEquals(listOf("y1"), page.ids())
        val refState = page.members.first { it.view.key == ref }
        assertNull(refState.error)
        assertEquals(false, refState.loading)
        assertTrue(calls.isEmpty(), "fetched: $calls")
    }

    @Test fun theUnfollowedFetchHappensOncePerCollectionNotOnEveryEmission() = runBlocking<Unit> {
        val lib = graph(chan("alice", items = "[" + upload("p1", "Beta", t0 + day) + "]"))
        lib.db.subscriptions().insertIgnore(listOf(yt))
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(ContentType.VIDEO), NewMember(ptKey, "Alice", type = ContentType.VIDEO))
        lib.feedWrites.store(listOf(video(yt, "y1", "Alpha", t0)))
        withTimeout(10_000) {
            var emissions = 0
            lib.mediaLinkRepository.mediaLinkPage(id).filterNotNull().first { p ->
                if (p.members.any { it.loading }) return@first false
                if (++emissions == 1) lib.feedWrites.store(listOf(video(yt, "y2", "Gamma", t0 + 2 * day)))
                p.ids().contains("y2")
            }
        }
        assertEquals(1, calls.count { it.contains("/uploads/alice") }, "fetched: $calls")
    }

    @Test fun aRetryFetchesOnlyTheMembersThatFailedAndKeepsTheOthersItems() = runBlocking<Unit> {
        val lib = graph(chan("alice", items = "[" + upload("p1", "Beta", t0 + day) + "]"), chan("bob", fail = true))
        val bob = MemberKey("ch.yt", SubscriptionKind.CHANNEL, "bob")
        val id = lib.mediaLinkRepository.newMediaLink(NewMember(ptKey, "Alice", type = ContentType.VIDEO), NewMember(bob, "Bob", type = ContentType.VIDEO))
        val retries = MutableStateFlow(0)
        val pages = copyOnWriteList<MediaLinkPage>()
        val watching = launch { lib.mediaLinkRepository.mediaLinkPage(id, retries.drop(1)).filterNotNull().collect { pages.add(it) } }
        withTimeout(10_000) {
            while (pages.none { p -> p.members.none { it.loading } }) delay(10)
            retries.value = 1
            while (calls.count { it.contains("/creator/bob") } < 2) delay(10)
            while (pages.last().members.any { it.loading }) delay(10)
        }
        watching.cancel()
        assertEquals(1, calls.count { it.contains("/creator/alice") }, "fetched: $calls")
        assertEquals(1, calls.count { it.contains("/uploads/alice") }, "fetched: $calls")
        val shown = pages.dropWhile { it.ids().isEmpty() }
        assertTrue(shown.isNotEmpty() && shown.all { it.ids() == listOf("p1") })
        assertNotNull(pages.last().members.first { it.view.key == bob }.error)
    }
}
