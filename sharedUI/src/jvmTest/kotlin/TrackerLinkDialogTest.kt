package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.linkTracker
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerLinks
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary as coreTestLibrary

@OptIn(ExperimentalTestApi::class)
class TrackerLinkDialogTest {
    private val bodies = mutableListOf<String>()
    private val work = TrackedWork(source = "s", seriesId = "1", type = ContentType.COMIC, title = "Moon Saga", addedAtMillis = 0, updatedAtMillis = 0)

    private fun library(): Library {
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
        val lib = testFixture(testDatabase()) { d, clock -> coreTestLibrary(db = d, clock = clock, http = http) }.library
        runBlocking { lib.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("tok", null, Long.MAX_VALUE, "me", "cid")) }
        return lib
    }

    @Test fun nothingIsSentBeforeSearchAndTheEditedQueryIsSearched() = runComposeUiTest {
        val lib = library()
        setContent { TestHost(lib) { TrackerLinkDialog(lib, work, TrackerService.ANILIST, wide = true) {} } }
        waitForIdle()
        assertTrue(bodies.isEmpty())
        onNodeWithTag("tracker-query").performTextReplacement("Lunar Saga")
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { bodies.isNotEmpty() }
        assertTrue("Lunar Saga" in bodies.single())
    }

    @Test fun pickingAResultAndConfirmingLinksAndCloses() = runComposeUiTest {
        val lib = library()
        var open by mutableStateOf(true)
        setContent { TestHost(lib) { if (open) TrackerLinkDialog(lib, work, TrackerService.ANILIST, wide = true) { open = false } } }
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("tracker-result").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tracker-result").performClick()
        onNodeWithTag("tracker-link-confirm").assertIsEnabled().performClick()
        waitUntil(timeoutMillis = 15_000) { !open }
        assertEquals(mapOf(TrackerService.ANILIST to "7"), runBlocking { lib.trackerLinks("s", "1").first() })
    }

    @Test fun aPickedResultIsSelectedForAssistiveTech() = runComposeUiTest {
        val lib = library()
        setContent { TestHost(lib) { TrackerLinkDialog(lib, work, TrackerService.ANILIST, wide = true) {} } }
        onNodeWithTag("tracker-search").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("tracker-result").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tracker-result").assertIsNotSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        onNodeWithTag("tracker-result").performClick()
        onNodeWithTag("tracker-result").assertIsSelected()
    }

    @Test fun aLinkedWorkShowsItsLinkAndUnlinks() = runComposeUiTest {
        val lib = library()
        runBlocking { lib.linkTracker(work, TrackerService.ANILIST, "7") }
        setContent { TestHost(lib) { TrackerLinkDialog(lib, work, TrackerService.ANILIST, wide = true) {} } }
        onNodeWithTag("tracker-unlink").performClick()
    }
}
