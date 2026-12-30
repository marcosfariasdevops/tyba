package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_unknown_type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KindCount
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Importing another app's file (docs/backup.md), from the picked file to its report. */
@OptIn(ExperimentalTestApi::class)
class ForeignImportScreenTest : UiTest() {
    private val reports = mutableListOf<ImportReport>()
    private var extensionsAsked = 0
    private var toLinkAsked = 0

    /** The page's part of the import, with the file [name] picked at once. */
    private fun ComposeUiTest.pick(name: String, content: String, answer: suspend (Int) -> ForeignReport = { WaitingReport }) {
        val graph = testGraph()
        val scripted = ScriptedImports(graph.get<ForeignImports>(), answer)
        val model = testSettingsModel(graph)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                val imports = rememberFileImports(model) { reports += it }
                DisposableEffect(Unit) {
                    imports.open(name) { content.encodeToByteArray() }
                    onDispose {}
                }
                ForeignImportScreen(imports, onFindExtensions = { extensionsAsked++ }, onOpenToLink = { toLinkAsked++ }, viewModel = remember { ForeignImportViewModel(scripted, flowOf(ToLinkCount(total = 148, found = 96))) })
            }
        }
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun aFileIsPreviewedImportedAndReported() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE)
        waitFor { shows("foreign-import-go") }
        assertEquals(emptyList(), reports.toList(), "nothing is imported before the user says so")
        onNodeWithText("Import from NewPipe").assertExists()
        onNodeWithTag("foreign-kind-SUBSCRIPTIONS").assertIsOn()
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("foreign-import-done") }
        onNodeWithText("media.test").assertExists()
        onNodeWithTag("foreign-import-list").assertExists()
        onNode(hasText("Waiting channel")).performScrollTo().assertExists()
        waitFor { reports.isNotEmpty() }
        assertEquals(ImportKind.APP, reports.single().brought)
        assertTrue(reports.single().read, "the report on screen already says it")
    }

    @Test fun theReportNamesTheQueue() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE) { WholeReport.copy(counts = mapOf(ForeignKind.QUEUE to KindCount(imported = 2))) }
        waitFor { shows("foreign-import-go") }
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("foreign-import-done") }
        onNodeWithText("Queue").assertExists()
        onNodeWithText("2 imported").assertExists()
    }

    @Test fun theReportLeadsToTheWorksThatWaitForASource() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE) { WholeReport.copy(counts = mapOf(ForeignKind.SERIES to KindCount(merged = 6, toLink = 102), ForeignKind.COMICS to KindCount(merged = 2, toLink = 46))) }
        waitFor { shows("foreign-import-go") }
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("to-link-open") }
        onNodeWithText("6 already here · 102 to link").assertExists()
        onNodeWithText("2 already here · 46 to link").assertExists()
        onNodeWithText("148 works have no source yet.", substring = true).assertExists()
        onNodeWithText("96 were found in your extensions.", substring = true).assertExists()
        waitFor { reports.isNotEmpty() }
        assertEquals(ImportKind.APP, reports.single().brought)
        assertEquals("Imported 0, already here 8, not imported 0, 148 to link", reports.single().words)
        onNodeWithTag("to-link-open").performScrollTo().performClick()
        assertEquals(1, toLinkAsked)
        waitFor { !shows("foreign-import-done") }
    }

    @Test fun aReportWithNothingToLinkSaysNothingOfIt() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE) { WholeReport }
        waitFor { shows("foreign-import-go") }
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("foreign-import-done") }
        assertEquals(false, shows("to-link-open"))
    }

    @Test fun aKindCanBeLeftOut() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE)
        waitFor { shows("foreign-import-go") }
        onNodeWithTag("foreign-kind-SUBSCRIPTIONS").performClick()
        onNodeWithTag("foreign-kind-SUBSCRIPTIONS").assertIsOff()
        onNodeWithTag("foreign-import-go").assertIsNotEnabled()
    }

    @Test fun whatWaitsStaysOnThePageAndCanBeTriedAgain() = runComposeUiTest(900, 1200) {
        pick("newpipe.json", NEWPIPE_FILE) { n -> if (n == 1) WaitingReport else WholeReport }
        waitFor { shows("foreign-import-go") }
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("foreign-import-find") }
        onNodeWithTag("foreign-import-find").performScrollTo().performClick()
        assertEquals(1, extensionsAsked)
        waitFor { shows("foreign-import-waiting") }
        onNodeWithTag("foreign-import-report").performClick()
        waitFor { shows("foreign-import-retry") }
        onNodeWithTag("foreign-import-retry").performScrollTo().performClick()
        waitFor { !shows("foreign-import-retry") }
        onNodeWithTag("foreign-import-done").performClick()
        waitFor { !shows("foreign-import-done") }
        assertEquals(false, shows("foreign-import-waiting"))
    }

    @Test fun aFileOfNoKnownAppOnlySaysSo() = runComposeUiTest(900, 1200) {
        pick("notes.txt", "hello")
        waitFor { reports.isNotEmpty() }
        assertEquals(runBlocking { getString(SettingsRes.string.data_unknown_type) }, reports.single().words)
        assertNull(reports.single().brought)
        assertEquals(false, reports.single().read)
    }
}
