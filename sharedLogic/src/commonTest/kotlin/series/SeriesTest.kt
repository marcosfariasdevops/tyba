package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.nameCandidates
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionReads
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

// why: series() asks the fake http so a test can count how often the source was really called; s1 has two entries, s2 has three over two pages, s3 is empty
private const val SERIES_BUNDLE = """
const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/e" + s + n,
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s" + s, section: s, number: n } });
globalThis.extension = {
  async series(id) {
    await http.get("https://example.org/series/" + id);
    return { id, title: "Show", url: "https://example.org/sr", poster: "https://example.org/p.png", description: "About", genres: ["Drama"], sections: [
      { id: "s1", title: "Section 1", number: 1 }, { id: "s3", title: "Section 3", number: 3 }, { id: "s2", title: "Section 2", number: 2 } ] };
  },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "s1") return { items: [ep(1, 1), ep(1, 2)] };
    if (sectionId === "s3") return { items: [] };
    return cursor === "p2" ? { items: [ep(2, 3)] } : { items: [ep(2, 1), ep(2, 2)], nextCursor: "p2" };
  } };"""

// why: ten one-item pages, more than nextEntry reads, with a second section after them
private const val LONG_SECTION_BUNDLE = """
const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/e" + s + n,
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s" + s, section: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "s2") return { items: [ep(2, 1)] };
    const n = cursor ? Number(cursor) : 1;
    return n < 10 ? { items: [ep(1, n)], nextCursor: String(n + 1) } : { items: [ep(1, n)] };
  } };"""

private const val NO_SECTIONS_BUNDLE = """globalThis.extension = {
  async series(id) { return { id, title: "Empty", url: "https://example.org/x", sections: [] }; },
  async section() { throw new Error("no section expected"); } };"""

private const val FAILING_BUNDLE = """globalThis.extension = {
  async series(id) { throw new Error("gone"); },
  async section() { return { items: [] }; } };"""

class SeriesTest {
    private val keys = Keys()
    private val seriesCalls = AtomicInteger()

    private fun graph(bundle: String = SERIES_BUNDLE, clock: () -> Long = { 1_000_000L }): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher {
                seriesCalls.incrementAndGet()
                HttpResponse(it.url, 200, emptyMap(), "{}")
            },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
            clock = clock,
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, bundle, keys.sign(mb.encodeToByteArray(), bundle.encodeToByteArray())),
            )
        }
        return l
    }

    private val show = Series("sr", "Show", "https://example.org/sr", poster = "https://example.org/p.png", genres = listOf("Drama"), sections = listOf(Section("s1", "Section 1", 1), Section("s3", "Section 3", 3), Section("s2", "Section 2", 2)))
    private fun ref(section: String) = EntryRef("sr", "Show", section, section.drop(1).toInt())

    private suspend fun TestGraph.stored(): List<FeedItem> = db.feed().observeByCreator(SOURCE, "sr").first().sortedBy { it.title }

    @Test fun refreshOfAFollowedSeriesStoresItsLastSectionsEntries() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        val r = l.feed.refresh()
        assertTrue(r.failed.isEmpty(), "failed: ${r.failed}")
        // why: the last section in Series.sections order is s2 (s3 is listed before it), so its first page is stored
        assertEquals(listOf("S2E1", "S2E2"), l.stored().map { it.title })
        assertEquals(ref("s2").copy(number = 1.0), l.stored().first().entry)
        assertEquals("Show", l.stored().first().creatorName)
        assertNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun refreshKeepsTheSeriesTitlePosterAndGenresAndCachesTheSeries() = runBlocking<Unit> {
        val l = graph()
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Old title", avatar = "https://example.org/old.png", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        l.feed.refresh()
        val sub = l.db.subscriptions().get(SOURCE, "sr")!!
        assertEquals("Show", sub.name)
        assertEquals("https://example.org/p.png", sub.avatar)
        assertEquals("About", sub.description)
        assertEquals(listOf("Drama"), sub.tagList)
        val calls = seriesCalls.get()
        assertEquals(listOf("s1", "s3", "s2"), l.seriesRepository.info(SOURCE, "sr").series.sections.map { it.id })
        assertEquals(calls, seriesCalls.get(), "the series page reads what the refresh cached")
        l.scope.cancel()
    }

    @Test fun aSeriesWithoutSectionsYieldsNoItemsAndNoError() = runBlocking<Unit> {
        val l = graph(NO_SECTIONS_BUNDLE)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Empty", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        l.feed.refresh()
        assertTrue(l.stored().isEmpty())
        assertNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun aFailingSeriesSetsLastErrorLikeAChannel() = runBlocking<Unit> {
        val l = graph(FAILING_BUNDLE)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        val r = l.feed.refresh()
        assertEquals(1, r.failed.size)
        assertNotNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun followSeriesCreatesASeriesSubscriptionAndStoresEntries() = runBlocking<Unit> {
        val l = graph()
        val group = l.db.groups().insert(Group(name = "Anime", position = 0))
        l.seriesRepository.followSeries(SOURCE, show, setOf(group))
        val sub = l.db.subscriptions().get(SOURCE, "sr")!!
        assertEquals(SubscriptionKind.SERIES, sub.kind)
        assertEquals("Show", sub.name)
        assertEquals("https://example.org/p.png", sub.avatar)
        assertEquals(listOf("S2E1", "S2E2"), l.stored().map { it.title })
        assertEquals(1_000_000L, sub.lastRefreshMillis)
        assertNull(sub.lastError)
        assertEquals(listOf(GroupMember(group, SOURCE, "sr")), l.db.groups().listMembers())
        assertTrue(l.seriesRepository.info(SOURCE, "sr").followed)
        l.subscriptions.remove(SOURCE, "sr")
        assertTrue(l.stored().isEmpty())
        l.scope.cancel()
    }

    @Test fun seriesInfoIsCachedAndFallsBackOnAnError() = runBlocking<Unit> {
        val l = graph()
        val first = l.seriesRepository.info(SOURCE, "sr")
        assertEquals(listOf("s1", "s3", "s2"), first.series.sections.map { it.id })
        assertEquals(false, first.followed)
        assertNull(first.error)
        l.seriesRepository.info(SOURCE, "sr")
        assertEquals(1, seriesCalls.get(), "the second read comes from the cache")
        l.scope.cancel()

        val broken = graph(FAILING_BUNDLE)
        val info = broken.seriesRepository.info(SOURCE, "sr")
        assertNotNull(info.error)
        assertEquals("sr", info.series.id)
        assertTrue(info.series.sections.isEmpty())
        broken.scope.cancel()
    }

    @Test fun sectionEntriesPageAndCacheTheFirstPage() = runBlocking<Unit> {
        val l = graph()
        assertNull(l.seriesRepository.cachedSectionEntries(SOURCE, "sr", "s2"))
        val p1 = l.seriesRepository.sectionEntries(SOURCE, "sr", "s2")
        assertEquals(listOf("e21", "e22"), p1.items.map { it.id })
        assertEquals("p2", p1.nextCursor)
        assertEquals(listOf("e21", "e22"), l.seriesRepository.cachedSectionEntries(SOURCE, "sr", "s2")!!.items.map { it.id })
        assertEquals(listOf("e23"), l.seriesRepository.sectionEntries(SOURCE, "sr", "s2", "p2").items.map { it.id })
        assertEquals(listOf("e21", "e22"), l.seriesRepository.cachedSectionEntries(SOURCE, "sr", "s2")!!.items.map { it.id }, "a later page leaves the cached first page")
        l.scope.cancel()
    }

    @Test fun nextEntryGoesThroughTheSectionThenToTheNextOne() = runBlocking<Unit> {
        val l = graph()
        assertEquals("e12", l.seriesRepository.nextEntry(SOURCE, ref("s1"), "e11")!!.id)
        assertEquals("e22", l.seriesRepository.nextEntry(SOURCE, ref("s2"), "e21")!!.id)
        assertEquals("e23", l.seriesRepository.nextEntry(SOURCE, ref("s2"), "e22")!!.id, "across the page boundary")
        // why: s1 is last-but-two in sections order; s3 follows it but is empty, so the first entry of s2 plays
        assertEquals("e21", l.seriesRepository.nextEntry(SOURCE, ref("s1"), "e12")!!.id)
        assertNull(l.seriesRepository.nextEntry(SOURCE, ref("s2"), "e23"), "the very end")
        assertNull(l.seriesRepository.nextEntry(SOURCE, ref("s1"), "unknown"))
        assertNull(l.seriesRepository.nextEntry(SOURCE, EntryRef("sr", "Show"), "e11"), "no section to look in")
        l.scope.cancel()
    }

    @Test fun previousEntryGoesBackThroughTheSectionThenToTheSectionBefore() = runBlocking<Unit> {
        val l = graph()
        assertEquals("e11", l.seriesRepository.previousEntry(SOURCE, ref("s1"), "e12")!!.id)
        assertEquals("e22", l.seriesRepository.previousEntry(SOURCE, ref("s2"), "e23")!!.id, "across the page boundary")
        // why: s2 comes after the empty s3, which comes after s1, so the entry before e21 is the last of s1
        assertEquals("e12", l.seriesRepository.previousEntry(SOURCE, ref("s2"), "e21")!!.id)
        assertNull(l.seriesRepository.previousEntry(SOURCE, ref("s1"), "e11"), "the very start")
        assertNull(l.seriesRepository.previousEntry(SOURCE, ref("s1"), "unknown"))
        l.scope.cancel()
    }

    @Test fun nextEntryAtTheEndOfTheLastPageReadStaysInTheSection() = runBlocking<Unit> {
        val l = graph(LONG_SECTION_BUNDLE)
        assertEquals("e16", l.seriesRepository.nextEntry(SOURCE, ref("s1"), "e15")!!.id)
        l.scope.cancel()
    }

    @Test fun walkLoadsAPageAtATimeAndStopsWhereTheEntryIs() = runBlocking<Unit> {
        val l = graph()
        val first = SectionWalk(l.seriesRepository, SOURCE, ref("s2")).load()
        assertEquals(listOf("e21", "e22"), first.items.map { it.id })
        assertEquals("p2", first.cursor)
        assertEquals(listOf("e21", "e22"), SectionWalk(l.seriesRepository, SOURCE, ref("s2")).load("e21").items.map { it.id }, "the entry is on page one")
        val all = first.more()
        assertEquals(listOf("e21", "e22", "e23"), all.items.map { it.id })
        assertNull(all.cursor)
        assertEquals(all.items.map { it.id }, all.more().items.map { it.id }, "nothing left to page")
        l.scope.cancel()
    }

    @Test fun walkCrossesAPageBoundaryBothWays() = runBlocking<Unit> {
        val l = graph()
        val first = SectionWalk(l.seriesRepository, SOURCE, ref("s2")).load()
        assertEquals("e23", first.next("e22")!!.id)
        assertEquals("e22", first.more().previous("e23")!!.id)
        l.scope.cancel()
    }

    @Test fun walkHopsToTheNextAndPreviousSectionSkippingEmptyOnes() = runBlocking<Unit> {
        val l = graph()
        // why: sections order is s1, s3 (empty), s2
        val s1 = SectionWalk(l.seriesRepository, SOURCE, ref("s1")).load()
        val hopped = s1.next("e12")!!
        assertEquals("e21", hopped.id)
        assertEquals(EntryRef("sr", "Show", "s2", 2, 1.0), hopped.entry)
        assertEquals("e12", SectionWalk(l.seriesRepository, SOURCE, ref("s2")).load().previous("e21")!!.id)
        assertNull(s1.previous("e11"))
        l.scope.cancel()
    }

    @Test fun walkKnowsTheLastEntryOfTheSeries() = runBlocking<Unit> {
        val l = graph()
        val s2 = SectionWalk(l.seriesRepository, SOURCE, ref("s2")).load()
        assertFalse(s2.isLast("e22"), "not the last loaded")
        assertFalse(s2.isLast("e21"))
        val all = s2.more()
        assertTrue(all.isLast("e23"))
        assertNull(all.next("e23"))
        assertFalse(SectionWalk(l.seriesRepository, SOURCE, ref("s1")).load().isLast("e12"), "a later section follows")
        assertFalse(all.isLast("unknown"))
        l.scope.cancel()
    }

    @Test fun walkFillsTheEntryRefOnEveryItemOnce() = runBlocking<Unit> {
        val l = graph()
        val bare = Item("e21", ContentType.VIDEO, "S2E1", "https://example.org/e21")
        val own = bare.copy(id = "e22", entry = ref("s9"))
        val walk = SectionWalk(l.seriesRepository, SOURCE, ref("s2"), listOf(bare, own, bare))
        assertEquals(listOf("e21", "e22"), walk.items.map { it.id }, "repeats are dropped")
        assertEquals(ref("s2"), walk.items[0].entry)
        assertEquals(ref("s9"), walk.items[1].entry, "a source's own entry is kept")
        l.scope.cancel()
    }

    @Test fun walkReadsOnlyAFewPagesOfALongSection() = runBlocking<Unit> {
        val l = graph(LONG_SECTION_BUNDLE)
        assertEquals(5, SectionWalk(l.seriesRepository, SOURCE, ref("s1")).load("e19").items.size, "the page cap")
        assertNull(l.seriesRepository.nextEntry(SOURCE, ref("s1"), "e19"), "an entry past the cap is not found")
        assertEquals("e16", SectionWalk(l.seriesRepository, SOURCE, ref("s1")).load("e15").next("e15")!!.id, "the entry after the last page read comes from the page after it")
        l.scope.cancel()
    }

    @Test fun seriesProgressReadsHistoryOfTheEntries() = runBlocking<Unit> {
        val l = graph()
        val item = PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "https://example.org/e21", entry = ref("s2"))
        l.history.recordProgress(item, 30_000, 60_000, live = false)
        val progress = l.seriesRepository.progress(SOURCE, listOf("e21", "e22")).first()
        assertEquals(setOf("e21"), progress.keys)
        assertEquals(ref("s2"), progress.getValue("e21").entry)
        assertEquals(ref("s2"), l.history.entries().first().single().toPlayItem().entry)
        l.scope.cancel()
    }

    @Test fun continueFollowsTheLastWatchedEntryOfTheSeries() = runBlocking<Unit> {
        val now = AtomicInteger(1_000)
        val l = graph(clock = { now.incrementAndGet().toLong() })
        assertNull(l.seriesRepository.seriesContinue(SOURCE, "sr").first(), "nothing watched: the page plays the first entry")
        val e11 = PlayItem(SOURCE, "e11", ContentType.VIDEO, "S1E1", "u", entry = ref("s1").copy(number = 1.0))
        l.history.recordProgress(e11, 30_000, 60_000, live = false)
        assertEquals("e11" to true, l.seriesRepository.seriesContinue(SOURCE, "sr").first()!!.let { it.item.itemId to it.resume }, "unfinished: resume it")
        l.history.recordProgress(e11, 60_000, 60_000, live = false)
        assertEquals("e12", l.seriesRepository.seriesContinue(SOURCE, "sr").first()!!.item.itemId, "finished: the next one")
        val e22 = PlayItem(SOURCE, "e22", ContentType.VIDEO, "S2E2", "u", entry = ref("s2").copy(number = 2.0))
        l.history.recordProgress(e22, 60_000, 60_000, live = false)
        val next = l.seriesRepository.seriesContinue(SOURCE, "sr").first()!!
        assertEquals("e23", next.item.itemId, "past a page the screen never loaded")
        assertEquals("sr", next.item.entry?.seriesId)
        l.history.recordProgress(PlayItem(SOURCE, "other", ContentType.VIDEO, "X", "u", entry = EntryRef("zz", "Other")), 1_000, 60_000, live = false)
        assertEquals("e23", l.seriesRepository.seriesContinue(SOURCE, "sr").first()!!.item.itemId, "another series' history is ignored")
        l.scope.cancel()
    }

    @Test fun backupKeepsTheKindAndTheEntry() = runBlocking<Unit> {
        val from = graph()
        from.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", kind = SubscriptionKind.SERIES))
        from.db.subscriptions().upsert(Subscription(SOURCE, "ch", "Chan"))
        from.history.recordProgress(PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "u", entry = ref("s2")), 1_000, 60_000, live = false)
        val bytes = from.backup.export()

        val to = graph()
        to.backup.restore(bytes)
        assertEquals(SubscriptionKind.SERIES, to.db.subscriptions().get(SOURCE, "sr")!!.kind)
        assertEquals(SubscriptionKind.CHANNEL, to.db.subscriptions().get(SOURCE, "ch")!!.kind)
        assertEquals(ref("s2"), to.db.history().get(SOURCE, "e21")!!.entry)
        from.scope.cancel()
        to.scope.cancel()
    }

    @Test fun queuePlaylistsUpdatesAndDownloadsKeepTheEntry() = runBlocking<Unit> {
        val l = graph()
        val ep = PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "u", creatorName = "Channel", entry = ref("s2"))
        l.queueRepository.enqueue(ep)
        assertEquals(ref("s2"), l.queueRepository.queue().first().single().toPlayItem().entry)
        val list = l.playlistRepository.createPlaylist("Mix")
        l.playlistRepository.addToPlaylist(list, ep)
        assertEquals(ref("s2"), l.db.playlists().entries(list).single().toPlayItem().entry)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", kind = SubscriptionKind.SERIES))
        l.updates.record(listOf(FeedItem(SOURCE, "e21", "sr", "Show", ContentType.VIDEO, "S2E1", "u", entry = ref("s2"))), 1)
        assertEquals(ref("s2"), l.db.updates().list().single().toPlayItem().entry)
        l.db.downloads().upsert(ep.toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE, path = "/x.mp4"))
        assertEquals(ref("s2"), l.db.downloads().get(SOURCE, "e21")!!.toPlayItem().entry)

        val to = graph()
        to.backup.restore(l.backup.export())
        assertEquals(ref("s2"), to.db.playlists().list().first { it.name == "Mix" }.let { to.db.playlists().entries(it.id) }.single().entry)
        assertEquals(ref("s2"), to.db.downloads().get(SOURCE, "e21")?.entry)
        l.scope.cancel()
        to.scope.cancel()
    }

    @Test fun aSubscriptionWithoutKindReadsAsChannel() = runBlocking<Unit> {
        val old = """{"version":5,"createdAtMillis":1,"sections":["TITLES","HISTORY"],"tables":{"subscriptions":[{"source":"$SOURCE","creatorId":"c","name":"Old"}],
            "history":[{"source":"$SOURCE","itemId":"h","type":"VIDEO","title":"H","url":"u","lastWatchedAtMillis":1}]}}"""
        val bytes = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(old.encodeToByteArray()) } }.toByteArray()
        val l = graph()
        l.backup.restore(bytes)
        assertEquals(SubscriptionKind.CHANNEL, l.db.subscriptions().get(SOURCE, "c")!!.kind)
        assertNull(l.db.history().get(SOURCE, "h")!!.entry)
        l.scope.cancel()
    }

    // why: step 2 of #149 only joins members by hand; suggestions for series pairs come with step 3
    @Test fun channelSuggestionsSkipSeriesButAMediaLinkTakesBoth() = runBlocking<Unit> {
        val channel = Subscription("yt", "c1", "Alice")
        val series = Subscription("pt", "sr", "Alice", kind = SubscriptionKind.SERIES)
        val other = Subscription("pt", "c2", "Alice")
        assertEquals(emptyList(), nameCandidates(listOf(channel, series), MediaLinks.EMPTY, emptySet()))
        assertEquals(1, nameCandidates(listOf(channel, other), MediaLinks.EMPTY, emptySet()).size)

        val l = graph()
        l.db.subscriptions().insertIgnore(listOf(channel, series))
        val id = l.mediaLinkRepository.newMediaLink(channel.asMember(), series.asMember())
        assertEquals(listOf(channel.memberKey, series.memberKey), l.mediaLinkRepository.mediaLinks().first().byId(id)!!.keys)
        l.scope.cancel()
    }

    @Test
    fun sectionReadsCountFinishedAndStartedEntriesPerSectionFromHistory() = runBlocking {
        val l = graph()
        fun row(id: String, section: String?, finished: Boolean, series: String = "sr", number: Double = id[0] - 'a' + 1.0) = HistoryEntry(
            SOURCE,
            id,
            ContentType.COMIC,
            id,
            "https://example.org/$id",
            lastWatchedAtMillis = 1,
            finished = finished,
            entry = EntryRef(series, "Show", section, null, number),
        )
        listOf(row("a", "v1", true), row("b", "v1", true), row("c", "v2", true), row("d", "v2", false), row("e", null, true), row("f", "v1", true, series = "other"), row("g", "v1", true, number = 1.0))
            .forEach { l.db.history().upsert(it) }
        assertEquals(mapOf("v1" to SectionReads(2, false), "v2" to SectionReads(1, true)), l.seriesRepository.sectionReads(SOURCE, "sr").first())
    }
}
