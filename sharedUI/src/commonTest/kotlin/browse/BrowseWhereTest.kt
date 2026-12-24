package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.searchedKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowseWhereTest {
    private val tube = CatalogSource("tube", setOf(ContentType.VIDEO), listOf(CatalogSection("t1", "Trending", ContentType.VIDEO), CatalogSection("t2", "Gaming", ContentType.VIDEO)), null)
    private val manga = CatalogSource("manga", setOf(ContentType.COMIC), listOf(CatalogSection("m1", "Updated", ContentType.COMIC)), null)
    private val mixed = CatalogSource("mixed", setOf(ContentType.VIDEO, ContentType.COMIC), listOf(CatalogSection("x1", "New", null)), null)
    private fun state(pins: List<ShelfPin>) = CatalogState(listOf(tube, manga, mixed), listOf(ContentType.VIDEO, ContentType.COMIC), pins, hidden = false)

    @Test fun theStoredTypeStandsWhileASourceStillOffersIt() {
        val types = listOf(ContentType.VIDEO, ContentType.COMIC)
        assertEquals(ContentType.COMIC, pickedType(types, ContentType.COMIC))
        assertEquals(ContentType.VIDEO, pickedType(types, ContentType.MUSIC))
        assertEquals(ContentType.VIDEO, pickedType(types, null))
        assertNull(pickedType(emptyList(), ContentType.VIDEO))
    }

    @Test fun shelvesOfATypeAreItsPinsWhoseTypeIsKnown() {
        val pins = listOf(ShelfPin("tube", "t1"), ShelfPin("manga", "m1"), ShelfPin("mixed", "x1"), ShelfPin("tube", "t2"))
        val s = state(pins)
        assertEquals(listOf(ShelfPin("tube", "t1"), ShelfPin("tube", "t2")), s.shelvesOf(ContentType.VIDEO))
        assertEquals(listOf(ShelfPin("manga", "m1")), s.shelvesOf(ContentType.COMIC))
    }

    @Test fun aSearchFromATypesHomeAsksItsSourcesAndTheOnesThatDeclareNothing() {
        fun s(id: String, vararg t: ContentType) = BrowseSource(id, null, id, null, setOf(Capability.SEARCH), types = t.toSet())
        val searchable = listOf(s("tube"), s("manga"), s("mixed"), s("blind"))
        // why: "tube" declares nothing but its sections are videos; "blind" declares nothing and has no sections, so every type searches it
        assertEquals(listOf("tube", "mixed", "blind"), homeScope(ContentType.VIDEO, searchable, state(emptyList())))
        assertEquals(listOf("manga", "mixed", "blind"), homeScope(ContentType.COMIC, searchable, state(emptyList())))
        assertEquals(listOf("tube", "manga", "mixed", "blind"), homeScope(null, searchable, null))
    }

    @Test fun aTypedKeyOutranksEverythingAndSearchEverywhereWidens() {
        assertEquals(listOf("a"), searchedKeys("a", true, listOf("b"), listOf("a", "b", "c")))
        assertEquals(listOf("a", "b", "c"), searchedKeys(null, true, listOf("b"), listOf("a", "b", "c")))
        assertEquals(listOf("b"), searchedKeys(null, false, listOf("b"), listOf("a", "b", "c")))
    }

    @Test fun oneSourceShowsAllItsRowsAndMoreShowThree() {
        assertEquals(Int.MAX_VALUE, rowsPerSource(1))
        assertEquals(3, rowsPerSource(2))
    }

    @Test fun dragWithinATypeBecomesOneMoveOfTheGlobalOrder() {
        val a = ShelfPin("s", "a")
        val b = ShelfPin("s", "b")
        val c = ShelfPin("s", "c")
        val x = ShelfPin("o", "x")
        val global = listOf(a, x, b, c)
        // c up before b is b down past c: one place later in the global order
        assertEquals(b to 1, reorderBy(global, listOf(a, c, b)))
        // a down past b: lands right after b, which is two places later in the global order
        assertEquals(a to 2, reorderBy(global, listOf(b, a, c)))
        // a to the end: after c
        assertEquals(a to 3, reorderBy(global, listOf(b, c, a)))
        assertNull(reorderBy(global, listOf(a, b, c)))
    }

    private fun src(key: String, vararg types: ContentType) = BrowseSource(key, null, key, null, setOf(Capability.FEED), types = types.toSet())
    private val labels = listOf(
        ShelfLabel(ShelfPin("tube", "t2"), "Gaming", ContentType.VIDEO),
        ShelfLabel(ShelfPin("gone", "g1"), "Gone", ContentType.VIDEO),
        ShelfLabel(ShelfPin("manga", "m1"), "Updated", ContentType.COMIC),
    )

    @Test fun aProvisionalCatalogWithNoStoredPinsTakesTheLabelsInTheirOrderAndDropsUninstalledSources() {
        val s = provisionalCatalog(listOf(src("tube", ContentType.VIDEO), src("manga")), null, labels, hidden = false)
        assertEquals(listOf(ShelfPin("tube", "t2"), ShelfPin("manga", "m1")), s.pins)
        assertTrue(s.loading)
        assertTrue(s.sources.all { it.sections == null && it.error == null })
    }

    @Test fun aProvisionalSourcesTypesAreItsDeclaredOnesPlusItsLabelsAndTheyFollowTheTypeOrder() {
        val s = provisionalCatalog(listOf(src("tube", ContentType.MUSIC), src("manga")), null, labels, hidden = false)
        assertEquals(setOf(ContentType.MUSIC, ContentType.VIDEO), s.sources[0].types)
        assertEquals(setOf(ContentType.COMIC), s.sources[1].types)
        assertEquals(listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.COMIC), s.types)
    }

    @Test fun storedPinsWinOverLabelsInAProvisionalCatalog() {
        val s = provisionalCatalog(listOf(src("tube", ContentType.VIDEO)), listOf(ShelfPin("tube", "t1")), labels, hidden = false)
        assertEquals(listOf(ShelfPin("tube", "t1")), s.pins)
    }

    @Test fun aProvisionalCatalogWithExploreFeedsHiddenHasNoPinsAndSaysHidden() {
        val s = provisionalCatalog(listOf(src("tube", ContentType.VIDEO)), null, labels, hidden = true)
        assertTrue(s.hidden)
        assertEquals(emptyList(), s.pins)
    }

    @Test fun aShelfWhoseSectionIsNotListedYetTakesItsLabelsTypeAndAListedSectionsOwnTypeWins() {
        val byPin = labels.associateBy { it.pin }
        val unlisted = CatalogState(listOf(CatalogSource("tube", setOf(ContentType.VIDEO), null, null)), listOf(ContentType.VIDEO), listOf(ShelfPin("tube", "t2")), hidden = false)
        assertEquals(listOf(ShelfPin("tube", "t2")), unlisted.shelvesOf(ContentType.VIDEO, byPin))
        assertEquals(emptyList(), unlisted.shelvesOf(ContentType.VIDEO))
        val listed = state(listOf(ShelfPin("tube", "t2")))
        val stale = mapOf(ShelfPin("tube", "t2") to ShelfLabel(ShelfPin("tube", "t2"), "Gaming", ContentType.COMIC))
        assertEquals(emptyList(), listed.shelvesOf(ContentType.COMIC, stale))
        assertEquals(listOf(ShelfPin("tube", "t2")), listed.shelvesOf(ContentType.VIDEO, stale))
    }

    private val feeds = setOf(Capability.FEED)
    private fun installed(key: String, capabilities: Set<Capability> = feeds + Capability.SEARCH, vararg types: ContentType) = BrowseSource(key, null, key, null, capabilities, types = types.toSet())
    private val all = listOf(installed("tube"), installed("manga"), installed("mixed"))
    private fun names(rows: List<SourceRow>) = rows.map { it.name }

    @Test fun theListOfSourcesHasThePinnedOnesInTheUsersOrderThenTheRestByName() {
        val called = mapOf("tube" to "tube", "manga" to "Zine", "mixed" to "Alpha", "blind" to "beta")
        val rows = sourceRows(null, all + installed("blind"), state(emptyList()), called, listOf("tube", "gone", "manga"), open = null)
        assertEquals(listOf("tube", "Zine"), names(rows.pinned))
        assertEquals(listOf("Alpha", "beta"), names(rows.others))
        assertEquals(4, rows.count)
    }

    @Test fun aPickedTypeListsItsSourcesAndTheOnesThatNeverSayWhatTheyOffer() {
        val rows = sourceRows(ContentType.VIDEO, all + installed("blind", setOf(Capability.SEARCH)), state(emptyList()), emptyMap(), emptyList(), open = null)
        assertEquals(listOf("blind", "mixed", "tube"), names(rows.others))
        assertEquals(3, rows.count)
    }

    @Test fun aSourceStillLoadingWithNoTypeWaitsOutOfThePickedTypesList() {
        val quiet = CatalogSource("quiet", emptySet(), null, null)
        val loading = CatalogState(listOf(tube, quiet), listOf(ContentType.VIDEO), emptyList(), hidden = false, loading = true)
        fun listed(s: CatalogState) = names(sourceRows(ContentType.VIDEO, listOf(installed("tube"), installed("quiet")), s, emptyMap(), emptyList(), null).others)
        assertEquals(listOf("tube"), listed(loading))
        assertEquals(listOf("quiet", "tube"), listed(loading.copy(loading = false)))
    }

    @Test fun theOpenSourceIsListedWhateverItOffersAndIsNotCounted() {
        val rows = sourceRows(ContentType.VIDEO, all, state(emptyList()), emptyMap(), emptyList(), open = "manga")
        assertEquals(listOf("manga", "mixed", "tube"), names(rows.others))
        assertEquals(2, rows.count)
    }

    @Test fun aSourceWithNeitherFeedsNorSearchIsNotListed() {
        assertEquals(0, sourceRows(null, listOf(installed("silent", emptySet())), state(emptyList()), emptyMap(), emptyList(), null).count)
    }

    @Test fun aRowSaysWhetherItsSourceNeedsSetupOrFailed() {
        val sources = listOf(CatalogSource("setup", emptySet(), null, "not configured", needsSetup = true), CatalogSource("down", emptySet(), null, "HTTP 503"), tube)
        val rows = sourceRows(null, sources.map { installed(it.key) }, CatalogState(sources, emptyList(), emptyList(), hidden = false), emptyMap(), emptyList(), null)
        assertEquals(listOf("down" to SourceTrouble.FAILED, "setup" to SourceTrouble.SETUP, "tube" to null), rows.others.map { it.name to it.trouble })
    }

    private fun matches(query: String, vararg sources: String) = names(matchingSources(query, sources.map { SourceRow(it, it) }))

    @Test fun aSourceMatchesByTheStartOfItsNameThenByALaterWord() {
        assertEquals(listOf("Harbor Comics", "The Harbor"), matches("har", "The Harbor", "Charts", "Harbor Comics"))
        assertEquals(listOf("MangaDex"), matches("dex", "MangaDex", "Index"))
        assertEquals(listOf("Harbor Comics"), matches(" harbor c", "Harbor Comics", "Harbor"))
        assertEquals(listOf("腾讯漫画"), matches("漫画", "腾讯漫画"))
        assertEquals(emptyList(), matches(" ", "Alpha"))
    }

    @Test fun onlyTheFirstFourMatchesAreOffered() = assertEquals(listOf("A1", "A2", "A3", "A4"), matches("a", "A5", "A4", "A3", "A2", "A1"))

    @Test fun theOpenAndThePinnedSourcesAreTheFirstToSearchIn() {
        val rows = listOf("alpha", "beta", "gamma", "delta").map { SourceRow(it, it) }
        assertEquals(listOf("gamma", "delta", "alpha"), names(searchPlaces("gamma", listOf("gone", "delta"), rows)))
        assertEquals(listOf("alpha", "beta", "delta"), names(searchPlaces(null, emptyList(), rows)))
        assertEquals(emptyList(), searchPlaces(null, emptyList(), rows.take(1)))
    }
}
