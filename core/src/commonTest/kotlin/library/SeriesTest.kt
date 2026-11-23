package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EpisodeRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Season
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = "test.ext"

// why: series() asks the fake http so a test can count how often the source was really called; s1 has two episodes, s2 has three over two pages, s3 is empty
private const val SERIES_BUNDLE = """
const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/e" + s + n,
  episode: { seriesId: "sr", seriesTitle: "Show", seasonId: "s" + s, season: s, number: n } });
globalThis.extension = {
  async series(id) {
    await http.get("https://example.org/series/" + id);
    return { id, title: "Show", url: "https://example.org/sr", poster: "https://example.org/p.png", description: "About", genres: ["Drama"], seasons: [
      { id: "s1", title: "Season 1", number: 1 }, { id: "s3", title: "Season 3", number: 3 }, { id: "s2", title: "Season 2", number: 2 } ] };
  },
  async season(seriesId, seasonId, cursor) {
    if (seasonId === "s1") return { items: [ep(1, 1), ep(1, 2)] };
    if (seasonId === "s3") return { items: [] };
    return cursor === "p2" ? { items: [ep(2, 3)] } : { items: [ep(2, 1), ep(2, 2)], nextCursor: "p2" };
  } };"""

// why: ten one-item pages, more than nextEpisode reads, with a second season after them
private const val LONG_SEASON_BUNDLE = """
const ep = (s, n) => ({ id: "e" + s + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/e" + s + n,
  episode: { seriesId: "sr", seriesTitle: "Show", seasonId: "s" + s, season: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Show", url: "https://example.org/sr", seasons: [ { id: "s1", title: "Season 1", number: 1 }, { id: "s2", title: "Season 2", number: 2 } ] }; },
  async season(seriesId, seasonId, cursor) {
    if (seasonId === "s2") return { items: [ep(2, 1)] };
    const n = cursor ? Number(cursor) : 1;
    return n < 10 ? { items: [ep(1, n)], nextCursor: String(n + 1) } : { items: [ep(1, n)] };
  } };"""

private const val NO_SEASONS_BUNDLE = """globalThis.extension = {
  async series(id) { return { id, title: "Empty", url: "https://example.org/x", seasons: [] }; },
  async season() { throw new Error("no season expected"); } };"""

private const val FAILING_BUNDLE = """globalThis.extension = {
  async series(id) { throw new Error("gone"); },
  async season() { return { items: [] }; } };"""

class SeriesTest {
    private val keys = Keys()
    private val seriesCalls = AtomicInteger()

    private fun library(bundle: String = SERIES_BUNDLE, clock: () -> Long = { 1_000_000L }): Library {
        val l = Library(
            testDatabase(),
            extensionHttp = HttpFetcher { seriesCalls.incrementAndGet(); HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(Dispatchers.Unconfined),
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

    private val show = Series("sr", "Show", "https://example.org/sr", poster = "https://example.org/p.png", genres = listOf("Drama"), seasons = listOf(Season("s1", "Season 1", 1), Season("s3", "Season 3", 3), Season("s2", "Season 2", 2)))
    private fun ref(season: String) = EpisodeRef("sr", "Show", season, season.drop(1).toInt())

    private suspend fun Library.stored(): List<FeedItem> = db.feed().observeByCreator(SOURCE, "sr").first().sortedBy { it.title }

    @Test fun refreshOfAFollowedSeriesStoresItsLastSeasonsEpisodes() = runBlocking<Unit> {
        val l = library()
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        val r = l.refresh()
        assertTrue(r.failed.isEmpty(), "failed: ${r.failed}")
        // why: the last season in Series.seasons order is s2 (s3 is listed before it), so its first page is stored
        assertEquals(listOf("S2E1", "S2E2"), l.stored().map { it.title })
        assertEquals(ref("s2").copy(number = 1.0), l.stored().first().episode)
        assertEquals("Show", l.stored().first().creatorName)
        assertNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun refreshKeepsTheSeriesTitlePosterAndGenresAndCachesTheSeries() = runBlocking<Unit> {
        val l = library()
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Old title", avatar = "https://example.org/old.png", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        l.refresh()
        val sub = l.db.subscriptions().get(SOURCE, "sr")!!
        assertEquals("Show", sub.name)
        assertEquals("https://example.org/p.png", sub.avatar)
        assertEquals("About", sub.description)
        assertEquals(listOf("Drama"), sub.tagList)
        val calls = seriesCalls.get()
        assertEquals(listOf("s1", "s3", "s2"), l.seriesInfo(SOURCE, "sr").series.seasons.map { it.id })
        assertEquals(calls, seriesCalls.get(), "the series page reads what the refresh cached")
        l.scope.cancel()
    }

    @Test fun aSeriesWithoutSeasonsYieldsNoItemsAndNoError() = runBlocking<Unit> {
        val l = library(NO_SEASONS_BUNDLE)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Empty", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        l.refresh()
        assertTrue(l.stored().isEmpty())
        assertNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun aFailingSeriesSetsLastErrorLikeAChannel() = runBlocking<Unit> {
        val l = library(FAILING_BUNDLE)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", addedAtMillis = 1, kind = SubscriptionKind.SERIES))
        val r = l.refresh()
        assertEquals(1, r.failed.size)
        assertNotNull(l.db.subscriptions().get(SOURCE, "sr")!!.lastError)
        l.scope.cancel()
    }

    @Test fun followSeriesCreatesASeriesSubscriptionAndStoresEpisodes() = runBlocking<Unit> {
        val l = library()
        val group = l.db.groups().insert(Group(name = "Anime", position = 0))
        l.followSeries(SOURCE, show, setOf(group))
        val sub = l.db.subscriptions().get(SOURCE, "sr")!!
        assertEquals(SubscriptionKind.SERIES, sub.kind)
        assertEquals("Show", sub.name)
        assertEquals("https://example.org/p.png", sub.avatar)
        assertEquals(listOf("S2E1", "S2E2"), l.stored().map { it.title })
        assertEquals(1_000_000L, sub.lastRefreshMillis)
        assertNull(sub.lastError)
        assertEquals(listOf(GroupMember(group, SOURCE, "sr")), l.db.groups().listMembers())
        assertTrue(l.seriesInfo(SOURCE, "sr").followed)
        l.subscriptions.remove(SOURCE, "sr")
        assertTrue(l.stored().isEmpty())
        l.scope.cancel()
    }

    @Test fun seriesInfoIsCachedAndFallsBackOnAnError() = runBlocking<Unit> {
        val l = library()
        val first = l.seriesInfo(SOURCE, "sr")
        assertEquals(listOf("s1", "s3", "s2"), first.series.seasons.map { it.id })
        assertEquals(false, first.followed)
        assertNull(first.error)
        l.seriesInfo(SOURCE, "sr")
        assertEquals(1, seriesCalls.get(), "the second read comes from the cache")
        l.scope.cancel()

        val broken = library(FAILING_BUNDLE)
        val info = broken.seriesInfo(SOURCE, "sr")
        assertNotNull(info.error)
        assertEquals("sr", info.series.id)
        assertTrue(info.series.seasons.isEmpty())
        broken.scope.cancel()
    }

    @Test fun seasonEpisodesPageAndCacheTheFirstPage() = runBlocking<Unit> {
        val l = library()
        assertNull(l.cachedSeasonEpisodes(SOURCE, "sr", "s2"))
        val p1 = l.seasonEpisodes(SOURCE, "sr", "s2")
        assertEquals(listOf("e21", "e22"), p1.items.map { it.id })
        assertEquals("p2", p1.nextCursor)
        assertEquals(listOf("e21", "e22"), l.cachedSeasonEpisodes(SOURCE, "sr", "s2")!!.items.map { it.id })
        assertEquals(listOf("e23"), l.seasonEpisodes(SOURCE, "sr", "s2", "p2").items.map { it.id })
        assertEquals(listOf("e21", "e22"), l.cachedSeasonEpisodes(SOURCE, "sr", "s2")!!.items.map { it.id }, "a later page leaves the cached first page")
        l.scope.cancel()
    }

    @Test fun nextEpisodeGoesThroughTheSeasonThenToTheNextOne() = runBlocking<Unit> {
        val l = library()
        assertEquals("e12", l.nextEpisode(SOURCE, ref("s1"), "e11")!!.id)
        assertEquals("e22", l.nextEpisode(SOURCE, ref("s2"), "e21")!!.id)
        assertEquals("e23", l.nextEpisode(SOURCE, ref("s2"), "e22")!!.id, "across the page boundary")
        // why: s1 is last-but-two in seasons order; s3 follows it but is empty, so the first episode of s2 plays
        assertEquals("e21", l.nextEpisode(SOURCE, ref("s1"), "e12")!!.id)
        assertNull(l.nextEpisode(SOURCE, ref("s2"), "e23"), "the very end")
        assertNull(l.nextEpisode(SOURCE, ref("s1"), "unknown"))
        assertNull(l.nextEpisode(SOURCE, EpisodeRef("sr", "Show"), "e11"), "no season to look in")
        l.scope.cancel()
    }

    @Test fun nextEpisodeAtTheEndOfTheLastPageReadStaysInTheSeason() = runBlocking<Unit> {
        val l = library(LONG_SEASON_BUNDLE)
        assertEquals("e16", l.nextEpisode(SOURCE, ref("s1"), "e15")!!.id)
        l.scope.cancel()
    }

    @Test fun seriesProgressReadsHistoryOfTheEpisodes() = runBlocking<Unit> {
        val l = library()
        val item = PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "https://example.org/e21", episode = ref("s2"))
        l.recordProgress(item, 30_000, 60_000, live = false)
        val progress = l.seriesProgress(SOURCE, listOf("e21", "e22")).first()
        assertEquals(setOf("e21"), progress.keys)
        assertEquals(ref("s2"), progress.getValue("e21").episode)
        assertEquals(ref("s2"), l.history().first().single().toPlayItem().episode)
        l.scope.cancel()
    }

    @Test fun continueFollowsTheLastWatchedEpisodeOfTheSeries() = runBlocking<Unit> {
        val now = AtomicInteger(1_000)
        val l = library(clock = { now.incrementAndGet().toLong() })
        assertNull(l.seriesContinue(SOURCE, "sr").first(), "nothing watched: the page plays the first episode")
        val e11 = PlayItem(SOURCE, "e11", ContentType.VIDEO, "S1E1", "u", episode = ref("s1").copy(number = 1.0))
        l.recordProgress(e11, 30_000, 60_000, live = false)
        assertEquals("e11" to true, l.seriesContinue(SOURCE, "sr").first()!!.let { it.item.itemId to it.resume }, "unfinished: resume it")
        l.recordProgress(e11, 60_000, 60_000, live = false)
        assertEquals("e12", l.seriesContinue(SOURCE, "sr").first()!!.item.itemId, "finished: the next one")
        val e22 = PlayItem(SOURCE, "e22", ContentType.VIDEO, "S2E2", "u", episode = ref("s2").copy(number = 2.0))
        l.recordProgress(e22, 60_000, 60_000, live = false)
        val next = l.seriesContinue(SOURCE, "sr").first()!!
        assertEquals("e23", next.item.itemId, "past a page the screen never loaded")
        assertEquals("sr", next.item.episode?.seriesId)
        l.recordProgress(PlayItem(SOURCE, "other", ContentType.VIDEO, "X", "u", episode = EpisodeRef("zz", "Other")), 1_000, 60_000, live = false)
        assertEquals("e23", l.seriesContinue(SOURCE, "sr").first()!!.item.itemId, "another series' history is ignored")
        l.scope.cancel()
    }

    @Test fun backupKeepsTheKindAndTheEpisode() = runBlocking<Unit> {
        val from = library()
        from.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", kind = SubscriptionKind.SERIES))
        from.db.subscriptions().upsert(Subscription(SOURCE, "ch", "Chan"))
        from.recordProgress(PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "u", episode = ref("s2")), 1_000, 60_000, live = false)
        val bytes = from.exportBackup()

        val to = library()
        to.restoreBackup(bytes)
        assertEquals(SubscriptionKind.SERIES, to.db.subscriptions().get(SOURCE, "sr")!!.kind)
        assertEquals(SubscriptionKind.CHANNEL, to.db.subscriptions().get(SOURCE, "ch")!!.kind)
        assertEquals(ref("s2"), to.db.history().get(SOURCE, "e21")!!.episode)
        from.scope.cancel()
        to.scope.cancel()
    }

    @Test fun queuePlaylistsUpdatesAndDownloadsKeepTheEpisode() = runBlocking<Unit> {
        val l = library()
        val ep = PlayItem(SOURCE, "e21", ContentType.VIDEO, "S2E1", "u", creatorName = "Channel", episode = ref("s2"))
        l.enqueue(ep)
        assertEquals(ref("s2"), l.queue().first().single().toPlayItem().episode)
        val list = l.createPlaylist("Mix")
        l.addToPlaylist(list, ep)
        assertEquals(ref("s2"), l.db.playlists().entries(list).single().toPlayItem().episode)
        l.db.subscriptions().upsert(Subscription(SOURCE, "sr", "Show", kind = SubscriptionKind.SERIES))
        l.recordUpdates(listOf(FeedItem(SOURCE, "e21", "sr", "Show", ContentType.VIDEO, "S2E1", "u", episode = ref("s2"))), 1)
        assertEquals(ref("s2"), l.db.updates().list().single().toPlayItem().episode)
        l.db.downloads().upsert(ep.toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.DONE, path = "/x.mp4"))
        assertEquals(ref("s2"), l.db.downloads().get(SOURCE, "e21")!!.toPlayItem().episode)

        val to = library()
        to.restoreBackup(l.exportBackup())
        assertEquals(ref("s2"), to.db.playlists().list().first { it.name == "Mix" }.let { to.db.playlists().entries(it.id) }.single().episode)
        assertEquals(ref("s2"), to.db.downloads().get(SOURCE, "e21")?.episode)
        l.scope.cancel()
        to.scope.cancel()
    }

    @Test fun anOlderBackupWithoutKindReadsAsChannel() = runBlocking<Unit> {
        val old = """{"version":1,"createdAtMillis":1,"subscriptions":[{"source":"$SOURCE","creatorId":"c","name":"Old"}],"groups":[],"repos":[],"grants":[],"settings":{},
            "history":[{"source":"$SOURCE","itemId":"h","type":"VIDEO","title":"H","url":"u","lastWatchedAtMillis":1}]}"""
        val bytes = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(old.encodeToByteArray()) } }.toByteArray()
        val l = library()
        l.restoreBackup(bytes)
        assertEquals(SubscriptionKind.CHANNEL, l.db.subscriptions().get(SOURCE, "c")!!.kind)
        assertNull(l.db.history().get(SOURCE, "h")!!.episode)
        l.scope.cancel()
    }

    @Test fun matchingAndLinkingSkipSeries() = runBlocking<Unit> {
        val channel = Subscription("yt", "c1", "Alice")
        val series = Subscription("pt", "sr", "Alice", kind = SubscriptionKind.SERIES)
        val other = Subscription("pt", "c2", "Alice")
        assertEquals(emptyList(), nameCandidates(listOf(channel, series), CreatorLinks.EMPTY, emptySet()))
        assertEquals(1, nameCandidates(listOf(channel, other), CreatorLinks.EMPTY, emptySet()).size)
        assertEquals(listOf(other.key), linkCandidates(channel.key, listOf(channel, series, other), CreatorLinks.EMPTY).map { it.key })

        val l = library()
        l.db.subscriptions().insertIgnore(listOf(channel, series))
        val failure = runCatching { l.linkCreators(channel.key, series.key) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException, "linking a series is refused: $failure")
        l.scope.cancel()
    }
}
