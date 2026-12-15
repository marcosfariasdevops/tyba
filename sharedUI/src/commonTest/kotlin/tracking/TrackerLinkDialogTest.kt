package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

@OptIn(ExperimentalTestApi::class)
class TrackerLinkDialogTest : UiTest() {
    private val bodies = mutableListOf<String>()
    private val work = TrackedWork(source = "s", seriesId = "1", type = ContentType.COMIC, title = "Moon Saga", addedAtMillis = 0, updatedAtMillis = 0)

    private fun seededGraph(): TestGraph {
        val http = HttpClient(
            MockEngine { req ->
                bodies += req.body.toByteArray().decodeToString()
                respond(
                    """{"data":{"Page":{"media":[{"id":7,"title":{"romaji":"Moon Saga","english":null},"format":"MANGA","chapters":12}]}}}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        ) { expectSuccess = true }
        val lib = testFixture(testDatabase()) { d, clock -> coreTestGraph(db = d, clock = clock, http = http) }.graph
        runBlocking { lib.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("tok", null, Long.MAX_VALUE, "me", "cid")) }
        return lib
    }

    /** The dialog as a ViewModel hands it down: the work's link on the tracker, kept current, and the tracking repository's calls. */
    @Composable
    private fun Dialog(lib: TestGraph, onDismiss: () -> Unit = {}) {
        val links by remember(lib) { lib.tracking.links(work.source, work.seriesId) }.collectAsState(emptyMap())
        val events = remember(lib) { lib.tracking.let { TrackerLinkEvents(it::searchTracker, it::link, it::unlink) } }
        TrackerLinkDialog(work, TrackerService.ANILIST, links[TrackerService.ANILIST], events, wide = true, onDismiss = onDismiss)
    }

    @Test fun nothingIsSentBeforeSearchAndTheEditedQueryIsSearched() = runComposeUiTest {
        val lib = seededGraph()
        setContent { TestHost(lib) { Dialog(lib) } }
        waitForIdle()
        assertTrue(bodies.isEmpty())
        onNodeWithTag("tracker-query").performTextReplacement("Lunar Saga")
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { bodies.isNotEmpty() }
        assertTrue("Lunar Saga" in bodies.single())
    }

    @Test fun pickingAResultAndConfirmingLinksAndCloses() = runComposeUiTest {
        val lib = seededGraph()
        var open by mutableStateOf(true)
        setContent { TestHost(lib) { if (open) Dialog(lib) { open = false } } }
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("tracker-result").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tracker-result").performClick()
        onNodeWithTag("tracker-link-confirm").assertIsEnabled().performClick()
        waitUntil(timeoutMillis = 15_000) { !open }
        assertEquals(mapOf(TrackerService.ANILIST to "7"), runBlocking { lib.tracking.links("s", "1").first() })
    }

    @Test fun aPickedResultIsSelectedForAssistiveTech() = runComposeUiTest {
        val lib = seededGraph()
        setContent { TestHost(lib) { Dialog(lib) } }
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("tracker-result").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tracker-result").assertIsNotSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        onNodeWithTag("tracker-result").performClick()
        onNodeWithTag("tracker-result").assertIsSelected()
    }

    @Test fun aLinkedWorkShowsItsLinkAndUnlinks() = runComposeUiTest {
        val lib = seededGraph()
        runBlocking { lib.tracking.link(work, TrackerService.ANILIST, "7") }
        setContent { TestHost(lib) { Dialog(lib) } }
        onNodeWithTag("tracker-unlink").performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { lib.tracking.links("s", "1").first() }.isEmpty() }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("tracker-unlink").fetchSemanticsNodes().isEmpty() }
    }
}
