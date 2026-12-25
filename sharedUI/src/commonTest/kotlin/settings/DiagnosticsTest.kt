package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_count
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_clear
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_empty
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_mark
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_native_tracking
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_native_tracking_restart
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.memory_now_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiagnosticsTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }
    private val dir = createTempDirectory("diagnostics").toFile()
    private val memory = Diagnostics.open(dir.toOkioPath()) { mapOf("render" to "SOFTWARE_FAST", "native memory tracking" to "off") }

    @AfterTest fun reset() {
        Diagnostics.memory = null
        Diagnostics.nativeTrackingRequested = false
        CrashReports.store = null
        CrashReports.errors = null
    }

    @Test fun diagnosticsListsCrashReportsAndMemoryWithWhatIsInUseNow() = runComposeUiTest {
        CrashReports.open(dir.toOkioPath()) { CrashEnvironment("1", "Linux", "pc") }.record("main", RuntimeException("x"))
        memory.add(mapOf("rss" to 812 * 1024L))
        val graph = testGraph()
        setContent { TestHost(graph) { DiagnosticsPage(graph.ioDispatcher) {} } }
        onNodeWithText(str(SettingsRes.string.crash_reports_count, 1)).assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.memory_now_hint, "812")).performClick()
        onNodeWithText("812 MB").assertIsDisplayed()
    }

    @Test fun diagnosticsCountsCrashReportsOnTheIoDispatcher() = runComposeUiTest {
        CrashReports.open(dir.toOkioPath()) { CrashEnvironment("1", "Linux", "pc") }.record("main", RuntimeException("x"))
        val io = HeldDispatcher()
        setContent { TestHost(testGraph()) { DiagnosticsPage(io) {} } }
        onNodeWithText(str(SettingsRes.string.crash_reports_count, 1)).assertDoesNotExist()
        onNodeWithText(str(SettingsRes.string.crash_reports_empty)).assertDoesNotExist()
        release(io)
        onNodeWithText(str(SettingsRes.string.crash_reports_count, 1)).assertIsDisplayed()
    }

    @Test fun memoryShowsMarkersAndTheSetupAndAddsAMarker() = runComposeUiTest {
        memory.add(mapOf("rss" to 500 * 1024L, "heap" to 60 * 1024L, "heap-max" to 768 * 1024L, "threads" to 100L))
        Diagnostics.mark("playback opened")
        val graph = testGraph()
        setContent { TestHost(graph) { MemoryPage(graph.ioDispatcher) {} } }
        onNodeWithText("playback opened", substring = true).assertIsDisplayed()
        onNodeWithText("render: SOFTWARE_FAST", substring = true).assertExists()
        onNodeWithText("60 / 768 MB").assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.memory_mark)).performClick()
        waitForIdle()
        assertTrue(memory.entries().any { it is HistoryEntry.Event && it.text == "user marker" })
        onNodeWithText("user marker", substring = true).assertExists()
    }

    @Test fun theNativeTrackingSwitchLeavesTheFlagForTheLauncherAndSaysItWaitsForARestart() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { MemoryPage(graph.ioDispatcher) {} } }
        onNodeWithText(str(SettingsRes.string.memory_native_tracking)).performClick()
        assertTrue(Diagnostics.nativeTrackingRequested)
        assertTrue(dir.resolve("native-tracking").exists())
        onNodeWithText(str(SettingsRes.string.memory_native_tracking_restart)).assertExists()
    }

    @Test fun clearingAsksFirstThenEmptiesTheHistory() = runComposeUiTest {
        memory.add(mapOf("rss" to 1024L))
        val graph = testGraph()
        setContent { TestHost(graph) { MemoryPage(graph.ioDispatcher) {} } }
        onNodeWithText(str(SettingsRes.string.memory_clear)).performClick()
        onAllNodesWithText(str(SettingsRes.string.memory_clear)).onLast().performClick()
        waitForIdle()
        assertTrue(memory.entries().isEmpty())
        onNodeWithText(str(SettingsRes.string.memory_empty)).assertIsDisplayed()
    }
}
