package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FilmFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryCounts
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/library.md: a film of the library goes by the content gate in every list, count and cover, and is hidden while its age rating is not known. */
class FilmGateTest {
    private fun film(id: String, status: TrackStatus = TrackStatus.COMPLETED) = TrackedWork(
        "x", filmId(id), ContentType.VIDEO, id, poster = "https://x.test/$id.jpg", status = status, score = 90, progress = 1, total = 1, finishedOn = "2026-03-04", addedAtMillis = 1, updatedAtMillis = 1,
    ).withTags(listOf("Cozy"))

    private fun key(id: String) = SubKey("x", filmId(id))

    private val marks = mapOf("Cozy" to ListMark(pinned = true))
    private val views = listOf(SavedView("v", "Mine", ViewQuery(listOf(ViewFacet(FacetKind.WORK_TAG.name, "Cozy")), sort = TrackSort.TITLE.name)))

    private fun state(rows: List<TrackedWork>, films: Map<SubKey, FilmFacts>) = TrackingUiState(rows, marks = marks, views = views, facts = CollectionFacts(today = LocalDate(2026, 12, 27), zone = TimeZone.UTC), films = films)

    private val both = state(listOf(film("adult"), film("plain")), mapOf(key("adult") to FilmFacts(ContentRating.EROTICA), key("plain") to FilmFacts()))

    private val sfw = ContentGate(sfwMode = true, style = SfwStyle.HIDE)
    private val limit = ContentGate(max = ContentRating.SUGGESTIVE)

    /** Every work any part of the library tells of under [gate], by the part. */
    private fun TrackingUiState.told(gate: ContentGate): Map<String, List<TrackedWork>> {
        val ready = readyMadeLists(gate)
        return buildMap {
            put("library", shown(gate).rows.orEmpty())
            lists(gate).orEmpty().forEach { put("hand ${it.name}", it.works) }
            allLists(gate, ready.map { "ready ${it.kind}" to it }).orEmpty().forEach { put("${it.kind} ${it.name}", it.works) }
            ready.forEach { put("ready ${it.kind}", it.works) }
        }
    }

    @Test fun anAdultFilmIsInNoListNorCountNorCover() {
        for (gate in listOf(sfw, limit)) {
            val told = both.told(gate)
            assertTrue(told.size > 4, "the film is in hand-made, rule and ready-made lists: ${told.keys}")
            told.forEach { (part, works) -> assertEquals(listOf("plain"), works.map { it.title }, part) }
            both.allLists(gate).orEmpty().forEach { assertEquals(1, it.count, it.name) }
            for (section in listOf(LibrarySection.WORKS, LibrarySection.FILMS)) assertEquals(1, LibraryCounts().of(section, both.shown(gate).rows.orEmpty()), section.name)
        }
        assertEquals(2, both.told(ContentGate()).getValue("library").size)
    }

    @Test fun aListOfAdultFilmsAloneIsNotTold() {
        val alone = state(listOf(film("adult")), mapOf(key("adult") to FilmFacts(ContentRating.PORNOGRAPHIC)))
        for (gate in listOf(sfw, limit)) assertEquals(emptyList(), alone.allLists(gate, alone.readyMadeLists(gate).map { "r" to it }))
        assertEquals(HiddenBy.SFW_MODE, alone.hiddenBy(sfw, CollectionList()))
        assertEquals(HiddenBy.AGE_LIMIT, alone.hiddenBy(limit, CollectionList()))
    }

    // why: a row can come through sync before the rating that travels beside it, and an unrated video of a general source would show
    @Test fun aFilmNothingIsKnownOfIsTakenForAnAdultOne() {
        val unknown = state(listOf(film("adult")), emptyMap())
        for (gate in listOf(sfw, limit)) assertEquals(emptyList(), unknown.shown(gate).rows)
        assertEquals(ContentVisibility.BLUR, unknown.visibility(ContentGate(sfwMode = true, style = SfwStyle.BLUR), film("adult")))
    }

    // why: the history of translations goes by the gate too, and names the film also after it left the library
    @Test fun aTranslationKeepsTheRatingOfItsWork() {
        assertEquals(ContentRating.EROTICA, both.workInfo(ContentGate(), film("adult")).rating)
        assertEquals(ContentRating.PORNOGRAPHIC, state(listOf(film("adult")), emptyMap()).workInfo(ContentGate(), film("adult")).rating)
        val series = film("s").copy(seriesId = "s")
        assertEquals(ContentRating.EROTICA, both.copy(ratings = mapOf(SubKey("x", "s") to ContentRating.EROTICA)).workInfo(ContentGate(), series).rating)
    }

    @Test fun anUnratedFilmIsWhatItsSourceIs() {
        val gate = sfw.copy(adultSources = setOf("x"))
        assertEquals(emptyList(), both.shown(gate).rows)
    }

    // why: a built-in source's channel has an audience of its own, which only its creator id finds (docs/telegram.md)
    @Test fun aFilmOfAnAdultChannelOfABuiltInSourceIsHidden() {
        val source = "@built"
        val work = film("v").copy(source = source)
        val channel = sourceKey(source, "7")
        val saved = state(listOf(work), mapOf(SubKey(source, work.seriesId) to FilmFacts(creatorId = "7:1")))
        val gate = sfw.copy(adultSources = setOf(channel), builtInSources = setOf(channel))
        assertEquals(emptyList(), saved.shown(gate).rows)
        assertEquals(HiddenBy.SFW_MODE, saved.hiddenBy(gate, CollectionList()))
        assertEquals(listOf(work), saved.shown(gate.copy(adultSources = emptySet())).rows)
    }

    @Test fun anAdultFilmPartWayDoesNotContinue() {
        val work = film("adult", TrackStatus.CURRENT)
        val last = HistoryEntry("x", "adult", ContentType.VIDEO, "adult", "u", positionMillis = 60_000, lastWatchedAtMillis = 1)
        val state = both.copy(rows = listOf(work), continuing = listOf(ContinueItem(last, work)))
        for (gate in listOf(sfw, limit)) assertEquals(emptyList(), state.shown(gate).continuing)
    }

    @Test fun aFilmCountsInFilmsAndNotAmongTheVideos() {
        val rows = both.rows.orEmpty()
        assertEquals(2, LibraryCounts().of(LibrarySection.WORKS, rows))
        assertEquals(2, LibraryCounts().of(LibrarySection.FILMS, rows))
        assertEquals(listOf(LibrarySection.WORKS, LibrarySection.VIDEOS, LibrarySection.FILMS, LibrarySection.SERIES), LibraryCounts().media.take(4))
        assertEquals(3, LibraryCounts(mapOf(FeedKind.VIDEOS to 3)).of(LibrarySection.VIDEOS, rows))
        assertEquals(rows, rows.collection(CollectionFilter(CollectionList(family = FeedKind.FILMS))))
        assertEquals(emptyList(), rows.collection(CollectionFilter(CollectionList(family = FeedKind.SERIES))))
    }
}
