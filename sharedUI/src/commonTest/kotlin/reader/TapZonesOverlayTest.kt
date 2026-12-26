package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TapZonesOverlayTest : UiTest() {
    @Test fun theFirstReaderOnADeviceShowsTheZonesOnceAndATapClosesThem() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val hint = rememberTapZonesHint(graph.prefs, TapZones.EDGES)
                TapZonesOverlay(hint, TapZones.EDGES, ReadingMode.PAGED_LTR)
            }
        }
        onNodeWithText("Previous page").assertExists()
        onNodeWithText("Next page").assertExists()
        onNodeWithText("Show the bars").assertExists()
        waitUntil { runBlocking { graph.prefs.pref(TapZonesSeenPref).first() } }
        onNodeWithTag("tap-zones-overlay").performClick()
        waitUntil { onAllNodesWithTag("tap-zones-overlay").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun aDeviceThatHasSeenThemShowsNothingUntilAsked() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.setAndShow(TapZonesSeenPref, true) }
        setContent {
            TestHost(graph) {
                val hint = rememberTapZonesHint(graph.prefs, TapZones.KINDLE)
                TapZonesOverlay(hint, TapZones.KINDLE, ReadingMode.PAGED_RTL)
                Button(hint::show) { Text("again") }
            }
        }
        onNodeWithTag("tap-zones-overlay").assertDoesNotExist()
        onNodeWithText("again").performClick()
        onNodeWithTag("tap-zones-overlay").assertExists()
        onNodeWithText("Next page").assertExists()
    }

    @Test fun offHasNothingToShowOnTheFirstOpenAndStaysUnseen() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                TapZonesOverlay(rememberTapZonesHint(graph.prefs, TapZones.OFF), TapZones.OFF, ReadingMode.PAGED_LTR)
            }
        }
        onNodeWithTag("tap-zones-overlay").assertDoesNotExist()
        assertEquals(false, runBlocking { graph.prefs.pref(TapZonesSeenPref).first() })
    }
}
