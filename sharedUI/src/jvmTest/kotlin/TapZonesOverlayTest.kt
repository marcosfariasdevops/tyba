package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZones
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.TapZonesOverlay
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.rememberTapZonesHint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TapZonesOverlayTest {
    @Test fun theFirstReaderOnADeviceShowsTheZonesOnceAndATapClosesThem() = runComposeUiTest {
        val library = testLibrary()
        setContent {
            TestHost(library) {
                val hint = rememberTapZonesHint(library, TapZones.EDGES)
                TapZonesOverlay(hint, TapZones.EDGES, ReadingMode.PAGED_LTR)
            }
        }
        onNodeWithText("Previous page").assertExists()
        onNodeWithText("Next page").assertExists()
        onNodeWithText("Show the bars").assertExists()
        waitUntil { runBlocking { library.pref(TapZonesSeenPref).first() } }
        onNodeWithTag("tap-zones-overlay").performClick()
        waitUntil { onAllNodesWithTag("tap-zones-overlay").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun aDeviceThatHasSeenThemShowsNothingUntilAsked() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(TapZonesSeenPref, true) }
        setContent {
            TestHost(library) {
                val hint = rememberTapZonesHint(library, TapZones.KINDLE)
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
        val library = testLibrary()
        setContent {
            TestHost(library) {
                TapZonesOverlay(rememberTapZonesHint(library, TapZones.OFF), TapZones.OFF, ReadingMode.PAGED_LTR)
            }
        }
        onNodeWithTag("tap-zones-overlay").assertDoesNotExist()
        assertEquals(false, runBlocking { library.pref(TapZonesSeenPref).first() })
    }
}
