package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import coil3.BitmapImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.network.ConnectivityChecker
import coil3.network.NetworkFetcher
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionChallengeException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionImageId
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionSessionHeaders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SessionSafeNetworkClient
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceRecovery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.addPlatformDecoders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.extensionSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.fixture
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CHALLENGE_EXT = "challenge.ext"
private const val OTHER_EXT = "other.ext"
private const val SECRET_URL = "https://example.org/verify?token=top-secret"
private const val IMAGE_URL = "https://example.org/c1/1.png"
private const val COOKIE_NAME = "sid"
private const val COOKIE_VALUE = "session-1373"
private const val USER_AGENT = "TybaTest/1373"
private const val WAIT_MILLIS = 10_000L
private val context = PlatformContext.INSTANCE

private fun manifest(id: String, name: String) = """
    {"id":"$id","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general",
     "domains":["example.org"],"capabilities":["search","webview"]}
""".trimIndent()

private fun imageRequest(url: String, source: String): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .extensionSource(source, url)
    .build()

private fun ImageRequest.header(name: String): List<String>? = httpHeaders.asMap().entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

@OptIn(ExperimentalTestApi::class, ExperimentalCoilApi::class)
class SourceRecoveryImageSessionTest : UiTest() {
    @Test
    fun verificationCompletesSessionForOwnedImageAndKeepsAnotherOwnerIsolated() = runComposeUiTest(400, 800) {
        val db = testDatabase()
        val fake = FakeWebViewBackend(
            onOpenInteractive = { _, _, _, _, _, _ ->
                WebViewSessionSnapshot(
                    cookies = listOf(WebViewCookie(COOKIE_NAME, COOKIE_VALUE, "example.org")),
                    userAgent = USER_AGENT,
                    cancelled = false,
                )
            },
        )
        val graph = testGraph(db).apply { device.webView = fake }
        runBlocking {
            db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            for ((id, name) in listOf(CHALLENGE_EXT to "ChallengeExt", OTHER_EXT to "OtherExt")) {
                db.extensions().upsertInstalled(
                    InstalledExtension(id, LOCAL_REPO, name, "1.0.0", manifest(id, name), "globalThis.extension = {};", "", 0),
                )
            }
            graph.extensions.installed().first()
            assertFalse(graph.extensions.observeWebViewSession(CHALLENGE_EXT).first().hasData)
            assertEquals(emptyMap(), graph.extensions.webViewSessionHeaders(CHALLENGE_EXT, listOf(IMAGE_URL)))
        }
        val captured = CopyOnWriteArrayList<ImageRequest>()
        val http = HttpClient(
            MockEngine { req ->
                val authenticated = req.url.toString() == IMAGE_URL &&
                    req.headers[HttpHeaders.Cookie] == "$COOKIE_NAME=$COOKIE_VALUE" &&
                    req.headers[HttpHeaders.UserAgent] == USER_AGENT
                if (authenticated) {
                    respond(fixture("still.gif"), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/gif"))
                } else {
                    respond("", HttpStatusCode.Unauthorized)
                }
            },
        )
        val lookup: suspend (String, String, Collection<String>) -> Map<String, String> = { id, url, existing ->
            graph.extensions.webViewSessionHeaders(id, listOf(url), existing)
        }
        val scope = CoroutineScope(SupervisorJob())
        val loader = ImageLoader.Builder(context).components {
            add(ExtensionSessionHeaders(lookup))
            add(
                object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                        captured += chain.request
                        return chain.proceed()
                    }
                },
            )
            add(
                NetworkFetcher.Factory(
                    networkClient = { SessionSafeNetworkClient(http, lookup) },
                    connectivityChecker = { ConnectivityChecker.ONLINE },
                ),
            )
            addPlatformDecoders(scope)
        }.memoryCache(null)
            .diskCache(null)
            .build()
        val issued = CompletableDeferred<ImageResult>()
        var retries = 0
        try {
            setContent {
                TestHost(graph) {
                    SourceRecovery(
                        error = ExtensionChallengeException(CHALLENGE_EXT, SECRET_URL, ChallengeKind.VERIFY),
                        retry = {
                            retries++
                            scope.launch {
                                try {
                                    issued.complete(loader.execute(imageRequest(IMAGE_URL, CHALLENGE_EXT)))
                                } catch (t: Throwable) {
                                    issued.completeExceptionally(t)
                                }
                            }
                        },
                        extensions = graph.extensions,
                        device = graph.device,
                    )
                }
            }
            waitUntil(timeoutMillis = WAIT_MILLIS) { onAllNodesWithText("Verify in browser").fetchSemanticsNodes().isNotEmpty() }
            assertTrue(fake.interactiveCalls.isEmpty())
            val initial = loader.execute(imageRequest(IMAGE_URL, CHALLENGE_EXT))
            assertIs<ErrorResult>(initial)
            val before = captured.single()
            assertNull(before.header("Cookie"))
            assertNull(before.header("User-Agent"))
            captured.clear()
            assertEquals(emptyMap(), runBlocking { graph.extensions.webViewSessionHeaders(CHALLENGE_EXT, listOf(IMAGE_URL)) })

            onNodeWithText("Verify in browser").performClick()
            waitUntil(timeoutMillis = WAIT_MILLIS) { fake.interactiveCalls.isNotEmpty() && retries >= 1 && issued.isCompleted }
            val retried = assertIs<SuccessResult>(issued.await())
            val image = assertIs<BitmapImage>(retried.image)
            assertEquals(8, image.width)
            assertEquals(8, image.height)
            waitForIdle()

            assertEquals(1, retries)
            assertEquals(1, fake.interactiveCalls.size)
            val call = fake.interactiveCalls.single()
            assertEquals(CHALLENGE_EXT, call.policy.extensionId)
            assertEquals(SECRET_URL, call.url)
            val owned = captured.single()
            assertEquals(IMAGE_URL, owned.data)
            assertEquals(CHALLENGE_EXT, owned.getExtra(ExtensionImageId))
            assertEquals(listOf("$COOKIE_NAME=$COOKIE_VALUE"), owned.header("Cookie"))
            assertEquals(listOf(USER_AGENT), owned.header("User-Agent"))

            val other = loader.execute(imageRequest(IMAGE_URL, OTHER_EXT))
            assertIs<ErrorResult>(other)
            assertEquals(2, captured.size)
            val otherRequest = captured.last()
            assertEquals(OTHER_EXT, otherRequest.getExtra(ExtensionImageId))
            assertNull(otherRequest.header("Cookie"))
            assertNull(otherRequest.header("User-Agent"))
        } finally {
            scope.cancel()
            loader.shutdown()
            http.close()
        }
    }
}
