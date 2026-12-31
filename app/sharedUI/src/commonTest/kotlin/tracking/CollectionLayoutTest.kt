package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The View button of Library's lists of saved works (docs/ui.md): where it stands, the rows it turns the covers into, and the sizes it offers. */
@OptIn(ExperimentalTestApi::class)
class CollectionLayoutTest : UiTest() {
    private fun work(id: String, title: String, status: TrackStatus, type: ContentType = ContentType.VIDEO) = TrackedWork("x", id, type, title, status = status, addedAtMillis = 1, updatedAtMillis = 1)

    private val some = listOf(
        work("a", "Alpha", TrackStatus.CURRENT).copy(progress = 3, total = 12, score = 80),
        work("b", "Beta", TrackStatus.COMPLETED),
        work("c", "Gamma", TrackStatus.PLANNED, ContentType.COMIC),
    )

    private fun library(works: List<TrackedWork> = some, density: FeedDensity? = null): TestGraph = testGraph().also { graph ->
        runBlocking {
            works.forEach { graph.db.tracked().upsert(it) }
            density?.let { graph.prefs.set(LayoutScreen.LIBRARY.pref, it) }
        }
    }

    private fun work(title: String, tag: String = "tracked-card") = hasTestTag(tag) and hasContentDescription(title)

    private val view = hasContentDescription("View")

    private val slider = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasAnyAncestor(hasTestTag("view-options"))

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean, tag: String = "tracked-card") {
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        if (!wide) onNodeWithTag("library-tile-WORKS").performClick()
        waitUntilAtLeastOneExists(work("Alpha", tag), 10_000)
    }

    @Test fun aPhoneHasViewAfterTheFiltersOnTheChipsLine() = runComposeUiTest(390, 844) {
        open(library(), wide = false)
        val button = onNode(view).getUnclippedBoundsInRoot()
        val filters = onNodeWithTag("collection-filter-action").getUnclippedBoundsInRoot()
        val chip = onNodeWithTag("collection-status-all").getUnclippedBoundsInRoot()
        assertTrue(button.left >= filters.right, "$button is after $filters")
        assertTrue(button.top < chip.bottom && chip.top < button.bottom, "$button is beside $chip")
    }

    @Test fun aWidePaneHasViewInItsBarBeforeTheOverflow() = runComposeUiTest(1300, 900) {
        open(library(), wide = true)
        val button = onNode(view).getUnclippedBoundsInRoot()
        assertTrue(button.left >= onNodeWithTag("collection-filter-action").getUnclippedBoundsInRoot().right, "$button is after the filters")
        assertTrue(button.right <= onNodeWithTag("collection-more").getUnclippedBoundsInRoot().left, "$button is before the overflow")
    }

    @Test fun aPhonesListWithNoChipsHasViewInItsOverflow() = runComposeUiTest(390, 844) {
        open(library(some.take(1)), wide = false)
        onNode(view).assertDoesNotExist()
        onNodeWithTag("collection-more").performClick()
        onNode(hasText("View") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
    }

    @Test fun pickingAListTurnsEveryCoverIntoARowAndIsKept() = runComposeUiTest(1300, 900) {
        val graph = library()
        open(graph, wide = true)
        onNode(view).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
        onNode(hasText("List") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("tracked-card"), 10_000)
        onAllNodesWithTag("tracked-row").assertCountEquals(3)
        assertEquals(FeedDensity.LIST, runBlocking { graph.prefs.density(LayoutScreen.LIBRARY).first() })
    }

    @Test fun aRowSaysWhatItsCardDoesAndTheTypeOfItsWork() = runComposeUiTest(390, 844) {
        open(library(density = FeedDensity.LIST), wide = false, tag = "tracked-row")
        onNode(work("Alpha", "tracked-row") and hasStateDescription("In progress, 3 of 12") and hasText("Series · In progress · 3 of 12")).assertExists()
        onNode(work("Beta", "tracked-row") and hasStateDescription("Completed")).assertExists()
        onNode(work("Gamma", "tracked-row") and hasStateDescription("Planned") and hasText("Comic · Planned")).assertExists()
        val menu = onNode(hasContentDescription("More options") and hasAnyAncestor(work("Alpha", "tracked-row"))).getUnclippedBoundsInRoot()
        assertTrue(menu.right - menu.left >= 48.dp && menu.bottom - menu.top >= 48.dp, "$menu is under 48dp")
    }

    @Test fun aListOfOneTypeLeavesTheTypeOutOfItsRows() = runComposeUiTest(390, 844) {
        open(library(some.take(2), FeedDensity.LIST), wide = false, tag = "tracked-row")
        onNode(work("Alpha", "tracked-row") and hasText("Watching · 3 of 12")).assertExists()
    }

    @Test fun aFixedNumberOfCoversIsWhatTheGridShows() = runComposeUiTest(1300, 900) {
        open(library((1..9).map { work("w$it", if (it == 1) "Alpha" else "Work $it", TrackStatus.CURRENT) }, FeedDensity(columns = 7)), wide = true)
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("tracked-card").fetchSemanticsNodes().size >= 8 }
        val tops = onAllNodesWithTag("tracked-card").fetchSemanticsNodes().map { it.boundsInRoot.top }
        assertEquals(7, tops.count { it == tops.first() })
    }

    @Test fun aPhonesSliderGoesFromTwoToThree() = runComposeUiTest(390, 844) {
        open(library(), wide = false)
        onNode(view).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
        val slider = onNode(slider).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(2f..3f, slider.range)
        assertEquals(2f, slider.current)
    }

    @Test fun besideTheFilterEditorEveryNumberOfColumnsOfferedFits() = runComposeUiTest(1300, 900) {
        open(library((1..9).map { work("w$it", if (it == 1) "Alpha" else "Work $it", TrackStatus.CURRENT, if (it % 2 == 0) ContentType.COMIC else ContentType.VIDEO) }), wide = true)
        checkOffersBesideTheEditor()
    }

    @Test fun besideTheFilterEditorEveryNumberOfColumnsOfFilmsFits() = runComposeUiTest(1300, 900) {
        val graph = library()
        runBlocking { (1..9).forEach { graph.tracking.saveFilm(PlayItem("source-${it % 2}", "$it", ContentType.VIDEO, "Film $it", "https://x.test/$it")) } }
        open(graph, wide = true)
        onNode(hasText("Films") and hasAnyAncestor(hasTestTag("library-list-pane"))).performClick()
        waitUntilDoesNotExist(work("Alpha"), 10_000)
        checkOffersBesideTheEditor()
    }

    /** Opens the filters beside the works on screen, then View: the columns it names are those shown, and its last stop is one the grid reaches. */
    private fun ComposeUiTest.checkOffersBesideTheEditor() {
        fun across() = onAllNodesWithTag("tracked-card").fetchSemanticsNodes().map { it.boundsInRoot.top }.let { tops -> tops.count { it == tops.first() } }
        val alone = across()
        onNodeWithTag("collection-filter-action").performClick()
        waitUntil(timeoutMillis = 10_000) { across() < alone }
        waitForIdle()
        onNode(view).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
        val offered = onNode(slider).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(across().toFloat(), offered.current)
        val most = offered.range.endInclusive
        onNode(slider).performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(most) }
        waitUntil(timeoutMillis = 10_000) { across() == most.toInt() }
    }
}
