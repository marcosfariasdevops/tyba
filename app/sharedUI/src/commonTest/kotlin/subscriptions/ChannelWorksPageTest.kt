package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.CreatorWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SOURCE = "@own"
private val ROUTE = ChannelRoute(SOURCE, "harbor", "Harbor Clips")

// why: the middle of a day, so that no time zone moves it to another
private const val MARCH_12 = 1_710_244_800_000L

/** #1637: the *Series* section of a channel whose source puts episodes together by their names. */
@OptIn(ExperimentalTestApi::class)
class ChannelWorksPageTest : UiTest() {
    private class Works(var next: CreatorWorks, var failure: Exception? = null) : WorkSource {
        val flow = MutableStateFlow<CreatorWorks?>(CreatorWorks())
        val asked = mutableListOf<Boolean>()
        var gate: CompletableDeferred<Unit>? = null

        override fun works(creatorId: String) = flow
        override suspend fun read(creatorId: String, further: Boolean) {
            asked += further
            gate?.await()
            failure?.let { throw it }
            flow.value = next
        }
    }

    private val stack = NavState()

    private fun work(title: String, vararg seasons: Pair<Int?, Int>, type: ContentType = ContentType.VIDEO, rating: ContentRating = ContentRating.SAFE) = Series(title.lowercase(), title, "https://h/x", type = type, sections = seasons.mapIndexed { i, (number, count) -> Section("$i", "", number, count) }, contentRating = rating)

    private val tapes = work("The Tidewatch Tapes", 1 to 10, 2 to 12)
    private val station = work("Paper Moon Station", null to 12)

    private fun ComposeUiTest.open(works: Works, gate: ContentGate = ContentGate()) {
        val upload = Item("upload", ContentType.VIDEO, "An upload", "https://h/upload", CreatorRef("harbor", "Harbor Clips"))
        val graph = testGraph(builtInSources = listOf(FakeBuiltInSources(SOURCE, listOf("harbor"), listOf(upload)).apply { this.works = works }))
        val viewModel = testChannelViewModel(graph, ROUTE)
        setContent {
            TestHost(graph, shell = testShell(stack = stack)) {
                CompositionLocalProvider(LocalContentGate provides gate, LocalCompactWindow provides true) {
                    ChannelScreen(ROUTE, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { viewModel })
                }
            }
        }
        waitUntilAtLeastOneExists(hasText("Series"), 10_000)
        assertEquals(emptyList(), works.asked, "nothing is read before the section opens")
        onNodeWithText("Series").performClick()
    }

    @Test fun eachSeriesSaysItsSeasonsAndEpisodesAndOpens() = runComposeUiTest(420, 1000) {
        open(Works(CreatorWorks(listOf(tapes, station, work("Salt on the Stairs", null to 41, type = ContentType.COMIC)), MARCH_12, complete = true)))
        waitUntilAtLeastOneExists(hasText("2 seasons · 22 episodes"), 10_000)
        onNodeWithText("12 episodes").assertExists()
        onNodeWithText("41 chapters").assertExists()
        onNodeWithTag("works-notice").assertDoesNotExist()
        onNodeWithText("The Tidewatch Tapes").performClick()
        waitForIdle()
        assertEquals(tapes.id, (stack.top as SeriesRoute).seriesId)
    }

    @Test fun theNoticeSaysHowFarAndReadsOlderMessages() = runComposeUiTest(420, 1000) {
        val works = Works(CreatorWorks(listOf(tapes), MARCH_12))
        open(works)
        waitUntilAtLeastOneExists(hasText("2024", substring = true) and hasText("Older episodes may be missing", substring = true), 10_000)
        works.next = CreatorWorks(listOf(tapes, station), MARCH_12 - 1, complete = true)
        val gate = CompletableDeferred<Unit>().also { works.gate = it }
        onNodeWithText("Read older messages").performClick()
        waitUntilAtLeastOneExists(hasText("Reading older messages"), 10_000)
        onNodeWithTag("works-older").assertIsNotEnabled()
        gate.complete(Unit)
        waitUntilAtLeastOneExists(hasText("Paper Moon Station"), 10_000)
        waitUntilDoesNotExist(hasTestTag("works-notice"), 10_000)
        assertEquals(listOf(false, true), works.asked)
    }

    @Test fun aFailureKeepsWhatWasReadAndCanBeTriedAgain() = runComposeUiTest(420, 1000) {
        val works = Works(CreatorWorks(listOf(tapes), MARCH_12, complete = true), failure = IOException("no line"))
        open(works)
        waitUntilAtLeastOneExists(hasText("no line", substring = true), 10_000)
        works.failure = null
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(hasText("The Tidewatch Tapes"), 10_000)
        onNodeWithText("no line", substring = true).assertDoesNotExist()
    }

    @Test fun aChannelWithoutSeriesSaysHowTheyAreFound() = runComposeUiTest(420, 1000) {
        open(Works(CreatorWorks(emptyList(), MARCH_12, complete = true)))
        waitUntilAtLeastOneExists(hasText("No series found yet"), 10_000)
    }

    @Test fun theSearchLeavesTheSeriesItFinds() = runComposeUiTest(420, 1000) {
        open(Works(CreatorWorks(listOf(tapes, station), MARCH_12, complete = true)))
        waitUntilAtLeastOneExists(hasTestTag("work-card"), 10_000)
        onNodeWithContentDescription("Search this channel").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction(), 5_000)
        onNode(hasSetTextAction()).performTextInput("moon")
        waitForIdle()
        onAllNodesWithTag("work-card").assertCountEquals(1)
        onNodeWithText("Paper Moon Station").assertExists()
    }

    @Test fun sfwModeNamesNoSeriesItBlurs() = runComposeUiTest(420, 1000) {
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, emptyList())
        open(Works(CreatorWorks(listOf(work("Night Boats", 1 to 2, rating = ContentRating.EROTICA), tapes), MARCH_12, complete = true)), gate)
        waitUntilAtLeastOneExists(hasText("The Tidewatch Tapes"), 10_000)
        onAllNodesWithTag("work-card").assertCountEquals(2)
        onNodeWithText("Night Boats").assertDoesNotExist()
    }

    @Test fun aSeriesAboveTheAgeLimitIsLeftOut() = runComposeUiTest(420, 1000) {
        open(Works(CreatorWorks(listOf(work("Night Boats", 1 to 2, rating = ContentRating.EROTICA), tapes), MARCH_12, complete = true)), contentGateOf(ContentRating.SAFE, sfwMode = false, SfwStyle.BLUR, emptyList()))
        waitUntilAtLeastOneExists(hasText("The Tidewatch Tapes"), 10_000)
        onAllNodesWithTag("work-card").assertCountEquals(1)
    }
}
