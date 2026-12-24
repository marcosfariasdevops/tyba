package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.FakeLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrackerKeyRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.http.Url
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

@OptIn(ExperimentalTestApi::class)
class TrackerSettingsTest : UiTest() {
    private class Opened : UriHandler {
        val urls = mutableListOf<String>()
        override fun openUri(uri: String) {
            urls += uri
        }
    }

    private fun ComposeUiTest.screen(graph: TestGraph, opened: Opened = Opened(), stack: NavState = NavState()) = setContent {
        TestHost(graph, shell = testShell(expanded = true, stack = stack)) {
            CompositionLocalProvider(LocalUriHandler provides opened) {
                SettingsScreen(SettingsSection.TRACKERS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph) })
            }
        }
    }

    private fun graph(redirects: LoopbackRedirects): TestGraph = testFixture { d, clock ->
        coreTestGraph(db = d, clock = clock, defaultDispatcher = UnconfinedTestDispatcher(), loopbackRedirects = redirects)
    }.graph

    @Test fun withoutAClientIdConnectAsksForOne() = runComposeUiTest {
        val stack = NavState()
        val opened = Opened()
        screen(testGraph(), opened, stack)
        onAllNodesWithText("Needs your own Client ID, made once").assertCountEquals(2)
        onNodeWithTag("tracker-id-anilist").assertDoesNotExist()
        onNodeWithTag("tracker-connect-anilist").performScrollTo().performClick()
        assertEquals(TrackerKeyRoute(TrackerService.ANILIST), stack.top)
        assertEquals(emptyList(), opened.urls)
    }

    @Test fun connectSignsInWithTheStoredClientId() = runComposeUiTest {
        val opened = Opened()
        val graph = graph(FakeLoopbackRedirects { awaitCancellation() })
        runBlocking { graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482") }
        screen(graph, opened)
        onNodeWithTag("tracker-connect-anilist").performScrollTo().performClick()
        waitUntil { opened.urls.isNotEmpty() }
        assertEquals("31482", Url(opened.urls.single()).parameters["client_id"])
        onNodeWithText("Waiting for the browser…").assertExists()
        onNodeWithText("Cancel").performClick()
        onNodeWithTag("tracker-connect-anilist").assertExists()
    }

    @Test fun aSignInThatDoesNotFinishSaysSo() = runComposeUiTest {
        val graph = graph(FakeLoopbackRedirects { null })
        runBlocking { graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482") }
        screen(graph)
        onNodeWithTag("tracker-connect-anilist").performScrollTo().performClick()
        waitUntil { onAllNodesWithText("Sign-in did not finish. Try again.").fetchSemanticsNodes().size == 1 }
    }

    @Test fun theStoredClientIdOpensItsPage() = runComposeUiTest {
        val stack = NavState()
        val graph = testGraph()
        runBlocking { graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482") }
        screen(graph, stack = stack)
        onNodeWithText("31482 · Change or remove").assertExists()
        onNodeWithTag("tracker-id-anilist").performScrollTo().performClick()
        assertEquals(TrackerKeyRoute(TrackerService.ANILIST), stack.top)
    }

    @Test fun aRevokedSignInAsksToSignInAgain() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "Ann", "id", needsLogin = true)) }
        screen(graph)
        onNodeWithText("Signed out by AniList. Connect again to keep sending changes.").assertExists()
        onNodeWithTag("tracker-connect-anilist").assertExists()
        onNodeWithTag("tracker-disconnect-anilist").assertDoesNotExist()
    }

    @Test fun aSignedOutAccountThatFailsToSignInSaysSo() = runComposeUiTest {
        val graph = graph(FakeLoopbackRedirects { null })
        runBlocking {
            graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482")
            graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "Ann", "31482", needsLogin = true))
        }
        screen(graph)
        onNodeWithTag("tracker-connect-anilist").performScrollTo().performClick()
        waitUntil { onAllNodesWithText("Sign-in did not finish. Try again.").fetchSemanticsNodes().size == 1 }
    }

    @Test fun aSignedInAccountCanBeDisconnected() = runComposeUiTest {
        val graph = testGraph()
        val pref = trackerAccountPref(TrackerService.ANILIST)
        runBlocking { graph.prefs.set(pref, TrackerAccount("t", null, 9, "Ann", "id")) }
        screen(graph)
        onNodeWithText("Signed in as Ann").assertExists()
        onNodeWithTag("tracker-disconnect-anilist").performScrollTo().performClick()
        onAllNodesWithText("Disconnect").onLast().performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(pref) } == null }
        assertNull(runBlocking { graph.prefs.prefValue(pref) })
    }
}
