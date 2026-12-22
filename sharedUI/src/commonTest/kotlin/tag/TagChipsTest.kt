package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/library.md: a series' tags are chips that open the source's works under them; plain genres only name themselves. */
@OptIn(ExperimentalTestApi::class)
class TagChipsTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val tagged = """
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://t.test/m", type: "comic", genres: ["Action"], tags: [{ id: "t1", name: "Action" }], sections: [] }; },
  async tagged(tagId, cursor) { return cursor ? { items: [{ id: "w2", type: "comic", title: "Second work", url: "https://t.test/w2", kind: "series" }] }
    : { items: [{ id: "w1", type: "comic", title: "First work", url: "https://t.test/w1", kind: "series" }], nextCursor: "p2" }; } };"""
    private val plain = """
globalThis.extension = { async series(id) { return { id, title: "Manga", url: "https://t.test/m", type: "comic", genres: ["Drama"], sections: [] }; } };"""

    private fun seededGraph(code: String): TestGraph {
        val lib = testGraph()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    @Test fun aSourceThatListsTagsMakesTheirChipsOpenable() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(tagged)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("t.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("t.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitUntilAtLeastOneExists(hasText("Action") and hasClickAction(), 5_000)
    }

    @Test fun plainGenresAreNamesThatOpenNothing() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(plain)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("t.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("t.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitUntilAtLeastOneExists(hasText("Drama"), 5_000)
        onNodeWithText("Drama").assertHasNoClickAction()
    }

    @Test fun theTagPageListsTheWorksAndPullsTheNextPage() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(tagged)
        setContent {
            TestHost(lib, shell = testShell()) {
                val route = TagRoute("t.ext", "t1", "Action")
                TagScreen(route, {}, onBack = {}, viewModel = remember { testTagViewModel(lib, route) })
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("First work", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Second work", substring = true), 5_000)
    }

    @Test fun theTagDestinationResolvesItsViewModelFromItsRouteParameter() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(tagged)
        setContent {
            TestHost(lib, shell = testShell()) {
                TagScreen(TagRoute("t.ext", "t1", "Action"), {}, onBack = {})
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("First work", substring = true), 5_000)
    }
}
