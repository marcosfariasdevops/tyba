package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.BrowseTypeBar
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.CatalogView
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.HomeLoading
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.ManageShelves
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.SourcePageBody
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.TypeHome
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Browse's type bar, a source's page and Manage shelves over a catalog state made by hand, so no extension has to run. */
@OptIn(ExperimentalTestApi::class)
class BrowseShelvesTest {
    private val trending = CatalogSection("s1", "Trending", ContentType.VIDEO)
    private val gaming = CatalogSection("s2", "Gaming", ContentType.VIDEO)
    private val news = CatalogSection("s3", "News", ContentType.VIDEO)
    private val tube = CatalogSource("a", setOf(ContentType.VIDEO), listOf(trending, gaming, news), null)
    private val pinned = ShelfPin("a", "s1")

    private fun view(pins: List<ShelfPin> = listOf(pinned), hidden: Boolean = false, toggled: MutableList<ShelfPin> = mutableListOf()) = CatalogView(
        CatalogState(listOf(tube), listOf(ContentType.VIDEO), pins, hidden),
        { pin -> MutableStateFlow(FeedState(listOf(SourcedItem("a", Item("i-${pin.sectionId}", ContentType.VIDEO, "Card of ${pin.sectionId}", "https://x/${pin.sectionId}"))), loading = false)) },
        { toggled += it },
        { _, _ -> },
    )

    private fun pairView(pins: List<ShelfPin>) = CatalogView(
        CatalogState(listOf(tube), listOf(ContentType.VIDEO), pins, hidden = false),
        { pin ->
            val items = (1..2).map { n -> SourcedItem("a", Item("i-${pin.sectionId}-$n", ContentType.VIDEO, "Card of ${pin.sectionId} #$n", "https://x/${pin.sectionId}/$n")) }
            MutableStateFlow(FeedState(items, loading = false))
        },
        { },
        { _, _ -> },
    )

    private fun card(title: String) = hasContentDescription(title, substring = true)

    private val env = shelfEnv(400.dp, emptyList(), mapOf("a" to "Alpha"), emptyMap(), FeedDensity.AUTO) {}

    @Test fun theTypeBarShowsOnlyTheTypesThatAreOffered() = runDesktopComposeUiTest(400, 800) {
        val picked = mutableListOf<ContentType>()
        setContent { TestHost(testGraph()) { BrowseTypeBar(listOf(ContentType.VIDEO, ContentType.COMIC), ContentType.VIDEO, { picked += it }) } }
        onNodeWithText("Videos").assertExists()
        onNodeWithText("Comics").assertExists()
        onNodeWithText("Music").assertDoesNotExist()
        onNodeWithText("Live").assertDoesNotExist()
        onNodeWithText("Comics").performClick()
        assertEquals(listOf(ContentType.COMIC), picked)
    }

    @Test fun aSourcePageOpensPinnedSectionsAsShelvesAndListsTheRestAsChips() = runDesktopComposeUiTest(400, 800) {
        val opened = mutableListOf<String>()
        setContent { TestHost(testGraph()) { SourcePageBody(view(), tube, rememberLazyGridState(), env) { opened += it } } }
        onNodeWithText("Trending").assertExists()
        onNode(card("Card of s1")).assertExists()
        onNodeWithText("Gaming").assertExists()
        onNode(card("Card of s2")).assertDoesNotExist()
        onNodeWithText("News").assertExists()
        onNodeWithText("Gaming").performClick()
        assertEquals(listOf("s2"), opened)
    }

    @Test fun aSourcePageWithOnePinStacksTheShelfsCardsInColumnsOfTwo() = runDesktopComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { SourcePageBody(pairView(listOf(pinned)), tube, rememberLazyGridState(), env) {} } }
        val first = onNode(card("Card of s1 #1")).getBoundsInRoot()
        val second = onNode(card("Card of s1 #2")).getBoundsInRoot()
        assertTrue(second.top > first.top, "second card sits below the first")
        assertEquals(first.left, second.left)
    }

    @Test fun aSourcePageWithTwoPinsKeepsOneRowEach() = runDesktopComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { SourcePageBody(pairView(listOf(pinned, ShelfPin("a", "s2"))), tube, rememberLazyGridState(), env) {} } }
        val first = onNode(card("Card of s1 #1")).getBoundsInRoot()
        val second = onNode(card("Card of s1 #2")).getBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(second.left > first.left, "second card sits beside the first")
    }

    @Test fun aSourcePageWithNothingPinnedSaysHowToPin() = runDesktopComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { SourcePageBody(view(pins = emptyList()), tube, rememberLazyGridState(), env) {} } }
        onNodeWithText("Pin a section to keep it open here and on Videos.").assertExists()
        onNodeWithText("Trending").assertExists()
    }

    @Test fun aTypesHomeListsItsSourcesAndShelvesAndLeavesManagingToTheTopBar() = runDesktopComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { TypeHome(view(), ContentType.VIDEO, rememberLazyGridState(), env, {}, {}) } }
        onNodeWithText("Sources").assertExists()
        onNodeWithText("3 sections").assertExists()
        onNode(card("Card of s1")).assertExists()
        onNodeWithText("Manage shelves").assertDoesNotExist()
    }

    @Test fun withExploreFeedsHiddenOnlyTheTilesAndTheMessageShow() = runDesktopComposeUiTest(400, 800) {
        setContent { TestHost(testGraph()) { TypeHome(view(pins = emptyList(), hidden = true), ContentType.VIDEO, rememberLazyGridState(), env, {}, {}) } }
        onNodeWithText("Sources").assertExists()
        onNodeWithText("Explore feeds are hidden. Search to find something to watch.").assertExists()
        onNodeWithText("Manage shelves").assertDoesNotExist()
    }

    @Test fun manageShelvesPinsAndUnpinsFromTheRows() = runDesktopComposeUiTest(1000, 800) {
        val toggled = mutableListOf<ShelfPin>()
        setContent { TestHost(testGraph(), shell = testShell(rail = true)) { ManageShelves(view(toggled = toggled), mapOf("a" to "Alpha"), emptyMap(), ContentType.VIDEO) {} } }
        onNodeWithText("Videos").assertDoesNotExist()
        onNodeWithText("Gaming").performClick()
        onNodeWithText("Trending").performClick()
        assertEquals(listOf(ShelfPin("a", "s2"), pinned), toggled)
    }

    private val manga = CatalogSource("m", setOf(ContentType.COMIC), listOf(CatalogSection("c1", "Popular manga", ContentType.COMIC)), null)
    private val clips = CatalogSource("b", setOf(ContentType.VIDEO), listOf(CatalogSection("b1", "Clips", ContentType.VIDEO), CatalogSection("b2", "Shorts", ContentType.VIDEO)), null)
    private val names = mapOf("a" to "Alpha", "b" to "Beta", "m" to "Manga")

    private fun manyView() = CatalogView(
        CatalogState(listOf(tube, clips, manga), listOf(ContentType.VIDEO, ContentType.COMIC), listOf(pinned), hidden = false),
        { MutableStateFlow(FeedState(loading = false)) },
        {},
        { _, _ -> },
    )

    @Test fun manageShelvesShowsOnlyThePickedTypeAndSwitchesWithTheTypeChips() = runDesktopComposeUiTest(1000, 800) {
        setContent { TestHost(testGraph(), shell = testShell(rail = true)) { ManageShelves(manyView(), names, emptyMap(), ContentType.COMIC) {} } }
        onNodeWithText("Popular manga").assertExists()
        onNodeWithText("Trending").assertDoesNotExist()
        onNodeWithText("Videos").performClick()
        onNodeWithText("Trending").assertExists()
        onNodeWithText("Popular manga").assertDoesNotExist()
    }

    @Test fun manageShelvesFoldsEachSourcesOtherSectionsUnderItsHeader() = runDesktopComposeUiTest(1000, 800) {
        setContent { TestHost(testGraph(), shell = testShell(rail = true)) { ManageShelves(manyView(), names, emptyMap(), ContentType.VIDEO) {} } }
        onNodeWithText("On Browse").assertExists()
        onNodeWithText("Trending").assertExists()
        onNodeWithText("Beta").assertExists()
        onNodeWithText("Clips").assertDoesNotExist()
        onNodeWithText("Gaming").assertDoesNotExist()
        onNodeWithText("Beta").performClick()
        onNodeWithText("Clips").assertExists()
        onNodeWithText("Shorts").assertExists()
        onNodeWithText("Gaming").assertDoesNotExist()
    }

    @Test fun backFromASourcePageLeavesBrowseSelected() {
        val stack = ListStack()
        val nav = Navigator(stack, Overlays())
        nav.select(Destination.Browse)
        nav.openBrowseSource(BrowseSourceRoute("a"))
        nav.openBrowseSection(BrowseSectionRoute("a", "s1"))
        assertEquals(true, nav.highlighted(Destination.Browse))
        nav.back()
        assertEquals(BrowseSourceRoute("a"), stack.top)
        nav.back()
        assertEquals(Routes.BROWSE, stack.top)
        assertEquals(true, nav.highlighted(Destination.Browse))
    }

    @Test fun beforeAnyTypeIsKnownTheHomeShowsSkeletonsAndFailedSourcesNotNothing() = runDesktopComposeUiTest(400, 800) {
        val failed = CatalogSource("b", emptySet(), null, "HTTP 400")
        val pending = CatalogSource("c", emptySet(), listOf(CatalogSection("x", "Untyped", null)), null)
        var state by mutableStateOf(CatalogState(listOf(failed, pending), emptyList(), emptyList(), hidden = false, loading = true))
        val bEnv = shelfEnv(400.dp, emptyList(), mapOf("b" to "Beta"), emptyMap(), FeedDensity.AUTO) {}
        setContent { TestHost(testGraph()) { HomeLoading(state, bEnv) { androidx.compose.material3.Text("Nothing to explore") } } }
        onNodeWithText("Could not load Beta").assertExists()
        onNodeWithText("HTTP 400").assertExists()
        onNodeWithText("Nothing to explore").assertDoesNotExist()
        state = state.copy(loading = false)
        waitForIdle()
        onNodeWithText("Nothing to explore").assertExists()
    }

    private val trendingLabel = ShelfLabel(pinned, "Trending", ContentType.VIDEO)

    private fun provisionalView(sections: List<CatalogSection>? = null, loaded: Boolean = false) = CatalogView(
        CatalogState(listOf(CatalogSource("a", setOf(ContentType.VIDEO), sections, null)), listOf(ContentType.VIDEO), listOf(pinned), hidden = false, loading = !loaded),
        { pin ->
            if (loaded) {
                MutableStateFlow(FeedState(listOf(SourcedItem("a", Item("i-${pin.sectionId}", ContentType.VIDEO, "Card of ${pin.sectionId}", "https://x/${pin.sectionId}"))), loading = false))
            } else {
                MutableStateFlow(FeedState(loading = true))
            }
        },
        {},
        { _, _ -> },
        mapOf(pinned to trendingLabel),
        provisional = !loaded,
    )

    @Test fun aShelfKeepsItsTitleAndPlaceWhenTheCatalogReplacesTheProvisionalView() = runDesktopComposeUiTest(400, 800) {
        var shown by mutableStateOf(provisionalView())
        val grid = LazyGridState()
        setContent { TestHost(testGraph()) { TypeHome(shown, ContentType.VIDEO, grid, env, {}, {}) } }
        onNodeWithText("Trending").assertExists()
        assertTrue(onAllNodesWithText("Alpha").fetchSemanticsNodes().size >= 2, "tile and shelf source")
        onNode(card("Card of s1")).assertDoesNotExist()
        val before = grid.firstVisibleItemIndex
        shown = provisionalView(listOf(trending), loaded = true)
        waitForIdle()
        onNodeWithText("Trending").assertExists()
        onNode(card("Card of s1")).assertExists()
        assertEquals(before, grid.firstVisibleItemIndex)
    }

    @Test fun aProvisionalSourcePageDrawsLabelsAndChipSkeletonsWithoutAPinToggle() = runDesktopComposeUiTest(400, 800) {
        var shown by mutableStateOf(provisionalView())
        var source by mutableStateOf(shown.state.sources.first())
        setContent { TestHost(testGraph()) { SourcePageBody(shown, source, rememberLazyGridState(), env) {} } }
        onNodeWithText("Trending").assertExists()
        assertTrue(onAllNodes(hasTestTag("chip-skeleton")).fetchSemanticsNodes().isNotEmpty())
        onNode(hasContentDescription("Unpin")).assertDoesNotExist()
        shown = provisionalView(listOf(trending, gaming), loaded = true)
        source = shown.state.sources.first()
        waitForIdle()
        assertTrue(onAllNodes(hasTestTag("chip-skeleton")).fetchSemanticsNodes().isEmpty())
        onNodeWithText("Gaming").assertExists()
    }
}
