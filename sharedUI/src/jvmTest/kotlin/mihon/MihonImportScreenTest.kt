package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SAMPLE_MIHON_INDEX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testMihonImportViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary as coreTestLibrary

private const val MS_BUNDLE = """globalThis.extension = { async resolveUrl(url) {
  const m = /mangasite\.test\/manga\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertIdle(condition: () -> Boolean) {
    waitForIdle()
    check(condition()) { "condition not met" }
}

@OptIn(ExperimentalTestApi::class)
class MihonImportScreenTest {
    // why: the fake extension MihonImportTest installs, as a local one so it needs no signing key
    private val manifest = Json.encodeToString(Manifest("ms.ext", "Manga Site", "1.0.0", "2.0.0", listOf("mangasite.test"), setOf(Capability.DETAIL), audience = Audience.GENERAL))
    private lateinit var db: TybaDatabase

    private fun library(): Library {
        val http = HttpClient(
            MockEngine { req ->
                if (req.url.toString() == "https://repo.example.test/index.min.json") respond(SAMPLE_MIHON_INDEX) else respond("", HttpStatusCode.NotFound)
            },
        ) { expectSuccess = true }
        db = testDatabase()
        val l = testFixture(db) { d, clock -> coreTestLibrary(http = http, db = d, clock = clock) }.library
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension("ms.ext", LOCAL_REPO, "Manga Site", "1.0.0", manifest, MS_BUNDLE, "", 10L))
        }
        return l
    }

    @Test fun mappingTheSampleBackupImportsOnlyWhatHasASource() = runDesktopComposeUiTest(900, 1200) {
        val l = library()
        val preview = runBlocking { l.backup.previewMihon(sampleMihonBackup()) }
        var done: Pair<MihonImportResult, Int>? = null
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportDialog(preview, {}, { r, n -> done = r to n }, remember { testMihonImportViewModel(l) }) } }
        assertIdle { onAllNodes(hasTestTag("mihon-source-1001")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("mihon-source-1001").assertTextContains("Matched by name", substring = true)
        onNodeWithTag("mihon-fetch").performClick()
        assertIdle { runCatching { onNodeWithTag("mihon-source-1001").assertTextContains("Matched by address", substring = true) }.isSuccess }
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-category-3"))
        onNodeWithTag("mihon-category-3-menu").performClick()
        onNodeWithTag("mihon-category-3-status-PAUSED").performClick()
        onNodeWithTag("mihon-category-3-menu").assertTextContains("On hold")
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-follow"))
        onNodeWithTag("mihon-follow").performClick()
        onNodeWithTag("mihon-list").performScrollToNode(hasText("Gamma · Gone Site"))
        onNode(hasText("Gamma · Gone Site")).assertExists()
        onNodeWithTag("mihon-import").performClick()
        assertIdle { done != null }
        assertEquals(1, done?.first?.added)
        assertEquals(0, done?.second)
        assertEquals(0, runBlocking { db.subscriptions().list().size })
        assertNotNull(runBlocking { db.tracked().get("ms.ext", "alpha") })
    }

    @Test fun aRepoThatIsNotATybaRepoIsRefusedAndUnticked() = runDesktopComposeUiTest(900, 1200) {
        val l = library()
        val preview = runBlocking { l.backup.previewMihon(sampleMihonBackup()) }
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportDialog(preview, {}, { _, _ -> }, remember { testMihonImportViewModel(l) }) } }
        assertIdle { onAllNodes(hasTestTag("mihon-source-1001")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-repo-0"))
        onNodeWithTag("mihon-repo-0").performClick()
        assertIdle { onAllNodes(hasText("Not a Tyba repository")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasText("Not a Tyba repository")).fetchSemanticsNodes().isNotEmpty())
    }
}
