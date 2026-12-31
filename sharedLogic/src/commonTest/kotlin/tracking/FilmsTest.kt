package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: a film, a video of no series, is a work of one entry that the user adds, and its age rating is kept beside its row. */
class FilmsTest {
    private val day = 86_400_000L

    private var now = 100 * day

    private fun graph() = testGraph(clock = { now })

    private fun dateOf(millis: Long) = localDateOf(millis, systemTimeZone()).toString()

    private val film = PlayItem("x", "v1", ContentType.VIDEO, "Harbor lights", "https://x.test/v1", creatorId = "c", creatorName = "Dockside", thumbnail = "https://x.test/v1.jpg")

    private val key = SubKey("x", filmId("v1"))

    private suspend fun TestGraph.row() = db.tracked().get(key.source, key.creatorId)

    private suspend fun TestGraph.watch(fraction: Double, item: PlayItem = film) = history.recordProgress(item, (6_000_000 * fraction).toLong(), 6_000_000, live = false)

    /** What the collection knows of the film, once it does. */
    private suspend fun TestGraph.facts() = tracking.savedWorks().first { key in it.films }.films[key]

    private suspend fun TestGraph.kept() = prefs.prefValue(filmFactsPref("x", "v1"))

    @Test fun onlyAVideoOfNoSeriesIsAFilm() {
        assertTrue(film.isFilm)
        assertTrue(film.copy(kind = ItemKind.WORK).isFilm)
        assertFalse(film.copy(entry = EntryRef("s", "Show")).isFilm)
        assertFalse(film.copy(type = ContentType.LIVE).isFilm)
        assertFalse(film.copy(type = ContentType.MUSIC).isFilm)
        assertFalse(film.copy(kind = ItemKind.SERIES).isFilm)
        assertFalse(film.copy(source = TORRENT_SOURCE).isFilm)
    }

    @Test fun aSavedFilmIsAWorkOfOneEntryInAFamilyOfItsOwn() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        val row = assertNotNull(g.row())
        assertTrue(row.isFilm)
        assertEquals("v1", row.filmItemId)
        assertEquals(FeedKind.FILMS, row.family)
        assertEquals(listOf("Harbor lights", film.url, film.thumbnail), listOf(row.title, row.url, row.poster))
        assertEquals(TrackStatus.PLANNED, row.status)
        assertEquals(1, row.total)
        assertEquals(false, row.ongoing)
    }

    @Test fun aNewRowOfAFilmHasWhatHistoryKnowsAndIsNotStored() = runBlocking {
        val g = graph()
        g.watch(0.5)
        val row = g.tracking.newFilm(film)
        assertEquals(TrackStatus.CURRENT, row.status)
        assertEquals(key, SubKey(row.source, row.seriesId))
        assertNull(g.row())
        g.tracking.saveFilm(film)
        g.tracking.save(row.copy(score = 80))
        assertEquals(80, g.row()?.score)
        assertEquals("c", g.kept()?.creatorId)
    }

    @Test fun aStricterRatingLearntLaterIsKeptOnlyWithASavedFilm() = runBlocking {
        val g = graph()
        val adult = film.copy(contentRating = ContentRating.EROTICA)
        g.tracking.rateFilm(adult)
        assertNull(g.row())
        assertNull(g.kept())
        g.tracking.saveFilm(film)
        g.tracking.rateFilm(adult)
        assertEquals(ContentRating.EROTICA, g.kept()?.rating)
        g.tracking.rateFilm(film.copy(contentRating = ContentRating.SAFE))
        assertEquals(ContentRating.EROTICA, g.kept()?.rating)
    }

    @Test fun aSeriesIsNoFilmWhateverItsSourceCallsIt() {
        val series = TrackedWork("x", "film:v1", ContentType.VIDEO, "Show", addedAtMillis = 1, updatedAtMillis = 1)
        assertFalse(series.isFilm)
        assertNull(series.filmItemId)
        assertEquals(FeedKind.SERIES, series.family)
    }

    @Test fun whatIsNoFilmIsNotSavedAsOne() = runBlocking {
        val g = graph()
        assertFailsWith<IllegalArgumentException> { g.tracking.saveFilm(film.copy(entry = EntryRef("s", "Show"))) }
        assertTrue(g.db.tracked().list().isEmpty())
    }

    @Test fun aVideoWatchedToItsEndIsNotSavedByItself() = runBlocking {
        val g = graph()
        g.watch(1.0)
        g.history.markWatched(film.copy(itemId = "v2"))
        assertTrue(g.db.tracked().list().isEmpty())
    }

    @Test fun finishingASavedFilmCompletesItOnThatDay() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        now += day
        g.watch(1.0)
        val row = assertNotNull(g.row())
        assertEquals(TrackStatus.COMPLETED, row.status)
        assertEquals(1, row.progress)
        assertEquals(dateOf(now), row.finishedOn)
        now += day
        g.watch(1.0)
        assertEquals(dateOf(now - day), g.row()?.finishedOn, "a tick after the end is no second finish")
    }

    @Test fun markingAFilmWatchedCompletesItAndUnwatchedLeavesItsStatus() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.history.markWatched(film)
        assertEquals(TrackStatus.COMPLETED to dateOf(now), g.row()?.let { it.status to it.finishedOn })
        g.history.markUnwatched("x", "v1")
        assertEquals(TrackStatus.COMPLETED to 0, g.row()?.let { it.status to it.progress })
    }

    @Test fun watchingAgainToTheEndCountsOnceMore() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.watch(1.0)
        g.tracking.setStatus(key.source, key.creatorId, TrackStatus.REPEATING)
        now += day
        g.watch(0.3)
        assertEquals(TrackStatus.REPEATING, g.row()?.status)
        g.watch(1.0)
        assertEquals(Triple(TrackStatus.COMPLETED, 1, dateOf(now)), g.row()?.let { Triple(it.status, it.repeats, it.finishedOn) })
    }

    @Test fun aPlannedFilmLeftHalfwayIsInProgressAndContinues() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.watch(0.0005)
        assertEquals(TrackStatus.PLANNED, g.row()?.status, "opened and closed at once")
        g.watch(0.4)
        assertEquals(TrackStatus.CURRENT to dateOf(now), g.row()?.let { it.status to it.startedOn })
        val saved = g.tracking.savedWorks().first { it.continuing.isNotEmpty() }
        assertEquals(listOf("v1" to key.creatorId), saved.continuing.map { it.last.itemId to it.work?.seriesId })
        assertEquals("v1", saved.reading[key]?.itemId)
        g.watch(1.0)
        assertTrue(g.tracking.savedWorks().first { it.works.single().status == TrackStatus.COMPLETED }.continuing.isEmpty())
    }

    @Test fun aFilmSetAsideStaysThereWhileItIsWatched() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.tracking.setStatus(key.source, key.creatorId, TrackStatus.DROPPED)
        g.watch(0.4)
        assertEquals(TrackStatus.DROPPED, g.row()?.status)
    }

    @Test fun aFilmSavedAfterItWasWatchedTakesItsPlaceFromHistory() = runBlocking {
        val g = graph()
        val seen = now
        g.watch(1.0)
        g.watch(0.4, film.copy(itemId = "v2"))
        now += 9 * day
        g.tracking.saveFilm(film)
        g.tracking.saveFilm(film.copy(itemId = "v2"))
        assertEquals(Triple(TrackStatus.COMPLETED, 1, dateOf(seen)), g.row()?.let { Triple(it.status, it.progress, it.finishedOn) })
        assertEquals(TrackStatus.CURRENT to dateOf(seen), g.db.tracked().get("x", filmId("v2"))?.let { it.status to it.startedOn })
    }

    @Test fun savingAFilmAgainKeepsWhatTheUserSetOnIt() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.tracking.save(assertNotNull(g.row()).copy(score = 80, status = TrackStatus.PAUSED).withTags(listOf("Cozy")))
        val row = g.row()
        g.tracking.saveFilm(film)
        assertEquals(row, g.row())
    }

    @Test fun theRatingOfAFilmNeverWatchedIsKept() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film.copy(contentRating = ContentRating.EROTICA))
        assertEquals(FilmFacts(ContentRating.EROTICA, "c", "Dockside"), g.facts())
    }

    @Test fun theRatingOfAFilmOutlivesItsHistory() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        g.watch(1.0, film.copy(contentRating = ContentRating.PORNOGRAPHIC))
        g.history.clear()
        assertEquals(ContentRating.PORNOGRAPHIC, g.kept()?.rating)
    }

    // why: the surface a film is saved from may give no rating or a lower one than it was watched with
    @Test fun savingAFilmKeepsTheRatingItWasWatchedWith() = runBlocking {
        for (saved in listOf(null, ContentRating.SAFE)) {
            val g = graph()
            g.watch(1.0, film.copy(contentRating = ContentRating.EROTICA))
            g.tracking.saveFilm(film.copy(creatorId = null, creatorName = null, contentRating = saved))
            assertEquals(FilmFacts(ContentRating.EROTICA, "c", "Dockside"), g.kept())
            g.history.clear()
            assertEquals(ContentRating.EROTICA, g.facts()?.rating)
        }
    }

    @Test fun aLowerRatingNeverReplacesAStricterOne() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film.copy(contentRating = ContentRating.EROTICA))
        g.tracking.saveFilm(film.copy(contentRating = ContentRating.SAFE))
        g.watch(1.0, film.copy(contentRating = ContentRating.SAFE))
        g.watch(1.0)
        assertEquals(ContentRating.EROTICA, g.kept()?.rating)
    }

    @Test fun aRowWithoutItsFactsIsUnknownUntilHistoryHasTheFilm() = runBlocking {
        val g = graph()
        g.db.tracked().upsert(TrackedWork("x", key.creatorId, ContentType.VIDEO, "Harbor lights", total = 1, addedAtMillis = 1, updatedAtMillis = 1))
        assertTrue(g.tracking.savedWorks().first { it.works.isNotEmpty() }.films.isEmpty(), "a peer's row can come before its rating, and must not read as unrated")
        g.db.history().upsert(HistoryEntry("x", "v1", ContentType.VIDEO, "Harbor lights", "u", creatorId = "c", lastWatchedAtMillis = 1, contentRating = ContentRating.EROTICA))
        assertEquals(ContentRating.EROTICA to "c", g.facts()?.let { it.rating to it.creatorId })
    }

    @Test fun aRatingThisVersionCannotReadIsTheStrictest() {
        val pref = filmFactsPref("x", "v1")
        assertEquals(PrefScope.SYNCED, pref.scope)
        assertEquals(ContentRating.PORNOGRAPHIC, pref.decode("""{"rating":"NOT_YET_KNOWN"}""")?.rating)
        assertEquals(ContentRating.PORNOGRAPHIC, pref.decode("not json")?.rating)
        assertNull(assertNotNull(pref.decode("{}")).rating)
        val facts = FilmFacts(ContentRating.SUGGESTIVE, "c", "Dockside")
        assertEquals(facts, pref.decode(pref.encode(facts)))
    }

    @Test fun takingAFilmOutOfTheLibraryLeavesNothingOfItButItsHistory() = runBlocking<Unit> {
        val g = graph()
        g.tracking.saveFilm(film)
        g.watch(1.0)
        g.tracking.untrack(key.source, key.creatorId)
        assertNull(g.row())
        assertNull(g.prefs.prefValue(filmFactsPref("x", "v1")))
        assertNotNull(g.db.history().get("x", "v1"))
    }

    @Test fun aFilmPlaysAlsoAfterItsHistoryIsGone() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film.copy(contentRating = ContentRating.SUGGESTIVE))
        val item = assertNotNull(g.tracking.filmItem(assertNotNull(g.row())))
        assertEquals(listOf("x", "v1", film.title, film.url, "c", "Dockside", film.thumbnail), listOf(item.source, item.itemId, item.title, item.url, item.creatorId, item.creatorName, item.thumbnail))
        assertEquals(ContentRating.SUGGESTIVE, item.contentRating)
        assertTrue(item.origin.storedRow)
        assertNull(g.tracking.filmItem(TrackedWork("x", "s", ContentType.VIDEO, "Show", addedAtMillis = 1, updatedAtMillis = 1)))
    }

    // why: from a blurred card it goes to the player, whose bar and history go by the item's own rating
    @Test fun aFilmNothingIsKnownOfPlaysAsAnAdultOne() = runBlocking {
        val g = graph()
        val row = TrackedWork("x", key.creatorId, ContentType.VIDEO, "Harbor lights", total = 1, addedAtMillis = 1, updatedAtMillis = 1)
        g.db.tracked().upsert(row)
        assertEquals(ContentRating.PORNOGRAPHIC, g.tracking.filmItem(row)?.contentRating)
        g.tracking.saveFilm(film)
        assertNull(assertNotNull(g.tracking.filmItem(row)).contentRating, "known, and unrated")
    }

    @Test fun aFilmTakesNoTrackerLink() = runBlocking {
        val g = graph()
        g.tracking.saveFilm(film)
        assertFailsWith<IllegalArgumentException> { g.tracking.link(assertNotNull(g.row()), TrackerService.ANILIST, "7") }
        assertTrue(g.db.externalIds().list().isEmpty())
    }

    @Test fun aBackupOfTheTitlesAloneCarriesTheRatingOfAFilm() = runBlocking {
        for (mode in RestoreMode.entries) {
            val src = graph()
            src.tracking.saveFilm(film.copy(contentRating = ContentRating.EROTICA))
            val file = src.backup.export(setOf(BackupSection.TITLES))
            val dst = graph()
            dst.backup.restore(dst.backup.previewRestore(file), emptySet(), mode = mode)
            assertEquals(ContentRating.EROTICA, dst.kept()?.rating, "$mode")
        }
        assertEquals(BackupSection.TITLES, backupSectionOf(filmFactsPref("x", "v1").key))
    }

    @Test fun mergingABackupNeverLowersTheRatingOfAFilm() = runBlocking {
        val src = graph()
        src.tracking.saveFilm(film.copy(contentRating = ContentRating.SAFE))
        val dst = graph()
        dst.tracking.saveFilm(film.copy(contentRating = ContentRating.EROTICA))
        dst.backup.restore(dst.backup.previewRestore(src.backup.export()), emptySet(), mode = RestoreMode.MERGE)
        assertEquals(ContentRating.EROTICA, dst.kept()?.rating)
    }

    @Test fun theTableOfFilmsWritesNoOtherSetting() = runBlocking {
        val src = graph()
        src.db.settings().put(Setting("theme", "dark"))
        src.tracking.saveFilm(film)
        val dst = graph()
        dst.backup.restore(dst.backup.previewRestore(src.backup.export()), emptySet(), sections = setOf(BackupSection.TITLES))
        assertNull(dst.db.settings().get("theme"))
    }
}
