package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BrowseSessionTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private fun session() = testBrowseViewModel(testGraph()).field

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

    @Test fun aSearchMadeForAnotherPlaceIsThereWhenItsPageOpens() {
        val s = session()
        s.only = "b"
        s.submit("cats", BrowsePlace.Source("a"))
        s.enter(BrowsePlace.Source("a"))
        assertEquals("cats", s.submitted)
        assertEquals(null, s.only)
    }

    @Test fun aMagnetLinkIsNoSearch() {
        val s = session()
        s.submit("cats")
        s.query = "magnet:?xt=urn:btih:${"a".repeat(40)}"
        s.offer(listOf("a"))
        s.submit(s.query)
        assertEquals("magnet:?xt=urn:btih:${"a".repeat(40)}", s.torrentLink)
        assertEquals("cats", s.submitted)
        assertEquals("cats", s.query)
        assertEquals(false, "magnet" in s.search.state.value.searched)
    }

    @Test fun oneAskForTheFieldOpensItOnce() {
        val s = session()
        s.requestFocus()
        assertEquals(true, s.focusWanted)
        s.takeFocus()
        assertEquals(false, s.focusWanted)
    }
}
