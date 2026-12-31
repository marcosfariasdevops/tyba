package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ReadLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.TrackerLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.FakeLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val ANIME = """{"data":{"MediaListCollection":{"hasNextChunk":false,"lists":[{"entries":[{"mediaId":21,"status":"COMPLETED","score":80,"progress":12,"media":{"title":{"romaji":"Harbor"},"episodes":12}}]}]}}}"""

/** Importing the lists of a tracking service (docs/backup.md), from the choice to the preview of what was read. */
@OptIn(ExperimentalTestApi::class)
class TrackerImportScreenTest : UiTest() {
    private val files = mutableListOf<Unit>()
    private val ids = mutableListOf<TrackerService>()
    private val opened = mutableListOf<String>()

    /** Answers each reading with the next of [answers], and says what it read on the way. */
    private class ScriptedLists(private vararg val answers: suspend () -> ReadLists) : TrackerLists {
        val asked = mutableListOf<TrackerService>()

        override suspend fun read(service: TrackerService, onRead: (ForeignKind, Int) -> Unit): ReadLists {
            asked += service
            onRead(ForeignKind.SERIES, 150)
            return answers[asked.size - 1]()
        }
    }

    private fun signedIn(graph: TestGraph, service: TrackerService, user: String = "marina") = runBlocking { graph.prefs.set(trackerAccountPref(service), TrackerAccount("t", null, Long.MAX_VALUE, user, "31482")) }

    /** Whether another page is over the one with the dialog. */
    private var covered by mutableStateOf(false)

    /** The dialog, open on the choice, with the import of what it reads under it. */
    private fun ComposeUiTest.dialog(graph: TestGraph, lists: TrackerLists): TrackerImportViewModel {
        val model = testSettingsModel(graph)
        val viewModel = TrackerImportViewModel(lists, graph.prefs, graph.trackerSignIns)
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                CompositionLocalProvider(LocalUriHandler provides browser) {
                    val imports = rememberFileImports(model) {}
                    SideEffect(Unit) { imports.askLists() }
                    ForeignImportScreen(imports, viewModel = remember { ForeignImportViewModel(graph.get<ForeignImports>()) })
                    if (!covered) TrackerImportScreen(imports, { files += Unit }, { ids += it }, viewModel)
                }
            }
        }
        waitFor { shows("lists-account-anilist") }
        return viewModel
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theListsOfAnAccountAreReadPreviewedAndImported() = runComposeUiTest(900, 1200) {
        val graph = testFixture { d, clock ->
            coreTestGraph(
                db = d,
                clock = clock,
                http = HttpClient(
                    MockEngine { req ->
                        val body = req.body.toByteArray().decodeToString()
                        respond(
                            when {
                                "Viewer" in body -> """{"data":{"Viewer":{"id":5}}}"""
                                "\"ANIME\"" in body -> ANIME
                                else -> """{"data":{"MediaListCollection":{"lists":[]}}}"""
                            },
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    },
                ),
            )
        }.graph
        signedIn(graph, TrackerService.ANILIST)
        dialog(graph, graph.get())
        waitFor { onAllNodesWithTag("lists-account-anilist").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Signed in as marina").assertExists()
        onNodeWithTag("lists-account-anilist").performClick()
        waitFor { shows("foreign-import-go") }
        onNodeWithText("Import from AniList").assertExists()
        onNodeWithText("From the account of marina").assertExists()
        onNodeWithText("1 work").assertExists()
        onNodeWithText("What comes with each work").assertExists()
        onNodeWithTag("foreign-kind-SERIES").assertIsOn()
        onNodeWithTag("foreign-import-go").performClick()
        waitFor { shows("foreign-import-done") }
        onNodeWithText("1 to link").assertExists()
        assertEquals(1, runBlocking { graph.db.pendingWorks().listAll().size })
    }

    @Test fun onlyAServiceWhoseFileIsKnownOffersOne() = runComposeUiTest(900, 1200) {
        dialog(testGraph(), ScriptedLists())
        assertEquals(false, shows("lists-file-anilist"))
        onNodeWithTag("lists-file-mal").performScrollTo().performClick()
        assertEquals(1, files.size)
        waitFor { !shows("lists-import-dialog") }
    }

    @Test fun aReadingShowsHowMuchItReadAndCanBeCancelled() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        signedIn(graph, TrackerService.ANILIST)
        dialog(graph, ScriptedLists({ awaitCancellation() }))
        onNodeWithTag("lists-account-anilist").performClick()
        waitFor { shows("lists-import-cancel") }
        onNodeWithText("Reading the lists of marina. Nothing is added yet.").assertExists()
        waitFor { onAllNodesWithTag("lists-import-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("150 works").assertExists()
        onNodeWithText("Next").assertExists()
        onNodeWithTag("lists-import-cancel").performClick()
        waitFor { !shows("lists-import-dialog") }
        assertEquals(false, shows("foreign-import-dialog"))
    }

    @Test fun withoutAClientIdConnectingLeadsToItsPageAndTheImportGoesOnAfterTheSignIn() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        val lists = ScriptedLists({ ReadLists.Ready(graph.newPipePreview()) })
        dialog(graph, lists)
        onNodeWithTag("lists-account-mal").performScrollTo().performClick()
        waitFor { shows("lists-go") }
        onNodeWithText("Connect MyAnimeList to read your lists").assertExists()
        assertTrue(lists.asked.isEmpty())
        onNodeWithTag("lists-go").performScrollTo().performClick()
        waitFor { ids.isNotEmpty() }
        assertEquals(listOf(TrackerService.MAL), ids)
        signedIn(graph, TrackerService.MAL)
        waitFor { shows("foreign-import-go") }
        assertEquals(listOf(TrackerService.MAL), lists.asked)
    }

    @Test fun aSignInMadeWhileTheDialogIsNotOnScreenReadsNothingUntilItIs() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        val lists = ScriptedLists({ ReadLists.Ready(graph.newPipePreview()) })
        val viewModel = dialog(graph, lists)
        onNodeWithTag("lists-account-mal").performScrollTo().performClick()
        waitFor { shows("lists-go") }
        covered = true
        waitFor { !shows("lists-import-dialog") }
        signedIn(graph, TrackerService.MAL)
        waitFor { TrackerService.MAL in viewModel.uiState.value.users }
        waitForIdle()
        assertTrue(lists.asked.isEmpty())
        covered = false
        waitFor { shows("foreign-import-go") }
        assertEquals(listOf(TrackerService.MAL), lists.asked)
    }

    @Test fun withAClientIdConnectingOpensTheBrowserAndClosingGivesItUp() = runComposeUiTest(900, 1200) {
        val graph = testFixture { d, clock -> coreTestGraph(db = d, clock = clock, loopbackRedirects = FakeLoopbackRedirects { awaitCancellation() }) }.graph
        runBlocking { graph.prefs.set(trackerClientIdPref(TrackerService.ANILIST), "31482") }
        val viewModel = dialog(graph, ScriptedLists())
        onNodeWithTag("lists-account-anilist").performClick()
        waitFor { shows("lists-go") }
        onNodeWithTag("lists-go").performScrollTo().performClick()
        waitFor { opened.isNotEmpty() }
        onNodeWithTag("lists-go").assertIsNotEnabled()
        runOnIdle { viewModel.close() }
        waitFor { !shows("lists-import-dialog") }
        assertEquals(null, graph.trackerSignIns.current.value)
    }

    @Test fun aServiceThatFailsSaysSoAndCanBeAskedAgain() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        signedIn(graph, TrackerService.MAL)
        val lists = ScriptedLists({ ReadLists.Failed("no connection") }, { ReadLists.Ready(graph.newPipePreview()) })
        dialog(graph, lists)
        onNodeWithTag("lists-account-mal").performScrollTo().performClick()
        waitFor { shows("lists-go") }
        onNodeWithText("The lists on MyAnimeList could not be read: no connection. Nothing was added.").assertExists()
        onNodeWithTag("lists-use-file").assertExists()
        onNodeWithTag("lists-go").performScrollTo().performClick()
        waitFor { shows("foreign-import-go") }
        assertEquals(2, lists.asked.size)
    }

    @Test fun aServiceThatEndedTheSignInAsksForANewOne() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        signedIn(graph, TrackerService.ANILIST)
        val refusal: suspend () -> ReadLists = {
            graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("t", null, 9, "marina", "31482", needsLogin = true))
            ReadLists.SignedOut
        }
        val lists = ScriptedLists(refusal, { ReadLists.Ready(graph.newPipePreview()) })
        dialog(graph, lists)
        onNodeWithTag("lists-account-anilist").performClick()
        waitFor { shows("lists-go") }
        onNodeWithText("AniList signed Tyba out, so its lists could not be read. Nothing was added.").assertExists()
        onNodeWithText("Connect again").assertExists()
        signedIn(graph, TrackerService.ANILIST)
        waitFor { shows("foreign-import-go") }
        assertEquals(2, lists.asked.size)
    }

    @Test fun emptyListsSaySo() = runComposeUiTest(900, 1200) {
        val graph = testFixture { d, clock ->
            coreTestGraph(db = d, clock = clock, http = HttpClient(MockEngine { respond("""{"data":{"Viewer":{"id":5},"MediaListCollection":{"lists":[]}}}""", headers = headersOf(HttpHeaders.ContentType, "application/json")) }))
        }.graph
        signedIn(graph, TrackerService.ANILIST)
        dialog(graph, graph.get())
        onNodeWithTag("lists-account-anilist").performClick()
        waitFor { onAllNodesWithTag("lists-import-cancel").fetchSemanticsNodes().isEmpty() && !shows("lists-account-anilist") }
        onNodeWithText("Your lists on AniList are empty").assertExists()
        assertEquals(false, shows("foreign-import-dialog"))
    }
}
