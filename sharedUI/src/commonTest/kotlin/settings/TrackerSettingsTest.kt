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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TrackerSettingsTest : UiTest() {
    private class Opened : UriHandler {
        val urls = mutableListOf<String>()
        override fun openUri(uri: String) {
            urls += uri
        }
    }

    private fun ComposeUiTest.screen(config: TrackerConfig?, opened: Opened, graph: TestGraph) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) {
            CompositionLocalProvider(LocalUriHandler provides opened) {
                SettingsScreen(SettingsSection.TRACKERS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), settingsViewModel = remember { testSettingsViewModel(graph, trackers = config ?: TrackerConfig(emptyMap(), loopback = false)) })
            }
        }
    }

    @Test fun withNoConfigTheServicesAreNotAvailable() = runComposeUiTest {
        screen(null, Opened(), testGraph())
        onAllNodesWithText("Not available in this build").assertCountEquals(2)
        onNodeWithTag("tracker-connect-anilist").assertDoesNotExist()
        onNodeWithTag("tracker-connect-mal").assertDoesNotExist()
    }

    @Test fun connectOpensTheAuthorizePage() = runComposeUiTest {
        val opened = Opened()
        screen(TrackerConfig(mapOf(TrackerService.ANILIST to TrackerClient("id", TrackerRedirects.ANILIST_ANDROID)), loopback = false), opened, testGraph())
        onNodeWithTag("tracker-connect-anilist").performScrollTo().performClick()
        assertTrue(opened.urls.single().startsWith("https://anilist.co/api/v2/oauth/authorize"))
        onNodeWithTag("tracker-connect-mal").assertDoesNotExist()
    }

    @Test fun aRevokedSignInAsksToSignInAgain() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "Ann", "id", needsLogin = true)) }
        screen(TrackerConfig(mapOf(TrackerService.ANILIST to TrackerClient("id", TrackerRedirects.ANILIST_ANDROID)), loopback = false), Opened(), graph)
        onNodeWithText("Signed out by AniList. Connect again to keep sending changes.").assertExists()
        onNodeWithTag("tracker-connect-anilist").assertExists()
        onNodeWithTag("tracker-disconnect-anilist").assertDoesNotExist()
    }

    @Test fun aSignedInAccountCanBeDisconnected() = runComposeUiTest {
        val graph = testGraph()
        val pref = trackerAccountPref(TrackerService.ANILIST)
        runBlocking { graph.prefs.set(pref, TrackerAccount("t", null, 9, "Ann", "id")) }
        screen(null, Opened(), graph)
        onNodeWithText("Signed in as Ann").assertExists()
        onNodeWithTag("tracker-disconnect-anilist").performScrollTo().performClick()
        onAllNodesWithText("Disconnect").onLast().performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(pref) } == null }
        assertNull(runBlocking { graph.prefs.prefValue(pref) })
    }
}
