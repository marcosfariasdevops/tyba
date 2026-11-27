package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    @Test fun aTypeListsTheSourcesThatOfferIt() {
        assertEquals(listOf("tube", "mixed"), typeSources(ContentType.VIDEO, listOf(tube, manga, mixed)).map { it.key })
        assertEquals(emptyList(), typeSources(null, listOf(tube)))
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

    @Test fun aSourcePageWithOnePinnedSectionShowsItTwoRowsTall() {
        assertEquals(1, shelfRows(0))
        assertEquals(2, shelfRows(1))
        assertEquals(1, shelfRows(2))
        assertEquals(1, shelfRows(5))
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
}
