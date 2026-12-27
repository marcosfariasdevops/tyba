package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_none_offered
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.compose.resources.getString
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** Add extension shows each repo's offers as it answers, and no later answer moves the rows that show (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class ExtensionRepoOffersUiTest : UiTest() {
    private val key = Base64.encode(ByteArray(32) { 1 })

    private fun index(name: String) = """{"publicKey":"$key","extensions":[{"id":"$name","name":"$name","version":"1.0.0","manifest":"m.json","bundle":"b.js","signature":"sig"}]}"""

    @Test fun aLiveReposOffersShowWhileAnEarlierOneHangsAndStayPutWhenItAnswers() = checkLateAnswer(fails = false)

    @Test fun aRowStaysPutWhenAnEarlierRepoFailsLate() = checkLateAnswer(fails = true)

    private fun checkLateAnswer(fails: Boolean) = runComposeUiTest {
        val slow = CompletableDeferred<Unit>()
        val client = HttpClient(
            MockEngine { request ->
                val late = request.url.host == "slow.test"
                if (late) slow.await()
                if (late && fails) respondError(HttpStatusCode.InternalServerError) else respond(index(if (late) "Slow source" else "Live source"))
            },
        ) { expectSuccess = true }
        val db = testDatabase()
        val lib = testFixture(db, newGraph = { d, clock -> coreTestGraph(db = d, clock = clock, http = client, defaultDispatcher = UnconfinedTestDispatcher()) }).graph
        runBlocking { db.extensions().insertRepos(listOf(Repo("https://slow.test/index.json", key, 1), Repo("https://live.test/index.json", key, 2))) }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsPage { ExtensionSettingsScreen(SettingsSection.AVAILABLE) } } }

        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText("Live source").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Slow source").assertDoesNotExist()
        onNodeWithText(runBlocking { getString(Res.string.ext_none_offered) }).assertDoesNotExist()
        waitForIdle()
        val top = onNodeWithText("Live source").getUnclippedBoundsInRoot().top

        slow.complete(Unit)
        val late = { if (fails) onAllNodesWithTag("ext-repo-error") else onAllNodesWithText("Slow source") }
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { late().fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        assertEquals(top, onNodeWithText("Live source").getUnclippedBoundsInRoot().top)
    }
}
