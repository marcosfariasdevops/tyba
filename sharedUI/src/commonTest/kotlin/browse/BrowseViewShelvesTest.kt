package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SectionFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.library.rememberTestShelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The View choice made on Browse home reaches the home shelves and the source page. */
@OptIn(ExperimentalTestApi::class)
class BrowseViewShelvesTest : UiTest() {
    private val pin = ShelfPin("a", "s1")
    private val comicPin = ShelfPin("m", "c1")
    private val tube = CatalogSource("a", setOf(ContentType.VIDEO), listOf(CatalogSection("s1", "Trending", ContentType.VIDEO)), null)
    private val manga = CatalogSource("m", setOf(ContentType.COMIC), listOf(CatalogSection("c1", "Popular manga", ContentType.COMIC)), null)

    private fun view(type: ContentType, count: Int = 3, loading: Boolean = false): CatalogView {
        val source = if (type == ContentType.COMIC) manga else tube
        val p = if (type == ContentType.COMIC) comicPin else pin
        return CatalogView(
            CatalogState(listOf(source), listOf(type), listOf(p), hidden = false),
            {
                val items = if (loading) emptyList() else (1..count).map { SourcedItem(source.key, Item("i-$it", type, "Card $it", "https://x/$it")) }
                MutableStateFlow(FeedState(items, loading = loading))
            },
            {},
            { _, _ -> },
        )
    }

    private fun androidx.compose.ui.test.ComposeUiTest.count(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun androidx.compose.ui.test.ComposeUiTest.firstWidth(tag: String): Dp = onAllNodesWithTag(tag, useUnmergedTree = true)[0].getBoundsInRoot().let { it.right - it.left }

    private fun set(lib: TestGraph, density: FeedDensity) = runBlocking { lib.prefs.set(LayoutScreen.BROWSE.pref, density) }

    @Test fun homeShelvesFollowTheViewChoice() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        setContent { TestHost(lib) { TypeHome(view(ContentType.VIDEO), ContentType.VIDEO, rememberLazyGridState(), rememberTestShelfEnv(lib, 400.dp), {}, {}) } }
        waitForIdle()
        assertTrue(count("card-thumb") > 0)
        assertEquals(0, count("row-thumb"))
        val auto = firstWidth("card-thumb")
        set(lib, FeedDensity.LIST)
        waitForIdle()
        assertTrue(count("row-thumb") > 0)
        assertEquals(0, count("card-thumb"))
        set(lib, FeedDensity(columns = 1))
        waitForIdle()
        val one = firstWidth("card-thumb")
        set(lib, FeedDensity(columns = 2))
        waitForIdle()
        val two = firstWidth("card-thumb")
        assertTrue(one > auto, "one column $one wider than auto $auto")
        assertTrue(auto > two, "auto $auto wider than two columns $two")
    }

    @Test fun comicsShelvesFollowTheViewChoiceToo() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        setContent { TestHost(lib) { TypeHome(view(ContentType.COMIC), ContentType.COMIC, rememberLazyGridState(), rememberTestShelfEnv(lib, 400.dp), {}, {}) } }
        waitForIdle()
        val auto = firstWidth("card-thumb")
        set(lib, FeedDensity.LIST)
        waitForIdle()
        assertTrue(count("row-thumb") > 0)
        assertEquals(0, count("card-thumb"))
        set(lib, FeedDensity(columns = 1))
        waitForIdle()
        assertTrue(firstWidth("card-thumb") > auto)
    }

    /** One loaded page of a section, with no more after it. */
    private val feed = object : SectionFeed {
        override val state = MutableStateFlow(FeedState((1..3).map { SourcedItem(tube.key, Item("i-$it", ContentType.VIDEO, "Card $it", "https://x/$it")) }, loading = false))
        override val end = MutableStateFlow(ListEnd.AUTO)
        override val loaded = MutableStateFlow(3)
        override val more = MutableStateFlow(false)
        override fun nearEnd() = Unit
        override fun loadMore() = Unit
    }

    @Test fun aSectionsGridFollowsTheViewChoice() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        setContent { TestHost(lib) { SectionGrid(feed, tube.key, "s1", ContentType.VIDEO, rememberTestShelfEnv(lib, 400.dp), lib.prefs, null, null) {} } }
        waitForIdle()
        assertTrue(count("card-thumb") > 0)
        set(lib, FeedDensity.LIST)
        waitForIdle()
        assertTrue(count("row-thumb") > 0)
        assertEquals(0, count("card-thumb"))
    }

    @Test fun autoKeepsTheShelfAsItWas() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        var env by mutableStateOf(shelfEnv(400.dp, emptyList(), emptyMap(), emptyMap(), FeedDensity.AUTO) {})
        setContent { TestHost(lib) { TypeHome(view(ContentType.VIDEO), ContentType.VIDEO, rememberLazyGridState(), env, {}, {}) } }
        listOf(FeedDensity.AUTO).forEach { density ->
            env = shelfEnv(400.dp, emptyList(), emptyMap(), emptyMap(), density) {}
            waitForIdle()
            val w = firstWidth("card-thumb")
            assertTrue(w >= 200.dp && w <= 260.dp, "card width $w")
            val tops = onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.top }.toSet()
            assertEquals(1, tops.size, "cards sit in one row")
        }
    }

    @Test fun listShelfCapsItsRows() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        set(lib, FeedDensity.LIST)
        setContent { TestHost(lib) { TypeHome(view(ContentType.VIDEO, count = 10), ContentType.VIDEO, rememberLazyGridState(), rememberTestShelfEnv(lib, 400.dp), {}, {}) } }
        waitForIdle()
        assertEquals(4, count("row-thumb"))
    }

    @Test fun theListShelfShowsLoadingRows() = runComposeUiTest(400, 800) {
        val lib = testGraph()
        set(lib, FeedDensity.LIST)
        setContent { TestHost(lib) { TypeHome(view(ContentType.VIDEO, loading = true), ContentType.VIDEO, rememberLazyGridState(), rememberTestShelfEnv(lib, 400.dp), {}, {}) } }
        waitForIdle()
        assertEquals(0, count("row-thumb"))
        assertEquals(0, count("card-thumb"))
        assertTrue(onAllNodes(hasTestTag("skeleton-thumb"), useUnmergedTree = true).fetchSemanticsNodes().size >= 4)
    }

    @Test fun theListShelfSkeletonDrawsItsRowsTimesItsColumns() = runComposeUiTest(800, 800) {
        val lib = testGraph()
        val env = shelfEnv(800.dp, density = FeedDensity(list = true, columns = 2)) {}
        setContent { TestHost(lib) { TypeHome(view(ContentType.VIDEO, loading = true), ContentType.VIDEO, rememberLazyGridState(), env, {}, {}) } }
        waitForIdle()
        assertEquals(LIST_SHELF_ROWS * 2, count("skeleton-thumb"))
    }
}
