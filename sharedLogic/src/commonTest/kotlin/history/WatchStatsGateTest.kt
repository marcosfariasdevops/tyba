package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchStatsGateTest {
    private fun item(id: String, creator: String, rating: ContentRating, source: String = "rss") = PlayItem(source, id, ContentType.VIDEO, "T$id", "http://$id", creator, creator, contentRating = rating)

    private suspend fun TestGraph.watched(item: PlayItem, millis: Long) {
        history.recordProgress(item, 1_000, 100_000, live = false)
        history.recordWatch(item, millis, millis)
    }

    private suspend fun graph(sfw: Boolean, style: SfwStyle): TestGraph = testGraph().also {
        it.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        it.prefs.set(SfwModePref, sfw)
        it.prefs.set(SfwStylePref, style)
        it.watched(item("a", "adult", ContentRating.EROTICA), 40_000)
        it.watched(item("b", "safe", ContentRating.SAFE), 20_000)
    }

    private suspend fun TestGraph.stats() = history.watchStats(StatsPeriod.ALL).first()

    @Test fun hiddenSessionsAreOutOfEveryCount() = runTest {
        val s = graph(sfw = true, style = SfwStyle.HIDE).stats()
        assertEquals(20_000, s.watchedMillis)
        assertEquals(1, s.items)
        assertEquals(listOf("safe"), s.channels.map { it.creatorId })
        assertEquals(listOf(20_000L), s.days.map { it.second })
    }

    @Test fun blurredSessionsCountAndMarkTheirChannel() = runTest {
        val s = graph(sfw = true, style = SfwStyle.BLUR).stats()
        assertEquals(60_000, s.watchedMillis)
        assertEquals(listOf("adult" to true, "safe" to false), s.channels.map { it.creatorId to it.blurred })
    }

    @Test fun withSfwModeOffNothingIsLeftOutOrMarked() = runTest {
        val s = graph(sfw = false, style = SfwStyle.HIDE).stats()
        assertEquals(60_000, s.watchedMillis)
        assertEquals(listOf("adult" to false, "safe" to false), s.channels.map { it.creatorId to it.blurred })
    }

    @Test fun aSessionWithoutAHistoryRowCountsAsItsSourcesDefault() = runTest {
        val graph = testGraph()
        // why: nobody rates what is in a torrent, so its default is Suggestive, above this limit; "rss" counts as Safe
        graph.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        graph.history.recordWatch(item("t", "torrent", ContentRating.SAFE, TORRENT_SOURCE), 0, 40_000)
        graph.history.recordWatch(item("r", "feed", ContentRating.SAFE), 0, 20_000)
        assertEquals(listOf("feed"), graph.stats().channels.map { it.creatorId })
    }
}
