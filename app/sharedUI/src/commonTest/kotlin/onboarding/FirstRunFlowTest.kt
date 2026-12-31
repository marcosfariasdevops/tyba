package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DevicesRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_finish
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_step
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_welcome_title
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_about
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** The introduction (docs/ui.md): its steps, and when the app shows it. */
@OptIn(ExperimentalTestApi::class)
class FirstRunFlowTest : UiTest() {
    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private val steps = listOf<FirstRunStep>({ Text("one") }, { Text("two") }, { Text("three") })

    private fun ComposeUiTest.flow(events: FirstRunEvents = FirstRunEvents(onLeave = {}, onImported = {}), shell: Shell = testShell()) = setContent { TestHost(testGraph(), shell = shell) { FirstRunFlow(events, steps = steps) } }

    private fun ComposeUiTest.press(r: StringResource) {
        onNodeWithText(s(r)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.onStep(n: Int, text: String) {
        onNodeWithText(text).assertIsDisplayed()
        onNodeWithContentDescription(s(Res.string.onboarding_step, n, 3)).assertExists()
    }

    @Test fun continueGoesOnBackReturnsAndTheLastStepFinishes() = runComposeUiTest(400, 800) {
        var left = 0
        flow(FirstRunEvents(onLeave = { left++ }, onImported = {}))
        onStep(1, "one")
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).assertDoesNotExist()
        press(Res.string.onboarding_continue)
        onStep(2, "two")
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        onStep(1, "one")
        press(Res.string.onboarding_continue)
        press(Res.string.onboarding_continue)
        onStep(3, "three")
        assertEquals(0, left)
        press(Res.string.onboarding_finish)
        assertEquals(1, left)
    }

    @Test fun skipLeavesFromAnyStep() = runComposeUiTest(400, 800) {
        var left = 0
        flow(FirstRunEvents(onLeave = { left++ }, onImported = {}))
        press(Res.string.onboarding_skip)
        press(Res.string.onboarding_continue)
        press(Res.string.onboarding_skip)
        assertEquals(2, left)
    }

    @Test fun aWideWindowShowsItInAPane() = runComposeUiTest(1024, 768) {
        flow(shell = testShell(rail = true))
        onNodeWithTag("first-run-page").assertWidthIsEqualTo(720.dp)
    }

    @Test fun aNarrowWindowShowsItInFull() = runComposeUiTest(400, 800) {
        flow()
        onNodeWithTag("first-run-page").assertWidthIsEqualTo(400.dp)
    }

    @Test fun theStepStaysWhenTheWindowChangesSize() = runComposeUiTest(1024, 800) {
        val graph = testGraph()
        var shell by mutableStateOf(testShell())
        setContent { TestHost(graph, shell = shell) { FirstRunFlow(FirstRunEvents(onLeave = {}, onImported = {}), steps = steps) } }
        press(Res.string.onboarding_continue)
        onStep(2, "two")
        shell = testShell(rail = true)
        waitForIdle()
        onStep(2, "two")
        press(Res.string.onboarding_continue)
        shell = testShell()
        waitForIdle()
        onStep(3, "three")
    }

    @Test fun itComesBackAtTheStepItWasTakenAwayFrom() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        var step by mutableIntStateOf(0)
        var locked by mutableStateOf(false)
        setContent { TestHost(graph) { if (!locked) FirstRunFlow(FirstRunEvents(onLeave = {}, onImported = {}, onStep = { step = it }), step = step, steps = steps) } }
        press(Res.string.onboarding_continue)
        assertEquals(1, step)
        locked = true
        waitForIdle()
        locked = false
        waitForIdle()
        onStep(2, "two")
    }

    private fun ComposeUiTest.awaitFlow(shown: Boolean) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("first-run").fetchSemanticsNodes().isNotEmpty() == shown }

    private fun ComposeUiTest.awaitTag(tag: String) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.awaitText(r: StringResource) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(r)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun aNewLibraryStartsWithItAndSkippingLeavesTheAppReady() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestApp(graph, testPlayerUi(graph), firstRun = true) }
        awaitFlow(shown = true)
        onNodeWithText(s(Res.string.onboarding_welcome_title)).assertExists()
        press(Res.string.onboarding_skip)
        awaitText(Res.string.empty_feed_no_sources_title)
        awaitFlow(shown = false)
        assertEquals(FirstRun.SEEN, runBlocking { graph.prefs.prefValue(FirstRunPref) })
    }

    @Test fun aLibraryFromAnEarlierVersionDoesNotShowIt() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.extensions.seedOfficialRepo() }
        setContent { TestApp(graph, testPlayerUi(graph), firstRun = true) }
        awaitText(Res.string.empty_feed_no_sources_title)
        waitForIdle()
        onNodeWithTag("first-run").assertDoesNotExist()
    }

    @Test fun settingsShowsItAgain() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestApp(graph, testPlayerUi(graph)) }
        awaitText(Res.string.empty_feed_no_sources_title)
        onAllNodes(hasText(s(CoreRes.string.nav_settings)) and hasClickAction()).onFirst().performClick()
        awaitText(CoreRes.string.settings_cat_about)
        onAllNodes(hasText(s(CoreRes.string.settings_cat_about)) and hasClickAction()).onFirst().performScrollTo().performClick()
        awaitText(Setting.firstStepsIntro.title)
        onNodeWithText(s(Setting.firstStepsIntro.title)).performScrollTo().performClick()
        awaitFlow(shown = true)
        press(Res.string.onboarding_skip)
        awaitText(Res.string.empty_feed_no_sources_title)
    }

    @Test fun aTorrentAddedDuringItOpensItsPage() = runComposeUiTest(textDialogWidth, 900) {
        val magnet = "magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights.S01.1080p"
        val link = checkNotNull(torrentLink(magnet))
        val graph = testGraph(torrentEngine = FakeTorrentEngine(listOf(FakeTorrentContent(link.id, setOf(link.source), mapOf("H/Harbor.Lights.S01E01.mkv" to ByteArray(20))))))
        runBlocking { graph.prefs.setAndShow(TorrentsOnPref, true) }
        setContent { TestApp(graph, testPlayerUi(graph), torrent = TorrentRequest.Link(magnet), firstRun = true) }
        awaitFlow(shown = true)
        awaitTag("torrent-add")
        onNodeWithTag("torrent-add").performClick()
        awaitTag("detail-primary")
        awaitFlow(shown = false)
        waitForIdle()
        onNodeWithTag("detail-primary").assertExists()
        assertEquals(FirstRun.SEEN, runBlocking { graph.prefs.prefValue(FirstRunPref) })
    }

    @Test fun thePairedDevicesAskedFromTheTrayTakeItsPlace() = runComposeUiTest {
        val graph = testGraph()
        val requests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
        setContent { TestApp(graph, testPlayerUi(graph), desktop = DesktopUi(openDevices = requests), firstRun = true) }
        awaitFlow(shown = true)
        requests.tryEmit(DevicesRequest())
        awaitFlow(shown = false)
        awaitText(CoreRes.string.settings_cat_about)
    }

    @Test fun aPairingLinkIsAnsweredOverIt() = runComposeUiTest(textDialogWidth, 900) {
        val graph = testGraph()
        val links = MutableSharedFlow<PairRequest>(extraBufferCapacity = 1)
        setContent { TestApp(graph, testPlayerUi(graph), pairLinks = links, firstRun = true) }
        awaitFlow(shown = true)
        links.tryEmit(PairRequest("tyba://pair?bad", scanned = true))
        waitUntil(timeoutMillis = 15_000) { onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        onNodeWithTag("first-run").assertExists()
    }
}
