package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.FakeHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock

/** The History section drawn from HistoryViewModel over FakeHistoryRepository (docs/ui.md): its events reach the ViewModel and the repository. */
@OptIn(ExperimentalTestApi::class)
class HistoryScreenTest : UiTest() {
    private fun row(id: String, title: String, at: Long, device: String? = null) = HistoryEntry("s", id, ContentType.VIDEO, title, "u", lastWatchedAtMillis = at, deviceId = device)

    private val paused = MutableStateFlow(false)

    // why: a card merges its texts into one content description, as AppBarTest finds them
    private fun card(title: String) = hasContentDescription(title, substring = true) and hasClickAction()

    @Test fun typingFiltersTheListThroughTheViewModel() = runComposeUiTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Rust compiler tour", 2)))
        val graph = testGraph()
        val vm = sectionHistoryViewModel(graph, history = repo, paused = { paused })
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), vm) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction()).onLast().performTextInput("rust")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isEmpty() }
        assertEquals("rust", vm.query)
    }

    @Test fun aDeviceChipFiltersTheList() = runComposeUiTest {
        val repo = FakeHistoryRepository(
            listOf(row("a", "Watched here", 1, device = "a"), row("b", "Watched on the laptop", 2, device = "b")),
            listOf(DeviceChoice(DeviceFilter.On("a"), null, thisDevice = true), DeviceChoice(DeviceFilter.On("b"), "Laptop")),
        )
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = repo, paused = { paused })) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Laptop")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Laptop")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Watched here")).fetchSemanticsNodes().isEmpty() }
        onNode(card("Watched on the laptop")).assertExists()
    }

    @Test fun statisticsOpenFromTheOverflowMenuAndBackReturns() = runComposeUiTest {
        val graph = testGraph()
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1)))
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = repo, paused = { paused })) } }
        onNode(hasContentDescription("View")).assertExists()
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Stats")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("30 days")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasContentDescription("Back")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun onAPhoneTheLayoutIsInTheOverflowMenu() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1)))
        setContent { TestHost(graph, shell = testShell()) { HistoryScreen({}, 400.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = repo, paused = { paused })) } }
        assertTrue(onAllNodes(hasContentDescription("View")).fetchSemanticsNodes().isEmpty())
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("View")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("view-options")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun onlyWhatWasOpenedTodaySaysHowLongAgo() = runComposeUiTest {
        val graph = testGraph()
        val now = Clock.System.now().toEpochMilliseconds()
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", now).copy(creatorName = "Studio"), row("b", "Rust compiler tour", 2).copy(creatorName = "Studio")))
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = repo, paused = { paused })) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isNotEmpty() }
        onNode(card("Gardening basics") and hasContentDescription("Studio · ", substring = true)).assertExists()
        onNode(card("Rust compiler tour") and hasContentDescription("Studio", substring = true) and !hasContentDescription("Studio · ", substring = true)).assertExists()
    }

    @Test fun loadingShowsNoSkeletonBefore200Ms() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        val never = object : HistoryRepository by FakeHistoryRepository() {
            override fun entries(query: String, device: DeviceFilter): Flow<List<HistoryEntry>> = flow<List<HistoryEntry>> { awaitCancellation() }
        }
        mainClock.autoAdvance = false
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = never, paused = { paused })) } }
        assertTrue(onAllNodes(hasTestTag("skeleton-thumb"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        mainClock.advanceTimeBy(250)
        assertTrue(onAllNodes(hasTestTag("skeleton-thumb"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun clearAsksFirstThenEmptiesTheRepository() = runComposeUiTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1)))
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph, history = repo, paused = { paused })) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Clear history")).performClick()
        assertEquals(1, repo.rows.value.size)
        onNode(hasText("Clear") and hasAnyAncestor(isDialog()), useUnmergedTree = true).performClick()
        waitUntil(timeoutMillis = 5_000) { repo.rows.value.isEmpty() }
    }
}
