package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentCutoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.rfc1123
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val START = 1_800_000_000_000L
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR
private const val FEED = "https://h/feed"
private const val SOURCE = "test.ext"
private const val CHANNEL = "ch1"

private val SOURCE_BUNDLE = """globalThis.extension = {
  async uploads(id) {
    const res = await http.get("https://example.org/u/" + id);
    if (res.status !== 200) throw new Error("refused " + res.status);
    return { items: [{ id: "old", type: "video", title: "Old", url: "https://e/old", publishedAtMillis: ${START + DAY} }] };
  }
};"""

private class RssFx {
    data class Entry(val id: String, val publishedAt: Long?)

    var now: Long = START
    var failing: Boolean = false
    var duringFetch: (() -> Unit)? = null
    val entries: MutableList<Entry> = mutableListOf()
    val lib: TestGraph = testGraph(
        HttpClient(
            MockEngine {
                duringFetch?.invoke()
                if (failing) respond("", HttpStatusCode.InternalServerError) else respond(rss())
            },
        ) { expectSuccess = true },
        clock = { now },
    )

    private fun rss(): String = "<rss><channel><title>T</title>" + entries.joinToString("") { entry ->
        val date = entry.publishedAt?.let { "<pubDate>${rfc1123(it)}</pubDate>" } ?: ""
        "<item><title>${entry.id}</title><link>https://x/${entry.id}</link><guid>${entry.id}</guid>$date</item>"
    } + "</channel></rss>"

    suspend fun followPending() {
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, FEED, "T"))
        lib.db.followStates().upsert(FollowState(RSS_SOURCE, FEED))
    }

    suspend fun followComplete(baselineAt: Long = START) {
        lib.db.subscriptions().upsert(Subscription(RSS_SOURCE, FEED, "T"))
        lib.db.followStates().upsert(FollowState(RSS_SOURCE, FEED, baselineComplete = true, baselineAtMillis = baselineAt))
    }

    suspend fun round(): RefreshResult = lib.feed.refresh(RefreshMode.ALL)

    suspend fun events(): List<InboxEvent> = lib.db.inbox().list()
}

private suspend fun extensionGraph(ok: () -> Boolean, clock: () -> Long): TestGraph {
    val keys = Keys()
    val l = testGraph(
        extensionHttp = HttpFetcher { req -> HttpResponse(req.url, if (ok()) 200 else 503, emptyMap(), "") },
        clock = clock,
    )
    l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
    val mb = lenientJson.encodeToString(manifest().copy(id = SOURCE))
    l.db.extensions().upsertInstalled(
        InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, SOURCE_BUNDLE, keys.sign(mb.encodeToByteArray(), SOURCE_BUNDLE.encodeToByteArray())),
    )
    return l
}

private const val CHANNEL_BUNDLE = """globalThis.extension = {
  async uploads(id) {
    const res = await http.get("https://example.org/u/" + id);
    if (res.status !== 200) throw new Error("refused " + res.status);
    return JSON.parse(res.body);
  }
};"""

private suspend fun channelGraph(clock: () -> Long, ok: () -> Boolean, body: () -> String): TestGraph {
    val keys = Keys()
    val l = testGraph(
        extensionHttp = HttpFetcher { req -> HttpResponse(req.url, if (ok()) 200 else 503, emptyMap(), body()) },
        clock = clock,
    )
    l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
    val mb = lenientJson.encodeToString(manifest().copy(id = SOURCE))
    l.db.extensions().upsertInstalled(
        InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, CHANNEL_BUNDLE, keys.sign(mb.encodeToByteArray(), CHANNEL_BUNDLE.encodeToByteArray())),
    )
    return l
}

private suspend fun recentTitles(lib: TestGraph, now: Long): List<String> = lib.feed.items(
    FeedFilter(recentSinceMillis = recentCutoff(now, RecentWindow.DAYS_14), recentNowMillis = now),
).first().map { it.title }

private fun event(id: String, generation: Int = 0, ackAtMillis: Long? = null, ackOrigin: InboxAckOrigin? = null) = InboxEvent(
    source = "a",
    itemId = id,
    creatorId = "c1",
    creatorName = "C1",
    type = ContentType.VIDEO,
    title = id,
    url = "https://x/$id",
    entryKey = "a:$id",
    subSource = "a",
    subCreatorId = "c1",
    generation = generation,
    firstSeenAtMillis = START,
    discovery = InboxDiscovery.DATED,
    ackAtMillis = ackAtMillis,
    ackOrigin = ackOrigin,
)

/** Each follow has its own event of the entry, and the Inbox shows the entry once. */
private suspend fun assertOneEntry(lib: TestGraph, entryKey: String, itemIds: Set<String>) {
    val events = lib.db.inbox().list()
    assertEquals(itemIds, events.map { it.itemId }.toSet())
    assertEquals(setOf(entryKey), events.map { it.entryKey }.toSet())
    assertEquals(1, lib.get<InboxRepository>().pendingGroups().first().single().pendingCount)
}

private fun video(sub: Subscription, id: String, title: String, at: Long, duration: Long = 600) = FeedItem(
    source = sub.source,
    itemId = id,
    creatorId = sub.creatorId,
    creatorName = sub.name,
    type = ContentType.VIDEO,
    title = title,
    url = "https://x/$id",
    durationSeconds = duration,
    publishedAtMillis = at,
)

class InboxRecorderTest {
    @Test fun followingThenFirstSuccessfulRefreshSetsBaselineAndRecordsNothing() = runTest {
        var now = START
        var ok = false
        val l = extensionGraph({ ok }, { now })
        l.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())
        assertEquals(FollowState(SOURCE, CHANNEL), l.db.followStates().get(SOURCE, CHANNEL))

        ok = true
        now = START + HOUR
        val result = l.feed.refresh(RefreshMode.ALL)
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")
        assertEquals(
            FollowState(SOURCE, CHANNEL, generation = 0, baselineComplete = true, baselineAtMillis = now),
            l.db.followStates().get(SOURCE, CHANNEL),
        )
        assertNotNull(l.db.feed().get(SOURCE, "old"))
        assertEquals(emptyList(), l.db.inbox().list())
    }

    @Test fun aLaterRoundRecordsANewDatedItem() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + DAY
        f.entries += RssFx.Entry("new", f.now - HOUR)
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        val e = f.events().single()
        assertEquals(RSS_SOURCE, e.source)
        assertEquals("$FEED#new", e.itemId)
        assertEquals("new", e.title)
        assertEquals(RSS_SOURCE, e.subSource)
        assertEquals(FEED, e.subCreatorId)
        assertEquals(0, e.generation)
        assertEquals(f.now, e.firstSeenAtMillis)
        assertEquals(InboxDiscovery.DATED, e.discovery)
        assertEquals("$RSS_SOURCE:$FEED#new", e.entryKey)
        assertNull(e.ackAtMillis)
    }

    @Test fun aDatedItemDiscoveredFiveDaysLateAfterTheBaselineIsRecorded() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + 10 * DAY
        f.entries += RssFx.Entry("late", f.now - 5 * DAY)
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        val e = f.events().single()
        assertEquals("late", e.title)
        assertEquals(InboxDiscovery.DATED, e.discovery)
    }

    @Test fun anItemPublishedBeforeTheBaselineIsNotRecorded() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + 10 * DAY
        f.entries += RssFx.Entry("backfill", START - 1)
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        assertNotNull(f.lib.db.feed().get(RSS_SOURCE, "$FEED#backfill"))
        assertEquals(emptyList(), f.events())
    }

    @Test fun aFailedFirstRefreshLeavesTheBaselinePending() = runTest {
        val f = RssFx()
        f.followPending()
        f.failing = true
        f.now = START + HOUR
        val result = f.round()
        assertTrue(result.failed.isNotEmpty())
        val state = assertNotNull(f.lib.db.followStates().get(RSS_SOURCE, FEED))
        assertFalse(state.baselineComplete)
        assertNull(state.baselineAtMillis)
        assertEquals(emptyList(), f.events())
    }

    @Test fun aRepeatedRefreshRecordsOnce() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + DAY
        f.entries += RssFx.Entry("once", f.now - HOUR)
        val first = f.round()
        assertTrue(first.failed.isEmpty(), "refresh failed: ${first.failed}")
        f.now += HOUR
        val second = f.round()
        assertTrue(second.failed.isEmpty(), "refresh failed: ${second.failed}")

        assertEquals(1, f.events().size)
    }

    @Test fun anUndatedNewItemIsRecordedAsUndated() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + DAY
        f.lib.db.feed().upsertAll(
            listOf(
                FeedItem(
                    RSS_SOURCE, "$FEED#known", FEED, "T", ContentType.VIDEO, "known", "https://x/known",
                    fetchedAtMillis = START, firstSeenAtMillis = START,
                ),
            ),
        )
        f.entries += RssFx.Entry("undated", null)
        f.entries += RssFx.Entry("known", null)
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        val e = f.events().single()
        assertEquals("undated", e.title)
        assertEquals(InboxDiscovery.UNDATED, e.discovery)
    }

    @Test fun mutedChannelAndNewUploadsOffStillRecord() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.lib.subscriptions.setNotify(assertNotNull(f.lib.db.subscriptions().get(RSS_SOURCE, FEED)), NotifyMode.NEVER)
        f.lib.prefs.set(NewUploadsPref, false)
        f.now = START + DAY
        f.entries += RssFx.Entry("muted", f.now - HOUR)
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        assertEquals(listOf("muted"), f.events().map { it.title })
    }

    @Test fun threeTranslationsOfChapterTwelveRecordOneEvent() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val sub = Subscription("manga", "show", "Show", kind = SubscriptionKind.SERIES)
        lib.db.subscriptions().upsert(sub)
        lib.db.followStates().upsert(FollowState(sub.source, sub.creatorId, baselineComplete = true, baselineAtMillis = START))
        fun translation(id: String) = FeedItem(
            source = sub.source,
            itemId = id,
            creatorId = sub.creatorId,
            creatorName = sub.name,
            type = ContentType.COMIC,
            title = "Chapter 12 $id",
            url = "https://x/$id",
            publishedAtMillis = START + DAY,
            entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 12.0),
        )

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(translation("en"), translation("pt"), translation("es")), null)
            flush()
        }

        assertEquals(1, lib.db.inbox().list().size)
    }

    @Test fun twoLinkedCopiesGiveOneEntry() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, baselineComplete = true, baselineAtMillis = START),
                FollowState(b.source, b.creatorId, baselineComplete = true, baselineAtMillis = START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(a.source, b.source))
        val at = START + DAY
        val first = video(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)
        val copy = video(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)

        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(first), null)
            add(b, listOf(copy), null)
            flush()
        }

        assertOneEntry(lib, "${a.source}:ya", setOf("ya", "pb"))
    }

    @Test fun anAcknowledgedEntryIsNotRecordedAgainInTheSameGeneration() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val sub = Subscription("manga", "show", "Show", kind = SubscriptionKind.SERIES)
        lib.db.subscriptions().upsert(sub)
        lib.db.followStates().upsert(FollowState(sub.source, sub.creatorId, baselineComplete = true, baselineAtMillis = START))
        fun chapter(id: String) = FeedItem(
            source = sub.source,
            itemId = id,
            creatorId = sub.creatorId,
            creatorName = sub.name,
            type = ContentType.COMIC,
            title = "Chapter 12 $id",
            url = "https://x/$id",
            publishedAtMillis = START + DAY,
            entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = 12.0),
        )

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("en")), null)
            flush()
        }
        val recorded = lib.db.inbox().list().single()
        lib.db.inbox().markAck(listOf(recorded.entryKey), START + DAY, InboxAckOrigin.OPEN)

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("pt")), null)
            flush()
        }

        val events = lib.db.inbox().list()
        assertEquals(1, events.size)
        assertEquals("en", events.single().itemId)
    }

    @Test fun unfollowIncrementsGenerationAndDeletesPendingEvents() = runTest {
        val lib = testGraph(clock = { START })
        lib.db.subscriptions().upsert(Subscription("a", "c1", "C1"))
        lib.db.followStates().upsert(FollowState("a", "c1", generation = 0, baselineComplete = true, baselineAtMillis = START))
        lib.db.subscriptions().upsert(Subscription("b", "c2", "C2"))
        lib.db.followStates().upsert(FollowState("b", "c2", generation = 0, baselineComplete = true, baselineAtMillis = START))
        lib.db.history().upsert(HistoryEntry("a", "h1", ContentType.VIDEO, "h1", "https://x/h1", lastWatchedAtMillis = START))
        lib.db.tracked().upsert(TrackedWork("a", "s1", ContentType.VIDEO, "S1", addedAtMillis = START, updatedAtMillis = START))
        lib.db.inbox().insertIgnore(
            listOf(
                event("pending"),
                event("acked", ackAtMillis = START, ackOrigin = InboxAckOrigin.OPEN),
                event("other", ackAtMillis = null).copy(subSource = "b", subCreatorId = "c2", entryKey = "b:other"),
            ),
        )

        lib.subscriptions.remove("a", "c1")

        assertNull(lib.db.subscriptions().get("a", "c1"))
        val state = assertNotNull(lib.db.followStates().get("a", "c1"))
        assertEquals(1, state.generation)
        assertFalse(state.baselineComplete)
        assertNull(state.baselineAtMillis)
        assertEquals(setOf("acked", "other"), lib.db.inbox().list().map { it.itemId }.toSet())
        assertEquals(0, assertNotNull(lib.db.followStates().get("b", "c2")).generation)
        assertNotNull(lib.db.history().get("a", "h1"))
        assertNotNull(lib.db.tracked().get("a", "s1"))
    }

    @Test fun refollowIncrementsGenerationAndIgnoresTheOldCatalogue() = runTest {
        var now = START
        var ok = true
        val l = extensionGraph({ ok }, { now })
        l.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())
        val followed = assertNotNull(l.db.followStates().get(SOURCE, CHANNEL))
        assertEquals(0, followed.generation)
        assertTrue(followed.baselineComplete)
        assertEquals(START, followed.baselineAtMillis)
        now += HOUR
        assertTrue(l.feed.refresh(RefreshMode.ALL).failed.isEmpty())
        assertTrue(assertNotNull(l.db.followStates().get(SOURCE, CHANNEL)).baselineComplete)

        l.subscriptions.remove(SOURCE, CHANNEL)
        val afterRemove = assertNotNull(l.db.followStates().get(SOURCE, CHANNEL))
        assertEquals(1, afterRemove.generation)
        assertNull(l.db.subscriptions().get(SOURCE, CHANNEL))

        ok = false
        now += HOUR
        l.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())
        val refollowed = assertNotNull(l.db.followStates().get(SOURCE, CHANNEL))
        assertEquals(2, refollowed.generation)
        assertFalse(refollowed.baselineComplete)
        assertNull(refollowed.baselineAtMillis)

        ok = true
        now += HOUR
        val result = l.feed.refresh(RefreshMode.ALL)
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")
        assertNotNull(l.db.feed().get(SOURCE, "old"))
        val afterRefresh = assertNotNull(l.db.followStates().get(SOURCE, CHANNEL))
        assertTrue(afterRefresh.baselineComplete)
        assertEquals(now, afterRefresh.baselineAtMillis)
        assertEquals(2, afterRefresh.generation)
        assertEquals(emptyList(), l.db.inbox().list())
    }

    @Test fun openingAFollowedChannelPageThenRefreshingRecordsItsNewUploadOnce() = runTest {
        var now = START
        var uploads = """{"items":[]}"""
        val lib = channelGraph({ now }, { true }, { uploads })
        lib.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())
        assertTrue(assertNotNull(lib.db.followStates().get(SOURCE, CHANNEL)).baselineComplete)

        now += DAY
        uploads = """{"items":[{"id":"fresh","type":"video","title":"Fresh","url":"https://e/fresh","publishedAtMillis":${now - HOUR}}]}"""
        lib.channels.tab(SOURCE, CHANNEL, CreatorTab.VIDEOS)
        assertEquals(listOf("fresh"), lib.db.inbox().list().map { it.itemId })

        val result = lib.feed.refresh(RefreshMode.ALL)
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")
        assertEquals(listOf("fresh"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun anItemPublishedBetweenASuccessfulFollowFetchAndTheNextRefreshIsRecorded() = runTest {
        var now = START
        var uploads = """{"items":[{"id":"old","type":"video","title":"Old","url":"https://e/old","publishedAtMillis":${START - HOUR}}]}"""
        val lib = channelGraph({ now }, { true }, { uploads })
        lib.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())
        val followed = assertNotNull(lib.db.followStates().get(SOURCE, CHANNEL))
        assertTrue(followed.baselineComplete)
        assertEquals(START, followed.baselineAtMillis)
        assertEquals(emptyList(), lib.db.inbox().list())

        now = START + DAY
        uploads = """{"items":[
            {"id":"new","type":"video","title":"New","url":"https://e/new","publishedAtMillis":${START + HOUR}},
            {"id":"old","type":"video","title":"Old","url":"https://e/old","publishedAtMillis":${START - HOUR}}
        ]}"""
        val result = lib.feed.refresh(RefreshMode.ALL)
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")
        assertEquals(listOf("new"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun aFailedFollowFetchLeavesTheBaselinePending() = runTest {
        var now = START
        val lib = channelGraph({ now }, { false }, { """{"items":[]}""" })
        lib.subscriptions.subscribe(SOURCE, CreatorRef(CHANNEL, "Chan"), emptySet())

        assertNotNull(lib.db.subscriptions().get(SOURCE, CHANNEL)?.lastError)
        val state = assertNotNull(lib.db.followStates().get(SOURCE, CHANNEL))
        assertFalse(state.baselineComplete)
        assertNull(state.baselineAtMillis)
        assertEquals(emptyList(), lib.db.inbox().list())
    }

    @Test fun aRestoredSubscriptionWithoutAFollowStateCompletesItsBaselineThenRecordsTheSecondRefresh() = runTest {
        val src = testGraph()
        src.db.subscriptions().upsert(Subscription(RSS_SOURCE, FEED, "T"))
        val f = RssFx()
        f.lib.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertNull(f.lib.db.followStates().get(RSS_SOURCE, FEED))

        f.now = START
        f.entries += RssFx.Entry("old", START - HOUR)
        val first = f.round()
        assertTrue(first.failed.isEmpty(), "refresh failed: ${first.failed}")
        val state = assertNotNull(f.lib.db.followStates().get(RSS_SOURCE, FEED))
        assertEquals(0, state.generation)
        assertTrue(state.baselineComplete)
        assertEquals(START, state.baselineAtMillis)
        assertEquals(emptyList(), f.events())

        f.now = START + DAY
        f.entries += RssFx.Entry("new", START + HOUR)
        val second = f.round()
        assertTrue(second.failed.isEmpty(), "refresh failed: ${second.failed}")
        assertEquals(listOf("new"), f.events().map { it.title })
    }

    @Test fun anUndatedInitialCatalogueStaysOutOfRecentWhenTheClockAdvancesDuringTheRound() = runTest {
        val f = RssFx()
        f.followPending()
        f.now = START
        f.entries += RssFx.Entry("undated", null)
        f.duringFetch = { f.now = START + HOUR }
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        val item = assertNotNull(f.lib.db.feed().get(RSS_SOURCE, "$FEED#undated"))
        assertEquals(START, item.firstSeenAtMillis)
        assertEquals(emptyList(), recentTitles(f.lib, f.now))
    }

    @Test fun aFutureDatedItemOfTheInitialCatalogueIsNotRecordedAtTheNextRefresh() = runTest {
        val f = RssFx()
        f.followPending()
        f.now = START
        f.entries += RssFx.Entry("scheduled", START + 10 * DAY)
        f.duringFetch = { f.now = START + HOUR }
        val first = f.round()
        assertTrue(first.failed.isEmpty(), "refresh failed: ${first.failed}")
        assertEquals(START, assertNotNull(f.lib.db.followStates().get(RSS_SOURCE, FEED)).baselineAtMillis)
        assertEquals(START + HOUR, assertNotNull(f.lib.db.feed().get(RSS_SOURCE, "$FEED#scheduled")).publishedAtMillis)

        f.duringFetch = null
        f.now = START + DAY
        val second = f.round()
        assertTrue(second.failed.isEmpty(), "refresh failed: ${second.failed}")
        assertEquals(emptyList(), f.events())
    }

    @Test fun anUndatedCatalogueOfASyncedBaselineWithoutLocalFeedRowsStaysOutOfRecent() = runTest {
        val f = RssFx()
        f.followComplete(START)
        f.now = START + 10 * DAY
        f.entries += RssFx.Entry("undated", null)
        f.duringFetch = { f.now += HOUR }
        val result = f.round()
        assertTrue(result.failed.isEmpty(), "refresh failed: ${result.failed}")

        val item = assertNotNull(f.lib.db.feed().get(RSS_SOURCE, "$FEED#undated"))
        assertEquals(START, item.firstSeenAtMillis)
        val state = assertNotNull(f.lib.db.followStates().get(RSS_SOURCE, FEED))
        assertTrue(state.baselineComplete)
        assertEquals(START, state.baselineAtMillis)
        assertEquals(emptyList(), recentTitles(f.lib, f.now))
    }

    @Test fun aDatedFeedRowThatArrivedBySyncWithoutAnEventIsRecordedAtTheNextRefresh() = runTest {
        val now = START + 10 * DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        val synced = FeedItem(
            "rss", "synced", "c1", "c1", ContentType.VIDEO, "Synced", "https://x/synced",
            publishedAtMillis = START + DAY, firstSeenAtMillis = now - 5 * DAY,
        )
        lib.db.feed().upsertAll(listOf(synced))

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(synced), null)
            flush()
        }

        assertEquals(listOf("synced"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun aDatedFeedRowFirstSeenMoreThanThirtyDaysAgoIsNotRecorded() = runTest {
        val now = START + 40 * DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        val synced = FeedItem(
            "rss", "synced", "c1", "c1", ContentType.VIDEO, "Synced", "https://x/synced",
            publishedAtMillis = START + DAY, firstSeenAtMillis = now - 31 * DAY,
        )
        lib.db.feed().upsertAll(listOf(synced))

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(synced), null)
            flush()
        }

        assertEquals(emptyList(), lib.db.inbox().list())
    }

    @Test fun aNewItemPublishedMoreThanAYearAgoIsNotRecorded() = runTest {
        val now = START + 400 * DAY
        val lib = testGraph(clock = { now })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        fun video(id: String, at: Long) = FeedItem("rss", id, "c1", "c1", ContentType.VIDEO, id, "https://x/$id", publishedAtMillis = at)

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("inside", now - 364 * DAY), video("outside", now - 366 * DAY)), null)
            flush()
        }

        assertEquals(listOf("inside"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun anUndatedItemBroughtOntoThePageByARemovalRecordsNothing() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        fun video(id: String) = FeedItem("rss", id, "c1", "c1", ContentType.VIDEO, id, "https://x/$id")
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("a"), video("b")), null)
            flush()
        }
        assertTrue(lib.db.inbox().list().isEmpty())

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("b"), video("c")), null)
            flush()
        }

        assertNotNull(lib.db.feed().get("rss", "c"))
        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun aReorderOfAnUndatedListRecordsNothing() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        fun video(id: String) = FeedItem("rss", id, "c1", "c1", ContentType.VIDEO, id, "https://x/$id")
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("a"), video("b")), null)
            flush()
        }

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("b"), video("a")), null)
            flush()
        }

        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun anUndatedListWithNoKnownItemRecordsNothing() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        fun video(id: String) = FeedItem("rss", id, "c1", "c1", ContentType.VIDEO, id, "https://x/$id")

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("fresh1"), video("fresh2")), null)
            flush()
        }

        assertNotNull(lib.db.feed().get("rss", "fresh1"))
        assertNotNull(lib.db.feed().get("rss", "fresh2"))
        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun anUndatedNewHeadItemIsRecorded() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        fun video(id: String) = FeedItem("rss", id, "c1", "c1", ContentType.VIDEO, id, "https://x/$id")
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("known")), null)
            flush()
        }

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(video("head"), video("known")), null)
            flush()
        }

        assertEquals(listOf("head"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun anUndatedHigherChapterNumberIsRecordedAndALowerOneIsNot() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("manga", "show", name = "Show")
        val sub = assertNotNull(lib.db.subscriptions().get("manga", "show"))
        fun chapter(id: String, number: Double) = FeedItem(
            "manga",
            id,
            "show",
            "Show",
            ContentType.COMIC,
            "Ch $number",
            "https://x/$id",
            entry = EntryRef("series-1", "Show", sectionId = "s1", section = 1, number = number),
        )
        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("ch5", 5.0), chapter("ch7", 7.0)), null)
            flush()
        }
        assertTrue(lib.db.inbox().list().isEmpty())

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(chapter("ch8", 8.0), chapter("ch7", 7.0), chapter("ch5", 5.0), chapter("ch4", 4.0)), null)
            flush()
        }

        assertEquals(listOf("ch8"), lib.db.inbox().list().map { it.itemId })
    }

    @Test fun anItemWithAHistoryRowIsNotRecorded() = runTest {
        val lib = testGraph(clock = { START + DAY })
        lib.follow("rss", "c1")
        val sub = assertNotNull(lib.db.subscriptions().get("rss", "c1"))
        lib.db.history().upsert(HistoryEntry("rss", "watched", ContentType.VIDEO, "Watched", "https://x/watched", lastWatchedAtMillis = START))
        val item = FeedItem("rss", "watched", "c1", "c1", ContentType.VIDEO, "Watched", "https://x/watched", publishedAtMillis = START + HOUR)

        RefreshWrites(lib.koin.get()).run {
            add(sub, listOf(item), null)
            flush()
        }

        assertNotNull(lib.db.feed().get("rss", "watched"))
        assertTrue(lib.db.inbox().list().isEmpty())
    }

    @Test fun aLinkedCopyArrivingFirstAndThePreferredCopyALaterRoundGiveOneEntry() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, baselineComplete = true, baselineAtMillis = START),
                FollowState(b.source, b.creatorId, baselineComplete = true, baselineAtMillis = START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(a.source, b.source))
        val at = START + DAY
        val copy = video(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)
        val preferred = video(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)

        RefreshWrites(lib.koin.get()).run {
            add(b, listOf(copy), null)
            flush()
        }
        assertEquals(1, lib.db.inbox().list().size)

        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(preferred), null)
            flush()
        }

        assertOneEntry(lib, "${a.source}:ya", setOf("ya", "pb"))
    }

    @Test fun aCopyArrivingAfterItsPreferredEventKeepsThePreferredKey() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, baselineComplete = true, baselineAtMillis = START),
                FollowState(b.source, b.creatorId, baselineComplete = true, baselineAtMillis = START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(a.source, b.source))
        val at = START + DAY
        val preferred = video(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)
        val copy = video(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)

        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(preferred), null)
            flush()
        }
        RefreshWrites(lib.koin.get()).run {
            add(b, listOf(copy), null)
            flush()
        }

        assertOneEntry(lib, "${a.source}:ya", setOf("ya", "pb"))
    }

    @Test fun linkedFollowsWithDifferentGenerationsGiveOneEntry() = runTest {
        val lib = testGraph(clock = { START + DAY })
        val a = Subscription("youtube", "UCa", "Alice")
        val b = Subscription("peertube", "alice@pt", "Alice")
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        lib.db.followStates().upsertAll(
            listOf(
                FollowState(a.source, a.creatorId, generation = 1, baselineComplete = true, baselineAtMillis = START),
                FollowState(b.source, b.creatorId, generation = 0, baselineComplete = true, baselineAtMillis = START),
            ),
        )
        lib.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(a.source, b.source))
        val at = START + DAY
        val first = video(a, "ya", "Rockets explained", at = at - 1_000, duration = 600)
        val copy = video(b, "pb", "Rockets Explained!", at = at - 500, duration = 601)

        RefreshWrites(lib.koin.get()).run {
            add(a, listOf(first), null)
            add(b, listOf(copy), null)
            flush()
        }

        assertOneEntry(lib, "${a.source}:ya", setOf("ya", "pb"))
    }

    @Test fun followingAChannelDropsItsOldLegacyPendingEvents() = runTest {
        val lib = testGraph(clock = { START })
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("legacy-pending", source = "a", subSource = "a", subCreatorId = "c1").copy(discovery = InboxDiscovery.LEGACY),
                inboxEvent("legacy-acked", source = "a", subSource = "a", subCreatorId = "c1", ackAtMillis = START, ackOrigin = InboxAckOrigin.LEGACY)
                    .copy(discovery = InboxDiscovery.LEGACY),
            ),
        )

        lib.subscriptions.importAll(listOf(Subscription("a", "c1", "C1")))

        assertEquals(listOf("legacy-acked"), lib.db.inbox().list().map { it.itemId })
    }
}
