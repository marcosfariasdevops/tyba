package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowseSessionTest {
    private fun session() = BrowseSession(testLibrary(), CoroutineScope(UnconfinedTestDispatcher()))

    @Test fun enteringAnotherPlaceDropsTheSearchOfTheFirst() {
        val s = session()
        s.query = "cats"
        s.only = "a"
        s.enter(BrowsePlace.Source("a"))
        assertEquals("", s.query)
        assertEquals(null, s.only)
    }

    @Test fun enteringTheSamePlaceKeepsIt() {
        val s = session()
        s.query = "cats"
        s.enter(BrowsePlace.Home)
        assertEquals("cats", s.query)
    }

    @Test fun clearingGoesBackToThePlacesOwnScope() {
        val s = session()
        s.only = "a"
        s.widened = true
        s.clear()
        assertEquals(null, s.only)
        assertEquals(false, s.widened)
    }
}
