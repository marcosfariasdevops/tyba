package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DeviceFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FakeHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

/** The History section drawn from HistoryViewModel over FakeHistoryRepository (docs/ui.md): its events reach the ViewModel and the repository. */
@OptIn(ExperimentalTestApi::class)
class HistoryScreenTest {
    private fun row(id: String, title: String, at: Long, device: String? = null) = HistoryEntry("s", id, ContentType.VIDEO, title, "u", lastWatchedAtMillis = at, deviceId = device)

    private val paused = MutableStateFlow(false)

    // why: a card merges its texts into one content description, as AppBarTest finds them
    private fun card(title: String) = hasContentDescription(title, substring = true) and hasClickAction()

    @Test fun typingFiltersTheListThroughTheViewModel() = runComposeUiTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1), row("b", "Rust compiler tour", 2)))
        val library = testLibrary()
        val vm = sectionHistoryViewModel(library, history = repo, paused = { paused })
        setContent { TestHost(library, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), vm) } }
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
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(library, history = repo, paused = { paused })) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Laptop")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Laptop")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Watched here")).fetchSemanticsNodes().isEmpty() }
        onNode(card("Watched on the laptop")).assertExists()
    }

    @Test fun clearAsksFirstThenEmptiesTheRepository() = runComposeUiTest {
        val repo = FakeHistoryRepository(listOf(row("a", "Gardening basics", 1)))
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(library, history = repo, paused = { paused })) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening basics")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Clear history")).performClick()
        assertEquals(1, repo.rows.value.size)
        onNode(hasText("Clear") and hasAnyAncestor(isDialog()), useUnmergedTree = true).performClick()
        waitUntil(timeoutMillis = 5_000) { repo.rows.value.isEmpty() }
    }
}
