package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonImportResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SAMPLE_MIHON_INDEX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.tachibk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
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
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val MS_BUNDLE = """globalThis.extension = { async resolveUrl(url) {
  const m = /mangasite\.test\/manga\/(\w+)/.exec(url);
  return m ? { kind: "series", id: m[1] } : null; } };"""

@OptIn(ExperimentalTestApi::class)
class MihonImportScreenTest : UiTest() {
    // why: the fake extension MihonImportTest installs, as a local one so it needs no signing key
    private val manifest = Json.encodeToString(Manifest("ms.ext", "Manga Site", "1.0.0", "2.0.0", listOf("mangasite.test"), setOf(Capability.DETAIL), audience = Audience.GENERAL))
    private lateinit var db: TybaDatabase

    private fun seededGraph(): TestGraph {
        val http = HttpClient(
            MockEngine { req ->
                if (req.url.toString() == "https://repo.example.test/index.min.json") respond(SAMPLE_MIHON_INDEX) else respond("", HttpStatusCode.NotFound)
            },
        ) { expectSuccess = true }
        db = testDatabase()
        val l = testFixture(db) { d, clock -> coreTestGraph(http = http, db = d, clock = clock) }.graph
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension("ms.ext", LOCAL_REPO, "Manga Site", "1.0.0", manifest, MS_BUNDLE, "", 10L))
        }
        return l
    }

    @Test fun mappingTheSampleBackupImportsOnlyWhatHasASource() = runComposeUiTest(900, 1200) {
        val l = seededGraph()
        val preview = runBlocking { l.backup.previewMihon(sampleMihonBackup()) }
        var done: Pair<MihonImportResult, Int>? = null
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportScreen(preview, {}, { r, n -> done = r to n }, remember { testMihonImportViewModel(l) }) } }
        waitFor { onAllNodes(hasTestTag("mihon-source-1001")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("mihon-source-1001").assertTextContains("Matched by name", substring = true)
        onNodeWithTag("mihon-fetch").performClick()
        waitFor { runCatching { onNodeWithTag("mihon-source-1001").assertTextContains("Matched by address", substring = true) }.isSuccess }
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-category-3"))
        onNodeWithTag("mihon-category-3-menu").performClick()
        onNodeWithTag("mihon-category-3-status-PAUSED").performClick()
        onNodeWithTag("mihon-category-3-menu").assertTextContains("On hold")
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-follow"))
        onNodeWithTag("mihon-follow").performClick()
        onNodeWithTag("mihon-list").performScrollToNode(hasText("Gamma · Gone Site"))
        onNode(hasText("Gamma · Gone Site")).assertExists()
        onNodeWithTag("mihon-import").performClick()
        waitFor { done != null }
        assertEquals(1, done?.first?.added)
        assertEquals(0, done?.second)
        assertEquals(0, runBlocking { db.subscriptions().list().size })
        assertNotNull(runBlocking { db.tracked().get("ms.ext", "alpha") })
    }

    @Test fun aBackupWithNoMatchedSourceIsImportedAndItsWorksWait() = runComposeUiTest(900, 1200) {
        val l = testGraph()
        val preview = runBlocking { l.backup.previewMihon(sampleMihonBackup()) }
        var done: MihonImportResult? = null
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportScreen(preview, {}, { r, _ -> done = r }, remember { testMihonImportViewModel(l) }) } }
        waitFor { onAllNodes(hasTestTag("mihon-source-1001")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("mihon-source-1001").assertTextContains("its works wait in To link", substring = true)
        onNodeWithTag("mihon-import").performClick()
        waitFor { done != null }
        assertEquals(listOf(0, 3), done?.run { listOf(added, notImported.size) })
        assertEquals(setOf("Alpha", "Beta", "Gamma"), runBlocking { l.db.pendingWorks().listAll().map { it.title }.toSet() })
    }

    @Test fun aniyomiIsNamedAndItsCategoriesHaveTheWordsOfVideo() = runComposeUiTest(900, 1200) {
        val l = seededGraph()
        val bytes = tachibk {
            message(3) {
                varint(1, 7)
                string(2, "/anime/a")
                string(3, "Show")
                varint(17, 1)
            }
            message(4) {
                string(1, "Seasonal")
                varint(2, 1)
            }
        }
        val preview = runBlocking { l.backup.previewMihon(bytes) }
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportScreen(preview, {}, { _, _ -> }, remember { testMihonImportViewModel(l) }) } }
        waitFor { onAllNodes(hasTestTag("mihon-category-0")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Import from Aniyomi")).assertExists()
        onNodeWithTag("mihon-category-0-menu").performClick()
        onNodeWithTag("mihon-category-0-status-CURRENT").assertTextContains("Watching")
    }

    @Test fun aRepoThatIsNotATybaRepoIsRefusedAndUnticked() = runComposeUiTest(900, 1200) {
        val l = seededGraph()
        val preview = runBlocking { l.backup.previewMihon(sampleMihonBackup()) }
        setContent { TestHost(l, shell = testShell(expanded = true)) { MihonImportScreen(preview, {}, { _, _ -> }, remember { testMihonImportViewModel(l) }) } }
        waitFor { onAllNodes(hasTestTag("mihon-source-1001")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("mihon-list").performScrollToNode(hasTestTag("mihon-repo-0"))
        onNodeWithTag("mihon-repo-0").performClick()
        waitFor { onAllNodes(hasText("Not a Tyba repository")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasText("Not a Tyba repository")).fetchSemanticsNodes().isNotEmpty())
    }
}
