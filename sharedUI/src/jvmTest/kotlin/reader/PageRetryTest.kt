package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import coil3.ImageLoader
import coil3.Uri
import coil3.compose.LocalPlatformContext
import coil3.fetch.Fetcher
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStart
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.test.Test

/** Retry on a page that failed asks for the address it has after the renewal (docs/reader.md). */
// why: on the desktop only, as zoomimage asks for Android's main thread and the host run resumes it off that thread
@OptIn(ExperimentalTestApi::class)
class PageRetryTest : UiTest() {
    @Test fun aSinglePageIsAskedAtItsNewAddress() = retryAsksTheNewAddress(spread = false)

    @Test fun aSpreadPageIsAskedAtItsNewAddress() = retryAsksTheNewAddress(spread = true)

    private fun retryAsksTheNewAddress(spread: Boolean) = runComposeUiTest(width = 800, height = 600) {
        // why: Coil's threads add to it
        val asked = MutableStateFlow(emptyList<String>())
        var pages by mutableStateOf(Pages(listOf(PageImage("https://example.com/old/1.png"), PageImage("https://example.com/old/2.png"))))
        val renewed = Pages(listOf(PageImage("https://example.com/new/1.png"), PageImage("https://example.com/new/2.png")))
        setContent {
            val context = LocalPlatformContext.current
            val loader = remember {
                ImageLoader.Builder(context).components {
                    add(
                        Fetcher.Factory<Uri> { data, _, _ ->
                            Fetcher {
                                asked.update { it + data.toString() }
                                error("expired")
                            }
                        },
                    )
                }.build()
            }
            val layout = readerLayout(listOf(null, null), spread, rtl = false, firstPageAlone = false)
            MaterialTheme {
                PagedReader(
                    pages = pages,
                    layout = layout,
                    sizes = listOf(null, null),
                    shown = listOf(null, null),
                    drawing = PageDrawing(crop = null, colorFilter = null, renew = {}) { _, _ -> },
                    rtl = false,
                    fit = PageFit.SCREEN,
                    zoomStart = ZoomStart.entries.first(),
                    pager = rememberPagerState(initialPage = LEAD) { layout.screens.size + 2 },
                    loader = loader,
                    onTap = {},
                    onSize = { _, _ -> },
                    onMenu = {},
                    start = {},
                    end = {},
                )
            }
        }
        // why: the fetch fails on a thread of Coil's own
        waitFor { onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Retry").onFirst().performClick()
        waitForIdle()
        // why: the new addresses reach the screen through the ViewModel's flow, which may be after Retry has already asked again
        runOnIdle { pages = renewed }
        waitFor { "https://example.com/new/1.png" in asked.value }
    }
}
