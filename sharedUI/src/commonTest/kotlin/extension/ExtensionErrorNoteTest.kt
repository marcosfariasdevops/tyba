package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorDetailsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repo_unreachable
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_repos_title
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** #446: a failure in Extensions is one short line with Details and Try again; the whole text is only in Details. */
@OptIn(ExperimentalTestApi::class)
class ExtensionErrorNoteTest : UiTest() {
    private val long = "java.net.UnknownHostException: r\n" + (1..40).joinToString("\n") { "\tat some.Frame.call$it(Frame.kt:$it)" }

    @Test fun theSummaryIsTheFirstLine() {
        assertEquals("java.net.UnknownHostException: r", errorSummary(long))
        assertEquals("plain", errorSummary("\n  plain  \nmore"))
    }

    @Test fun anUnreachableRepoShowsOneShortLineAndTheTextOnlyInDetails() = runComposeUiTest(1200, 1400) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking { db.extensions().insertRepos(listOf(Repo("https://r.invalid/index.json", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="))) }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen() } } }
        onNodeWithText(runBlocking { getString(CoreRes.string.ext_repos_title) }).performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("ext-repo-error")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(runBlocking { getString(Res.string.ext_repo_unreachable) }).assertExists()
        onNodeWithTag("ext-repo-error-retry").assertExists()
        onNodeWithTag("ext-repo-error-details").performClick()
        onNodeWithTag("ext-repo-error-dialog").assertExists()
        onNodeWithTag("ext-repo-error-copy").assertExists()
    }

    @Test fun detailsHoldTheWholeTextAndTheRowOnlyItsFirstLine() = runComposeUiTest(1200, 1400) {
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { SettingsPage { ErrorNote(long, onRetry = {}) } } }
        onNodeWithText("java.net.UnknownHostException: r").assertExists()
        onAllNodes(hasText("Frame.kt:40", substring = true)).fetchSemanticsNodes().let { assertEquals(0, it.size) }
        onNodeWithTag("error-note-details").performClick()
        onNodeWithText("Frame.kt:40", substring = true).assertExists()
    }

    @Test fun anErrorShownWholeHasNoDetails() = runComposeUiTest(1200, 1400) {
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = true)) {
                ErrorDetailsButton("the lamp is out\n", "short")
                ErrorDetailsButton(long, "long")
            }
        }
        onNodeWithTag("short-details").assertDoesNotExist()
        onNodeWithTag("long-details").performClick()
        onNodeWithText("Frame.kt:40", substring = true).assertExists()
    }
}
