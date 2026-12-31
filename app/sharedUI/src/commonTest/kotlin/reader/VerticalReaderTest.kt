package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onFirst
import coil3.ImageLoader
import coil3.Uri
import coil3.compose.LocalPlatformContext
import coil3.fetch.Fetcher
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlinx.coroutines.awaitCancellation
import kotlin.test.Test

/** The vertical column (docs/reader.md). */
@OptIn(ExperimentalTestApi::class)
class VerticalReaderTest : UiTest() {
    @Test fun aLoadingTallStripShowsItsIndicatorInThePartOnScreen() = runComposeUiTest(width = 400, height = 800) {
        val list = LazyListState()
        strip(list)

        indicator().assertIsDisplayed()

        // why: part way down the first slice, where the slice's own centre is still below the window
        runOnIdle { list.requestScrollToItem(1, 600) }
        mainClock.advanceTimeBy(FRAMES_MS)
        indicator().assertIsDisplayed()
    }

    private fun ComposeUiTest.indicator() = onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).onFirst()

    /** An 800x60000 strip whose image never arrives. */
    private fun ComposeUiTest.strip(list: LazyListState) {
        // why: the indicator animates for as long as it shows, so the test moves the clock itself
        mainClock.autoAdvance = false
        val sizes = listOf(PageSize(800, 60_000))
        setContent {
            val context = LocalPlatformContext.current
            val loader = remember { ImageLoader.Builder(context).components { add(Fetcher.Factory<Uri> { _, _, _ -> Fetcher { awaitCancellation() } }) }.build() }
            MaterialTheme {
                VerticalReader(
                    pages = Pages(listOf(PageImage("https://example.com/strip.png"))),
                    column = columnLayout(sizes, COLUMN_PX),
                    shown = sizes,
                    drawing = PageDrawing(crop = null, colorFilter = null) { _, _ -> },
                    gap = PageGap.NONE,
                    list = list,
                    zoom = remember { ColumnZoom() },
                    columnPx = COLUMN_PX,
                    loader = loader,
                    onTap = { _, _ -> },
                    onSize = { _, _ -> },
                    onMenu = {},
                    beyond = false,
                    header = {},
                    footer = {},
                )
            }
        }
        mainClock.advanceTimeBy(FRAMES_MS)
    }

    private companion object {
        const val COLUMN_PX = 400
        const val FRAMES_MS = 100L
    }
}
