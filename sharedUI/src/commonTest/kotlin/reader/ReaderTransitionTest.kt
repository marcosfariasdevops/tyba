package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_read_next
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** #253: the end transition page is a stop, and a pending page shows a placeholder. */
@OptIn(ExperimentalTestApi::class)
class ReaderTransitionTest : UiTest() {
    private fun layout(pages: Int) = readerLayout(List(pages) { null }, spread = false, rtl = false, firstPageAlone = true)

    @Test fun landingOnTheEndPageOpensNothing() {
        val l = layout(3)
        assertFalse(turnOpensNext(endPagerPage(l), 0, l, true, 0))
        assertFalse(turnOpensNext(endPagerPage(l) - 1, 1, l, true, 0), "that turn only lands on the end page")
    }

    @Test fun aTurnPastTheEndPageOpensTheNextChapter() {
        val l = layout(3)
        assertTrue(turnOpensNext(endPagerPage(l), 1, l, true, 0))
        assertFalse(turnOpensNext(endPagerPage(l), 1, l, true, 2), "the warning waits for Read next")
        assertFalse(turnOpensNext(endPagerPage(l), 1, l, false, 0))
        assertFalse(turnOpensNext(endPagerPage(l), -1, l, true, 0))
    }

    @Test fun aRePairOnTheEndPageKeepsTheEndPage() {
        val before = readerLayout(List(5) { null }, spread = true, rtl = false, firstPageAlone = true)
        val after = readerLayout(listOf(null, null, PageSize(20, 10), null, null), spread = true, rtl = false, firstPageAlone = true)
        assertEquals(after.screens.size, followScreen(before, after, shown = before.screens.size))
        assertEquals(null, followScreen(before, before, shown = before.screens.size))
    }

    @Test fun theEndPageWaitsForReadNext() = runComposeUiTest {
        var goes = 0
        setContent { TestHost(testGraph()) { TransitionPage(true, "Ch. 1", Edge("Ch. 2"), onGo = { goes++ }, onClose = {}) } }
        val label = runBlocking { getString(ReaderRes.string.reader_read_next) }
        waitForIdle()
        onNodeWithText(label).assertExists()
        assertEquals(0, goes)
        onNodeWithText(label).performClick()
        assertEquals(1, goes)
    }

    @Test fun aChapterThatCouldNotBeLookedUpIsNotTheEnd() {
        for ((end, failed, none) in listOf(Triple(true, "The next chapter did not load", "You have reached the end"), Triple(false, "The previous chapter did not load", "This is the first chapter"))) {
            runComposeUiTest {
                var looks = 0
                setContent { TestHost(testGraph()) { TransitionPage(end, "Ch. 1", Edge(null, lookup = Lookup.FAILED), onGo = {}, onClose = {}, onLook = { looks++ }) } }
                waitForIdle()
                onNodeWithText(failed).assertExists()
                onNodeWithText(none).assertDoesNotExist()
                onNodeWithText("Retry").performClick()
                assertEquals(1, looks)
            }
        }
    }

    @Test fun aLoadingPageShowsItsPlaceholder() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Box(Modifier.size(300.dp)) { PagePlaceholder(PORTRAIT_RATIO) } } }
        onNodeWithTag("reader-page-loading").assertExists()
    }
}
