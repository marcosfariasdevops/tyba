package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistorySummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ProviderUsage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoredTranslationsTest {
    private val video = TranslationHistory("video", "x", "1", "item", "title", "Tide", "Tide", "en", "pt", 100, "Home", "m1", null, null, "Maré", "p1", workType = ContentType.VIDEO)
    private val show = video.copy(id = "show", workId = "2", workKind = "series", titleReference = "Lamp", sourceText = "Lamp", result = "Lâmpada", createdAtMillis = 200)
    private val comic = show.copy(
        id = "comic", field = "description", titleReference = "Eleven ships", sourceText = "About the tide", result = "Sobre a maré", workType = ContentType.COMIC, createdAtMillis = 300,
        provider = "Router", providerId = "p2", model = "m2", credentialAlias = "Reading", credentialVersion = "2",
    )
    private val old = comic.copy(id = "old", workType = null, createdAtMillis = 50, provider = "OpenRouter")

    private suspend fun graph(): TestGraph = testGraph().also { graph -> listOf(video, show, comic, old).forEach { graph.db.translationHistory().record(it, it.id) } }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun eachFilterNarrowsTheListAndItsCount() = runTest {
        val graph = graph()
        val histories = graph.get<TranslationHistories>()
        val found = mapOf(
            TranslationFilter() to "comic show video old",
            TranslationFilter(text = " tide ") to "video",
            TranslationFilter(text = "lâmpada") to "show",
            TranslationFilter(providerId = "p1") to "show video",
            TranslationFilter(model = "m2") to "comic old",
            TranslationFilter(key = KeyFilter.Named("Reading")) to "comic old",
            TranslationFilter(key = KeyFilter.None) to "show video",
            TranslationFilter(field = TranslatedField.TITLE) to "show video",
            TranslationFilter(work = WorkGroup.VIDEOS) to "video",
            TranslationFilter(work = WorkGroup.SERIES) to "show",
            TranslationFilter(work = WorkGroup.COMICS) to "comic",
            TranslationFilter(work = WorkGroup.MUSIC) to "",
            TranslationFilter(afterMillis = 100, beforeMillis = 200) to "show video",
        )
        for ((filter, ids) in found) {
            val page = histories.page(filter, limit = 10).first()
            assertEquals(ids, page.entries.joinToString(" ") { it.id }, filter.toString())
            assertEquals(page.entries.size, page.matching)
            assertEquals(page.matching, histories.count(filter).first())
            assertEquals(4, page.total)
        }
        val first = histories.page(order = HistoryOrder.OLDEST, limit = 2).first()
        assertEquals(listOf("old", "video"), first.entries.map { it.id })
        assertEquals(4, first.matching)
        assertEquals(true, first.hasMore)
        graph.end()
    }

    // an episode and a chapter are items of their own, and only a video or live is told apart from its series
    @Test fun anEpisodeCountsAsASeriesAndNotAsAVideo() = runTest {
        val graph = testGraph()
        val episode = video.copy(id = "episode", entry = EntryRef("s", "Lamp", section = 1, number = 2.0), creatorId = "c", creatorName = "Channel")
        val chapter = episode.copy(id = "chapter", workType = ContentType.COMIC, createdAtMillis = 50)
        listOf(episode, chapter).forEach { graph.db.translationHistory().record(it, it.id) }
        val fake = FakeTranslationHistories(listOf(episode, chapter))
        for (histories in listOf(graph.get<TranslationHistories>(), fake)) {
            assertEquals(listOf(episode, chapter), histories.page(limit = 10).first().entries)
            assertEquals(setOf(WorkGroup.SERIES, WorkGroup.COMICS), histories.facets().first().works)
            assertEquals(0, histories.count(TranslationFilter(work = WorkGroup.VIDEOS)).first())
            assertEquals(listOf(episode), histories.page(TranslationFilter(work = WorkGroup.SERIES), limit = 10).first().entries)
            assertEquals(listOf(chapter), histories.page(TranslationFilter(work = WorkGroup.COMICS), limit = 10).first().entries)
        }
        graph.end()
    }

    @Test fun theSearchIgnoresTheCaseOfAnyLetter() = runTest {
        val graph = testGraph()
        val school = video.copy(id = "school", titleReference = "École [1]?", sourceText = "Ночной дозор", result = "Vigília *")
        graph.db.translationHistory().record(school, school.id)
        val found = mapOf("école" to 1, "ÉCOLE [1]?" to 1, "ночной Д" to 1, "ДОЗОР" to 1, "VIGÍLIA *" to 1, "ecole" to 0, "дозор ночной" to 0, "[2]" to 0, "éc?le" to 0, "vig*" to 0)
        for (histories in listOf(graph.get<TranslationHistories>(), FakeTranslationHistories(listOf(school)))) {
            for ((text, count) in found) assertEquals(count, histories.count(TranslationFilter(text = text)).first(), text)
        }
        graph.end()
    }

    @Test fun theFacetsAndTheSummarySayWhatThereIs() = runTest {
        val graph = graph()
        val histories = graph.get<TranslationHistories>()
        val facets = histories.facets().first()
        // a provider goes by the last name it had
        assertEquals(listOf(HistoryProvider("p1", "Home"), HistoryProvider("p2", "Router")), facets.providers)
        assertEquals(listOf("m1", "m2"), facets.models)
        assertEquals(listOf("Reading"), facets.keys)
        assertEquals(true, facets.keyless)
        assertEquals(setOf(WorkGroup.VIDEOS, WorkGroup.SERIES, WorkGroup.COMICS), facets.works)
        // "Maré" takes five bytes
        graph.db.translationHistory().clearCache()
        assertEquals(HistorySummary(4, 300, 0), histories.summary().first())
        graph.db.translationHistory().putCache(TranslationCache("tide", "video"))
        assertEquals(HistorySummary(4, 300, 9), histories.summary().first())
        graph.end()
    }

    @Test fun clearingTheSavedTextKeepsTheHistoryAndDeletingDoesNot() = runTest {
        val graph = graph()
        val histories = graph.get<TranslationHistories>()
        val dao = graph.db.translationHistory()
        histories.delete("video")
        assertNull(histories.entry("video").first())
        assertNull(dao.cached("video"))
        histories.clearSavedText()
        assertNull(dao.cached("show"))
        assertEquals(show, histories.entry("show").first())
        histories.clear()
        assertEquals(HistoryPage(emptyList(), 0, 0), histories.page(limit = 10).first())
        assertEquals(HistoryFacets(), histories.facets().first())
        assertEquals(HistorySummary(), histories.summary().first())
        graph.end()
    }

    @Test fun usageAddsUpTheLastDaysByProviderAndModel() = runTest {
        fun noon(month: Int, day: Int) = LocalDateTime(2026, month, day, 12, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        var now = noon(5, 18)
        val graph = testGraph(clock = { now })
        val dao = graph.db.translationUsage()
        dao.count("2026-04-18", "p1", "Home", "m1")
        dao.count("2026-04-19", "p1", "Home", "m1")
        repeat(2) { dao.count("2026-05-18", "p1", "Home server", "m1") }
        dao.count("2026-05-18", "p1", "Home server", "m2")
        val usage = graph.get<TranslationUsage>()
        assertEquals(listOf(ProviderUsage("p1", "Home server", "m1", 3), ProviderUsage("p1", "Home server", "m2", 1)), usage.lastDays().first())
        assertEquals(listOf(2, 1), usage.lastDays(1).first().map { it.requests })
        // the days are counted from when they are read
        val month = usage.lastDays()
        now = noon(7, 1)
        assertEquals(emptyList(), month.first())
        now = noon(5, 18)
        dao.deleteBefore("2026-05-18")
        assertEquals(listOf(2, 1), usage.lastDays().first().map { it.requests })
        graph.prefs.set(AiDailyLimitPref, "1")
        assertEquals(0, usage.today.first())
        graph.prefs.reserveTranslation()
        assertEquals(1, usage.today.first { it > 0 })
        graph.end()
    }
}
