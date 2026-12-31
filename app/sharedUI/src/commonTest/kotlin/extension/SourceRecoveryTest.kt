package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionChallengeException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val CHALLENGE_EXT = "challenge.ext"
private const val CHALLENGE_NAME = "ChallengeExt"
private const val SECRET_URL = "https://example.org/verify?token=top-secret"
private const val WAIT_MILLIS = 10_000L
private val withWebView = """
    {"id":"$CHALLENGE_EXT","name":"$CHALLENGE_NAME","version":"1.0.0","minApi":"2.0.0","audience":"general",
     "domains":["example.org"],"capabilities":["search","webview"]}
""".trimIndent()
private val withoutWebView = """
    {"id":"$CHALLENGE_EXT","name":"$CHALLENGE_NAME","version":"1.0.0","minApi":"2.0.0","audience":"general",
     "domains":["example.org"],"capabilities":["search"]}
""".trimIndent()

/** The kinds of use noted for the extension, once they fit [ready]. */
private fun TestGraph.used(ready: (Set<ExtensionUse>) -> Boolean = { true }): Set<ExtensionUse> = runBlocking {
    withTimeout(WAIT_MILLIS) { get<ExtensionUsageRepository>().usage(CHALLENGE_EXT).map { it.hosts.keys }.first(ready) }
}

@OptIn(ExperimentalTestApi::class)
class SourceRecoveryTest : UiTest() {
    private fun recoveryTest(
        error: ExtensionChallengeException,
        manifest: String = withWebView,
        webView: FakeWebViewBackend = FakeWebViewBackend(),
        retry: () -> Unit = {},
        block: ComposeUiTest.(TestGraph) -> Unit,
    ) = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val graph = testGraph(db).apply { device.webView = webView }
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            db.extensions().upsertInstalled(InstalledExtension(CHALLENGE_EXT, LOCAL_REPO, CHALLENGE_NAME, "1.0.0", manifest, "globalThis.extension = {};", "", 0))
            graph.extensions.installed().first()
        }
        setContent { TestHost(graph) { SourceRecovery(error, retry, graph.extensions, graph.device) } }
        block(graph)
    }

    @Test
    fun verifyActionOpensExtensionUrlAndRetriesOnceOnSuccess() {
        val fake = FakeWebViewBackend(onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = false) })
        var retries = 0
        recoveryTest(
            error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.VERIFY),
            webView = fake,
            retry = { retries++ },
        ) { graph ->
            waitUntil(timeoutMillis = WAIT_MILLIS) { onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(onAllNodes(hasText("top-secret", substring = true)).fetchSemanticsNodes().isEmpty())
            onNodeWithText("Verify in browser").performClick()
            waitUntil(timeoutMillis = WAIT_MILLIS) { fake.interactiveCalls.size == 1 && retries == 1 }
            waitForIdle()
            assertEquals(1, retries)
            val call = fake.interactiveCalls.single()
            assertEquals(CHALLENGE_EXT, call.policy.extensionId)
            assertEquals(SECRET_URL, call.url)
            assertEquals(setOf(ExtensionUse.BROWSER_CHECK), graph.used { it.isNotEmpty() })
        }
    }

    @Test
    fun signInActionOpensUrlAndRetriesOnceOnSuccess() {
        val fake = FakeWebViewBackend(onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = false) })
        var retries = 0
        recoveryTest(
            error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.SIGN_IN),
            webView = fake,
            retry = { retries++ },
        ) { graph ->
            waitUntil(timeoutMillis = WAIT_MILLIS) { onAllNodesWithText("Sign in").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isEmpty())
            onNodeWithText("Sign in").performClick()
            waitUntil(timeoutMillis = WAIT_MILLIS) { fake.interactiveCalls.size == 1 && retries == 1 }
            waitForIdle()
            assertEquals(1, retries)
            val call = fake.interactiveCalls.single()
            assertEquals(CHALLENGE_EXT, call.policy.extensionId)
            assertEquals(SECRET_URL, call.url)
            assertEquals(emptySet(), graph.used())
        }
    }

    @Test
    fun cancelledVerificationDoesNotRetry() {
        val fake = FakeWebViewBackend(onOpenInteractive = { _, _, _, _, _, _ -> WebViewSessionSnapshot(cancelled = true) })
        var retries = 0
        recoveryTest(
            error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.VERIFY),
            webView = fake,
            retry = { retries++ },
        ) {
            waitUntil(timeoutMillis = WAIT_MILLIS) { onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Verify in browser").performClick()
            waitUntil(timeoutMillis = WAIT_MILLIS) { fake.interactiveCalls.size == 1 }
            waitForIdle()
            assertEquals(0, retries)
        }
    }

    @Test
    fun absentWebViewCapabilityOffersNoBrowserAction() {
        val fake = FakeWebViewBackend()
        var retries = 0
        recoveryTest(
            error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.VERIFY),
            manifest = withoutWebView,
            webView = fake,
            retry = { retries++ },
        ) {
            waitForIdle()
            onNodeWithText("Verify in browser").assertDoesNotExist()
            onNodeWithText("Sign in").assertDoesNotExist()
            onNodeWithText("Try again").assertIsEnabled().performClick()
            waitForIdle()
            assertEquals(1, retries)
            assertTrue(fake.interactiveCalls.isEmpty())
        }
    }

    @Test
    fun unavailableWebViewBackendDoesNotOfferAnEnabledAction() {
        val fake = FakeWebViewBackend(available = false)
        var retries = 0
        recoveryTest(
            error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.VERIFY),
            webView = fake,
            retry = { retries++ },
        ) {
            waitForIdle()
            if (onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isNotEmpty()) {
                onNodeWithText("Verify in browser").assertIsNotEnabled()
            }
            onNodeWithText("Try again").assertIsEnabled().performClick()
            waitForIdle()
            assertEquals(1, retries)
            assertTrue(fake.interactiveCalls.isEmpty())
        }
    }
}
