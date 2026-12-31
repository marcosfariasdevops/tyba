package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/library.md: what a collection list holds, what its filters and its search leave of it, and which filters it offers. */
class CollectionFilterTest {
    private fun work(id: String, type: ContentType = ContentType.VIDEO, status: TrackStatus = TrackStatus.CURRENT, title: String = id, source: String = "x", tags: List<String> = emptyList()) = TrackedWork(source, id, type, title, status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags)

    private val rows = listOf(
        work("show", tags = listOf("Cozy")),
        work("seen", status = TrackStatus.COMPLETED, tags = listOf("Cozy", "Best")),
        work("comic", ContentType.COMIC, source = "y", tags = listOf("Cozy")),
        work("untagged"),
    )

    private fun status(status: TrackStatus) = FacetValue(FacetKind.STATUS, status.name)

    private fun tag(name: String) = FacetValue(FacetKind.WORK_TAG, name)

    private fun source(id: String) = FacetValue(FacetKind.SOURCE, id)

    private fun picks(include: List<FacetValue> = emptyList(), exclude: List<FacetValue> = emptyList()): FacetSelection = exclude.fold(include.fold(FacetSelection()) { s, v -> s.include(v, collectionFacets) }) { s, v -> s.exclude(v, collectionFacets) }

    private fun List<TrackedWork>.ids(by: CollectionFilter) = collection(by).map { it.seriesId }

    private fun ids(vararg include: FacetValue, exclude: List<FacetValue> = emptyList()) = rows.ids(CollectionFilter(facets = picks(include.toList(), exclude)))

    @Test fun aListHoldsItsStatusItsTagOrItsFamilyAndAllWorksHoldsEverything() {
        assertEquals(listOf("show", "seen", "comic", "untagged"), rows.ids(CollectionFilter()))
        assertEquals(listOf("show", "comic", "untagged"), rows.ids(CollectionFilter(CollectionList(TrackStatus.CURRENT))))
        assertEquals(listOf("show", "seen", "comic"), rows.ids(CollectionFilter(CollectionList(tag = "Cozy"))))
        assertEquals(listOf("comic"), rows.ids(CollectionFilter(CollectionList(family = FeedKind.COMICS))))
    }

    @Test fun valuesOfOneFacetAddUpAndFacetsNarrowEachOther() {
        assertEquals(listOf("show", "seen", "comic", "untagged"), ids(status(TrackStatus.CURRENT), status(TrackStatus.COMPLETED)))
        assertEquals(listOf("show", "comic"), ids(status(TrackStatus.CURRENT), tag("Cozy")))
        assertEquals(listOf("comic"), ids(familyFacet(FeedKind.COMICS), familyFacet(FeedKind.BOOKS)))
        assertEquals(listOf("comic"), ids(source("y")))
    }

    @Test fun anExclusionWinsAndKeepsWorksThatHaveNoValue() {
        assertEquals(listOf("show", "comic", "untagged"), ids(exclude = listOf(tag("Best"))))
        assertEquals(listOf("show", "comic"), ids(tag("Cozy"), exclude = listOf(tag("Best"))))
        assertEquals(listOf("show", "seen", "untagged"), ids(exclude = listOf(source("y"))))
    }

    // why: a film was among the videos before it had a family, and a saved view or a rule may still ask for them
    @Test fun aPickOfVideosStillFindsTheFilms() {
        val works = rows + work(filmId("film"))
        val films = familyFacet(FeedKind.FILMS)
        val videos = familyFacet(FeedKind.VIDEOS)
        for (pick in listOf(films, videos)) {
            assertEquals(listOf(filmId("film")), works.ids(CollectionFilter(facets = picks(listOf(pick)))), pick.id)
            assertEquals(rows.map { it.seriesId }, works.ids(CollectionFilter(facets = picks(exclude = listOf(pick)))), pick.id)
        }
        assertEquals(listOf(filmId("film")), works.ids(CollectionFilter(CollectionList(family = FeedKind.FILMS))))
        assertEquals(listOf("FILMS", "SERIES", "COMICS"), offers(works = works)[FacetKind.MEDIA])
        assertEquals(listOf("VIDEOS", "FILMS", "SERIES", "COMICS"), offers(CollectionList(), works, picks(listOf(videos)))[FacetKind.MEDIA], "a pick can still be lifted")
    }

    @Test fun picksThatFitNoWorkLeaveNothing() {
        assertEquals(emptyList(), ids(status(TrackStatus.COMPLETED), familyFacet(FeedKind.COMICS)))
        assertEquals(emptyList(), ids(tag("gone")))
    }

    @Test fun theSearchFindsEveryWordInTheTitleOrATagWithoutAccents() {
        val rows = listOf(work("a", title = "Harbor Lights", tags = listOf("Best adaptations")), work("b", title = "Páper Harbor"), work("c", title = "Lantern Street"))
        assertEquals(listOf("a", "b"), rows.ids(CollectionFilter(query = " harbor ")))
        assertEquals(listOf("a"), rows.ids(CollectionFilter(query = "HARBOR best")))
        assertEquals(listOf("b"), rows.ids(CollectionFilter(query = "paper")))
        assertEquals(emptyList(), rows.ids(CollectionFilter(query = "nothing")))
    }

    @Test fun anotherListKeepsNothing() {
        val filter = CollectionFilter(CollectionList(), picks(listOf(familyFacet(FeedKind.COMICS), tag("Cozy"))), "word")
        assertEquals(filter, filter.over(CollectionList()))
        val cozy = CollectionList(tag = "Cozy")
        assertEquals(CollectionFilter(cozy), filter.over(cozy))
    }

    @Test fun aListContinuesItsOwnWorksAndCountsAnItemAsInProgress() {
        fun heard(type: ContentType, id: String, source: String = "x") = HistoryEntry(source, id, type, id, "u", lastWatchedAtMillis = 1)
        val works = listOf(work("a"), work("b", status = TrackStatus.REPEATING, tags = listOf("Cozy")))
        val all = works.map { ContinueItem(heard(ContentType.VIDEO, "${it.seriesId}-1"), it) } + ContinueItem(heard(ContentType.PODCAST, "show", source = "y"))
        fun ids(by: CollectionFilter) = all.continuing(by, works.collection(by)).map { it.work?.seriesId ?: it.last.itemId }
        fun ids(facets: FacetSelection) = ids(CollectionFilter(facets = facets))
        assertEquals(listOf("a", "b", "show"), ids(CollectionFilter()))
        assertEquals(listOf("a", "show"), ids(CollectionFilter(CollectionList(TrackStatus.CURRENT))))
        assertEquals(listOf("b"), ids(CollectionFilter(CollectionList(TrackStatus.REPEATING))))
        assertEquals(listOf("b"), ids(CollectionFilter(CollectionList(tag = "Cozy"))))
        assertEquals(listOf("show"), ids(CollectionFilter(CollectionList(family = FeedKind.PODCASTS))))
        assertEquals(listOf("a", "b"), ids(CollectionFilter(CollectionList(family = FeedKind.SERIES))))
        assertEquals(listOf("a", "show"), ids(picks(listOf(status(TrackStatus.CURRENT)))))
        assertEquals(listOf("b"), ids(picks(listOf(tag("Cozy")))))
        assertEquals(listOf("a", "show"), ids(picks(exclude = listOf(tag("Cozy")))))
        assertEquals(listOf("show"), ids(picks(listOf(familyFacet(FeedKind.PODCASTS)))))
        assertEquals(listOf("a", "b"), ids(picks(exclude = listOf(source("y")))))
        assertEquals(emptyList(), ids(CollectionFilter(query = "a")))
    }

    @Test fun aListByRulesOffersTheStatusesItHoldsAlone() {
        val rules = CollectionList(rules = "RULES:1")
        assertEquals(mapOf(FacetKind.STATUS to listOf(TrackStatus.CURRENT.name)), offers(rules, listOf(work("only"))))
        assertEquals(emptyMap(), offers(rules, emptyList()))
    }

    private fun offers(list: CollectionList = CollectionList(), works: List<TrackedWork> = rows, vararg picks: FacetSelection) = collectionOffers(list, works.collection(CollectionFilter(list)), picks.toList()).mapValues { (_, values) -> values.map { it.id } }

    @Test fun aListOffersWhatItsWorksHoldButNotWhatItSetsItself() {
        assertEquals(
            mapOf(FacetKind.MEDIA to listOf("SERIES", "COMICS"), FacetKind.STATUS to listOf("CURRENT", "COMPLETED"), FacetKind.WORK_TAG to listOf("Best", "Cozy"), FacetKind.SOURCE to listOf("x", "y")),
            offers(),
        )
        assertNull(offers(CollectionList(TrackStatus.CURRENT))[FacetKind.STATUS])
        assertNull(offers(CollectionList(tag = "Cozy"))[FacetKind.WORK_TAG])
        assertNull(offers(CollectionList(family = FeedKind.SERIES))[FacetKind.MEDIA])
        assertEquals(emptyMap(), offers(works = listOf(work("only"))))
    }

    @Test fun aPickThatFindsNothingAnyMoreIsStillOffered() {
        val picked = picks(listOf(source("gone")), listOf(status(TrackStatus.DROPPED)))
        val offered = offers(CollectionList(), listOf(work("only")), picked)
        assertEquals(mapOf(FacetKind.STATUS to listOf("CURRENT", "DROPPED"), FacetKind.SOURCE to listOf("gone", "x")), offered)
    }

    @Test fun oneIncludedStatusIsTheQuickChipsAndAnyOtherMixIsNot() {
        val done = status(TrackStatus.COMPLETED)
        assertEquals(TrackStatus.COMPLETED, picks(listOf(done, tag("Cozy"))).singleStatus)
        assertEquals(picks(listOf(tag("Cozy"))), picks(listOf(done, tag("Cozy"))).besideChips())
        assertNull(FacetSelection().singleStatus)
        val two = picks(listOf(done, status(TrackStatus.CURRENT)))
        assertNull(two.singleStatus)
        assertEquals(two, two.besideChips())
        assertNull(picks(listOf(done), listOf(status(TrackStatus.DROPPED))).singleStatus)
    }
}
