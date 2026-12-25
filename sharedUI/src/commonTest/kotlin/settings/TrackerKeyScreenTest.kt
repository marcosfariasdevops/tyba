package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.FakeLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SignInProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

@OptIn(ExperimentalTestApi::class)
class TrackerKeyScreenTest : UiTest() {
    private val opened = mutableListOf<String>()
    private var back = 0

    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    /** A graph whose browser comes back with a token for the sign-in it opened; with [answers] off it comes back with none, and one that [waits] never does. */
    private fun graph(answers: Boolean = true, waits: Boolean = false): TestGraph = testFixture { d, clock ->
        coreTestGraph(
            db = d,
            clock = clock,
            defaultDispatcher = UnconfinedTestDispatcher(),
            http = HttpClient(MockEngine { respond("""{"data":{"Viewer":{"name":"Ann"}}}""", headers = headersOf(HttpHeaders.ContentType, "application/json")) }),
            loopbackRedirects = FakeLoopbackRedirects {
                if (waits) {
                    awaitCancellation()
                } else if (answers) {
                    "http://localhost:47615/callback#access_token=t&expires_in=5&state=${Url(opened.last()).parameters["state"]}"
                } else {
                    null
                }
            },
        )
    }.graph

    private fun ComposeUiTest.screen(graph: TestGraph, service: TrackerService = TrackerService.ANILIST, expanded: Boolean = false, width: Dp = 400.dp) = setContent {
        TestHost(graph, shell = testShell(expanded = expanded)) {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                Box(Modifier.requiredWidth(width)) { TrackerKeyScreen(service, { back++ }, remember { TrackerKeyViewModel(service, graph.prefs, graph.trackerSignIns) }) }
            }
        }
    }

    private fun TestGraph.id(service: TrackerService = TrackerService.ANILIST): String? = runBlocking { prefs.prefValue(trackerClientIdPref(service)) }

    @Test fun aClientIdIsSavedAndSignsIn() = runComposeUiTest {
        val graph = graph()
        screen(graph)
        onNodeWithTag("tracker-key-save").assertIsNotEnabled()
        onNodeWithTag("tracker-key-id").performTextInput(" 31482 ")
        onNodeWithTag("tracker-key-save").performScrollTo().performClick()
        waitUntil { back == 1 }
        assertEquals("31482", graph.id())
        assertEquals("31482", Url(opened.single()).parameters["client_id"])
        assertEquals("Ann", runBlocking { graph.prefs.prefValue(trackerAccountPref(TrackerService.ANILIST)) }?.userName)
    }

    @Test fun whatCannotBeAClientIdIsNotSaved() = runComposeUiTest {
        val graph = graph()
        screen(graph)
        onNodeWithText("Only digits").assertExists()
        onNodeWithTag("tracker-key-id").performTextInput("a secret")
        onNodeWithTag("tracker-key-save").performScrollTo().performClick()
        onNodeWithText("This is not a Client ID: it has only digits").assertExists()
        assertNull(graph.id())
        assertEquals(emptyList(), opened)
        onNodeWithTag("tracker-key-id").performTextInput("1")
        onNodeWithText("Only digits").assertExists()
    }

    @Test fun aSignInThatFailsKeepsTheIdAndSaysWhatToCheck() = runComposeUiTest {
        val graph = graph(answers = false)
        screen(graph)
        onNodeWithTag("tracker-key-id").performTextInput("31482")
        onNodeWithTag("tracker-key-save").performScrollTo().performClick()
        val failed = "Sign-in did not finish. Check the ID and the redirect address."
        waitUntil { onAllNodesWithText(failed).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("31482", graph.id())
        assertEquals(0, back)
        onNodeWithTag("tracker-key-id").performTextInput("9")
        waitUntil { onAllNodesWithText(failed).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun removingTheIdSignsOut() = runComposeUiTest {
        val graph = graph()
        val account = trackerAccountPref(TrackerService.ANILIST)
        runBlocking {
            graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482")
            graph.prefs.set(account, TrackerAccount("t", null, 9, "Ann", "31482"))
        }
        screen(graph)
        onNodeWithText("31482").assertExists()
        onNodeWithTag("tracker-key-remove").performScrollTo().performClick()
        onAllNodesWithText("Remove").onLast().performClick()
        waitUntil { back == 1 }
        assertNull(graph.id())
        assertNull(runBlocking { graph.prefs.prefValue(account) })
    }

    @Test fun removingAnIdLeavesTheOtherServicesSignInWaiting() = runComposeUiTest {
        val graph = graph(waits = true)
        runBlocking { graph.prefs.set(trackerClientIdPref(TrackerService.MAL), "0123456789abcdef".repeat(2)) }
        screen(graph, TrackerService.MAL)
        runOnIdle { graph.trackerSignIns.start(TrackerService.ANILIST, "31482") { opened.add(it) } }
        onNodeWithTag("tracker-key-remove").performScrollTo().performClick()
        onAllNodesWithText("Remove").onLast().performClick()
        waitUntil { back == 1 }
        assertEquals(SignInProgress(TrackerService.ANILIST), graph.trackerSignIns.current.value)
        graph.trackerSignIns.forget()
    }

    @Test fun theGuideNamesWhatTheFormOfTheServiceAsksFor() = runComposeUiTest {
        screen(graph(), TrackerService.MAL)
        onNodeWithText("Your MyAnimeList ID").assertExists()
        onNodeWithText("http://localhost:47615/callback").assertExists()
        onNodeWithText("https://marcosfariasdevops.github.io/tyba/").assertExists()
        onNodeWithContentDescription("Copy the App Redirect URL").assertExists()
        onNodeWithText("32 letters and digits").assertExists()
        onNodeWithTag("tracker-key-site").performScrollTo().performClick()
        assertEquals(listOf("https://myanimelist.net/apiconfig"), opened)
    }

    @Test fun aWideWindowPutsTheGuideBesideTheField() = runComposeUiTest {
        screen(graph(), expanded = true, width = 1100.dp)
        onNodeWithText("Connect AniList").assertExists()
        onNodeWithText("First, your own AniList ID").assertExists()
        val guide = onNodeWithTag("tracker-key-site").getBoundsInRoot()
        val field = onNodeWithTag("tracker-key-id").getBoundsInRoot()
        assertTrue(guide.right <= field.left, "guide $guide, field $field")
    }
}
