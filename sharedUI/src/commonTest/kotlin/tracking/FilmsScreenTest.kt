package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FilmRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: a film in Library opens its page from its card, is edited from its menu and stays under the content gate. */
@OptIn(ExperimentalTestApi::class)
class FilmsScreenTest : UiTest() {
    // why: the width a dialog with a text field is tested at has room for both panes on some hosts, where All is open from the start
    private val twoPane = textDialogWidth >= 840

    private fun film(id: String, title: String, rating: ContentRating? = null) = PlayItem("x", id, ContentType.VIDEO, title, "https://x.test/$id", contentRating = rating)

    private val show = TrackedWork("x", "show", ContentType.VIDEO, "Night Bus", addedAtMillis = 1, updatedAtMillis = 1)

    private fun library(): TestGraph = testGraph().also { graph ->
        runBlocking {
            listOf(film("a", "Harbor", ContentRating.EROTICA), film("b", "Lantern")).forEach { item ->
                graph.tracking.saveFilm(item)
                graph.tracking.setInList(assertNotNull(graph.db.tracked().get("x", filmId(item.itemId))), if (item.itemId == "a") "Night" else "Cozy", true)
            }
        }
    }

    private fun ComposeUiTest.open(graph: TestGraph, gate: ContentGate = ContentGate(), wide: Boolean = true, stack: NavState = NavState(), tile: String = "WORKS", found: SemanticsMatcher = card("Lantern"), onPlay: (PlayItem) -> Unit = {}) {
        setContent {
            TestHost(graph, shell = testShell(rail = wide, large = wide, stack = stack)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = onPlay, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        if (!wide) onNodeWithTag("library-tile-$tile").performClick()
        waitUntilAtLeastOneExists(found, 10_000)
    }

    private fun card(title: String) = hasTestTag("tracked-card") and hasContentDescription(title)

    private fun ComposeUiTest.menuOf(title: String) = onNode(hasContentDescription("More options") and hasAnyAncestor(card(title))).performClick()

    private fun ComposeUiTest.click(text: String) = onAllNodes(hasText(text) and hasClickAction()).onLast().performClick()

    @Test fun aTapOnAFilmOpensItsPageAndPlaysNothing() = runComposeUiTest(1300, 900) {
        val stack = NavState()
        val played = mutableListOf<PlayItem>()
        open(library(), stack = stack) { played += it }
        onNode(card("Lantern")).performClick()
        waitUntil(timeoutMillis = 10_000) { stack.shown.any { it is FilmRoute } }
        val route = stack.shown.filterIsInstance<FilmRoute>().single()
        assertEquals(listOf("x", "b", "Lantern", "https://x.test/b"), listOf(route.source, route.itemId, route.title, route.url))
        assertTrue(played.isEmpty())
    }

    @Test fun theFilmsHaveAPageOfTheirOwn() = runComposeUiTest(390, 844) {
        val graph = library()
        runBlocking {
            // why: the works are counted over the grid once there is something to continue
            graph.history.recordProgress(film("b", "Lantern"), 2_400_000, 6_000_000, live = false)
            graph.db.tracked().upsert(show)
        }
        open(graph, wide = false, tile = "FILMS")
        waitUntilAtLeastOneExists(hasText("2 films"), 10_000)
        onNode(card("Harbor")).assertExists()
        onNode(card("Night Bus")).assertDoesNotExist()
    }

    @Test fun aTapOnAFilmsRowOpensItsPageToo() = runComposeUiTest(1300, 900) {
        val graph = library()
        runBlocking {
            graph.db.tracked().upsert(show)
            graph.prefs.set(LayoutScreen.LIBRARY.pref, FeedDensity.LIST)
        }
        val stack = NavState()
        val row = hasTestTag("tracked-row") and hasContentDescription("Lantern")
        open(graph, stack = stack, found = row)
        // why: All mixes films with series, so each row says which it is
        onNode(row and hasText("Film", substring = true)).performClick()
        waitUntil(timeoutMillis = 10_000) { stack.shown.any { it is FilmRoute } }
        assertEquals("b", stack.shown.filterIsInstance<FilmRoute>().single().itemId)
    }

    @Test fun anAdultFilmIsNeitherInTheLibraryNorInMyLists() {
        for (gate in listOf(ContentGate(sfwMode = true, style = SfwStyle.HIDE), ContentGate(max = ContentRating.SUGGESTIVE))) {
            runComposeUiTest(1300, 900) {
                open(library(), gate)
                onNode(hasText("Harbor", substring = true)).assertDoesNotExist()
                onNode(card("Harbor")).assertDoesNotExist()
                onNode(hasText("My lists") and hasAnyAncestor(hasTestTag("library-list-pane"))).performClick()
                waitUntilAtLeastOneExists(hasTestTag("list-card") and hasText("Cozy"), 10_000)
                onNode(hasText("Night")).assertDoesNotExist()
                onNode(hasText("Harbor", substring = true)).assertDoesNotExist()
            }
        }
    }

    @Test fun aBlurredFilmIsNotNamedByItsMenu() = runComposeUiTest(textDialogWidth, 2000) {
        open(library(), ContentGate(sfwMode = true, style = SfwStyle.BLUR), wide = twoPane)
        onNode(hasText("Harbor", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Harbor", substring = true)).assertDoesNotExist()
        menuOf("Adult content, blurred")
        click("Edit")
        waitUntilAtLeastOneExists(hasTestTag("tracking-dialog"), 10_000)
        onNode(hasText("Harbor", substring = true)).assertDoesNotExist()
        click("Remove from library")
        waitUntilAtLeastOneExists(hasText("from your library?", substring = true), 10_000)
        onNode(hasText("Harbor", substring = true)).assertDoesNotExist()
    }

    @Test fun aFilmIsEditedAndTakenOutFromItsMenu() = runComposeUiTest(textDialogWidth, 2000) {
        val graph = library()
        fun row() = runBlocking { graph.db.tracked().get("x", filmId("b")) }
        open(graph, wide = twoPane)
        menuOf("Lantern")
        click("Edit")
        waitUntilAtLeastOneExists(hasTestTag("tracking-dialog"), 10_000)
        click("Plan to watch")
        click("Watched")
        click("Save")
        waitUntilDoesNotExist(hasTestTag("tracking-dialog"), 10_000)
        waitUntil(timeoutMillis = 10_000) { row()?.status == TrackStatus.COMPLETED }
        assertNotNull(row()?.finishedOn)
        menuOf("Lantern")
        click("Edit")
        waitUntilAtLeastOneExists(hasTestTag("tracking-dialog"), 10_000)
        click("Remove from library")
        waitUntilAtLeastOneExists(hasText("Remove Lantern from your library?"), 10_000)
        click("Remove from library")
        waitUntilDoesNotExist(card("Lantern"), 10_000)
        assertNull(row())
    }

    @Test fun theVideosPageShowsNoFilmAsAnAlbum() = runComposeUiTest(1300, 900) {
        open(library())
        onNode(hasText("Videos") and hasAnyAncestor(hasTestTag("library-list-pane"))).performClick()
        waitUntilDoesNotExist(card("Lantern"), 10_000)
        onNode(hasText("Albums")).assertDoesNotExist()
    }
}
