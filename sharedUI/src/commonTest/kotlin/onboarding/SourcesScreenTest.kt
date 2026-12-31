package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialOffers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_already_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_from_origin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_skip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_feeds
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches_both
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_reaches_yours
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_sources_servers
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** The introduction's sources step (docs/ui.md): the groups, what a press on Install approves (ADR 0004), and what comes after an install. */
@OptIn(ExperimentalTestApi::class)
class SourcesScreenTest : UiTest() {
    private var up = true

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun graph(official: Boolean = true, bundle: CompletableDeferred<Unit>? = null, dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TestGraph = testFixture(testDatabase(), newGraph = { d, clock -> coreTestGraph(db = d, clock = clock, http = reposClient(bundle) { up }, defaultDispatcher = dispatcher) }).graph
        .also { if (official) runBlocking { it.extensions.seedOfficialRepo() } }

    private fun ComposeUiTest.show(graph: TestGraph, installs: PressedInstalls = PressedInstalls(graph), gate: ContentGate = ContentGate()) {
        setContent {
            TestHost(graph) {
                val model = remember { SourcesViewModel(installs, graph.prefs) }
                CompositionLocalProvider(LocalContentGate provides gate) { SourcesScreen(FirstRunPage(wide = false, onImported = {}), viewModel = model) }
                SourceApprovals(model)
            }
        }
    }

    private fun ComposeUiTest.await(tag: String, there: Boolean = true) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() == there }

    private fun ComposeUiTest.press(tag: String) {
        await(tag)
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    /** Presses the dialog's Install once the question takes an answer. */
    private fun ComposeUiTest.approve() {
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasTestTag("ext-approve-confirm") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("ext-approve-confirm").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.awaitText(text: String) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.assertRowSays(id: String, text: String) {
        assertTrue(onAllNodes(hasText(text, substring = true) and (hasTestTag("source-$id") or hasAnyAncestor(hasTestTag("source-$id")))).fetchSemanticsNodes().isNotEmpty(), "source-$id does not say: $text")
    }

    private fun ComposeUiTest.top(tag: String) = onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    @Test fun theGroupComesFromWhatTheManifestAsksFor() {
        assertEquals(listOf(SourceGroup.OPEN, SourceGroup.OPEN, SourceGroup.SERVERS, SourceGroup.SERVERS, SourceGroup.FEEDS), listOf(openBooks, openFilms, homeServer, halfServer, liveChannel).map { it.sourceGroup() })
    }

    @Test fun openCollectionsComeFirstThenServersThenFeedsEachWithWhatItReaches() = runComposeUiTest(400, 1600) {
        show(graph())
        await("source-open-books")
        val headers = listOf(Res.string.onboarding_sources_open, Res.string.onboarding_sources_servers, Res.string.onboarding_sources_feeds).map { onNodeWithText(s(it)).getUnclippedBoundsInRoot().top }
        assertEquals(headers.sorted(), headers)
        assertTrue(headers[0] < top("source-open-books") && top("source-open-films") < headers[1])
        assertTrue(headers[1] < top("source-home-server") && top("source-half-server") < headers[2])
        assertTrue(headers[2] < top("source-live-channel"))
        assertRowSays("open-books", s(Res.string.browse_type_book))
        assertRowSays("open-books", s(Res.string.onboarding_sources_reaches, "books.example.org, files.example.net"))
        assertRowSays("home-server", s(Res.string.onboarding_sources_reaches_yours))
        assertRowSays("half-server", s(Res.string.onboarding_sources_reaches_both, "sign-in.example.com"))
    }

    @Test fun installApprovesTheDomainsTheRowNamesWithNoDialog() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        show(graph, installs)
        press("source-install-open-books")
        await("source-install-open-books", there = false)
        assertEquals(setOf("books.example.org", "files.example.net"), installs.shown["open-books"])
        onNodeWithTag("ext-approve").assertDoesNotExist()
        assertEquals(setOf("open-books"), installs.shown.keys)
    }

    @Test fun aDomainTheRowDidNotNameIsAskedFor() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        val all = setOf("films.example.org", "extra.example.org")
        installs.result = { entry, approved -> if (approved.containsAll(all)) InstallResult.Installed else asks(entry, all) }
        show(graph, installs)
        press("source-install-open-films")
        await("ext-approve")
        onNodeWithText("extra.example.org").assertExists()
        assertNull(runBlocking { graph.db.extensions().installed("open-films") })
        approve()
        await("source-install-open-films", there = false)
        assertEquals(all, installs.approved["open-films"])
    }

    @Test fun theHiddenBrowserIsAskedForThoughTheRowNamesEveryDomain() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        installs.result = { entry, _ -> if (entry.id in installs.hiddenBrowser) InstallResult.Installed else asks(entry, setOf("films.example.org"), hiddenBrowser = true) }
        show(graph, installs)
        press("source-install-open-films")
        await("ext-approve")
        onNodeWithText(s(Res.string.ext_approve_browser)).assertExists()
        assertNull(runBlocking { graph.db.extensions().installed("open-films") })
        approve()
        await("source-install-open-films", there = false)
        assertEquals(setOf("open-films"), installs.hiddenBrowser)
    }

    @Test fun severalInstallAtOnce() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        val slow = CompletableDeferred<Unit>()
        installs.hold["open-books"] = slow
        show(graph, installs)
        press("source-install-open-books")
        onNodeWithTag("source-install-open-books").assertIsNotEnabled()
        press("source-install-open-films")
        await("source-install-open-films", there = false)
        onNodeWithTag("source-install-open-books").assertIsNotEnabled()
        slow.complete(Unit)
        await("source-install-open-books", there = false)
    }

    @Test fun aFailedInstallSaysSoAndCanBeTriedAgain() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        installs.result = { _, _ -> error("no route") }
        show(graph, installs)
        press("source-install-open-books")
        val failure = s(CoreRes.string.common_failed, "no route")
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(failure, substring = true).fetchSemanticsNodes().isNotEmpty() }
        installs.result = { _, _ -> InstallResult.Installed }
        press("source-install-open-books")
        await("source-install-open-books", there = false)
        onNodeWithText(failure, substring = true).assertDoesNotExist()
    }

    @Test fun aFeedAsksForItsAddressInTheList() = runComposeUiTest(400, 1600) {
        val graph = graph()
        show(graph)
        await("source-live-channel")
        onNodeWithTag("source-address-live-channel").assertDoesNotExist()
        press("source-install-live-channel")
        await("source-address-live-channel")
        onNodeWithTag("source-address-live-channel").performScrollTo().performTextInput("https://live.example.org")
        press("source-address-live-channel-save")
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(extensionSettingPref("live-channel", "server")) } == "https://live.example.org" }
        waitForIdle()
        assertRowSays("live-channel", s(Res.string.onboarding_sources_reaches, "live.example.org"))
    }

    @Test fun aServerPointsToItsSettingsUntilItHasThem() = runComposeUiTest(400, 1600) {
        val graph = graph()
        show(graph)
        press("source-install-home-server")
        await("source-set-up-home-server")
        assertRowSays("home-server", s(Res.string.onboarding_sources_missing))
        press("source-set-up-home-server")
        await("ext-setting-server")
        onNodeWithTag("ext-setting-password").assertExists()
        onNodeWithTag("ext-setting-server").performTextInput("http://192.168.1.10:8096")
        press("ext-setting-server-save")
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.prefValue(extensionSettingPref("home-server", "server")) } == "http://192.168.1.10:8096" }
        onNodeWithTag("source-set-up-done").performClick()
        await("ext-setting-server", there = false)
        onNodeWithText(s(Res.string.onboarding_sources_missing)).assertDoesNotExist()
    }

    @Test fun anotherRepoIsAddedOnceItsFingerprintIsTrustedAndItsInstallsAskForDomains() = runComposeUiTest(textDialogWidth, 1800) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        installs.result = { entry, approved -> if (approved.isEmpty()) asks(entry, setOf("elsewhere.example.org")) else InstallResult.Installed }
        show(graph, installs)
        await("source-open-books")
        press("sources-add-repo")
        onNodeWithTag("add-repo-address").performTextInput(OTHER_REPO)
        onNodeWithTag("add-repo-confirm").performClick()
        await("trust-repo")
        onNodeWithTag("add-repo").assertDoesNotExist()
        assertNull(runBlocking { graph.db.extensions().repo(OTHER_REPO) })
        onNodeWithText(s(Res.string.ext_trust)).performClick()
        press("source-install-elsewhere")
        await("ext-approve")
        assertEquals(emptySet(), installs.approved["elsewhere"])
        approve()
        await("source-install-elsewhere", there = false)
        assertTrue(installs.shown.isEmpty())
    }

    @Test fun aRepoAlreadyThereIsSaidInTheDialog() = runComposeUiTest(textDialogWidth, 1600) {
        show(graph())
        await("source-open-books")
        press("sources-add-repo")
        onNodeWithTag("add-repo-address").performTextInput(OFFICIAL_REPO_URL)
        onNodeWithTag("add-repo-confirm").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(Res.string.ext_already_added)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("add-repo").assertExists()
    }

    @Test fun aRepoThatDoesNotAnswerIsAskedAgain() = runComposeUiTest(400, 1600) {
        up = false
        show(graph())
        await("sources-error")
        up = true
        press("sources-error-retry")
        await("source-open-books")
        onNodeWithTag("sources-error").assertDoesNotExist()
    }

    @Test fun aRemovedOfficialRepoCanBeAddedBack() = runComposeUiTest(400, 1600) {
        show(graph(official = false))
        press("official-repo-add")
        await("source-open-books")
        onNodeWithTag("source-open-books").assertIsDisplayed()
    }

    @Test fun oneGestureNeverAnswersTwoQuestions() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph)
        installs.result = { entry, approved -> if ("late.${entry.id}.org" in approved) InstallResult.Installed else asks(entry, setOf("late.${entry.id}.org")) }
        val both = CompletableDeferred<Unit>()
        installs.hold["open-books"] = both
        installs.hold["open-films"] = both
        show(graph, installs)
        press("source-install-open-books")
        press("source-install-open-films")
        both.complete(Unit)
        awaitText(s(Res.string.ext_approve_install, openBooks.name))
        onNodeWithText("late.open-books.org").assertExists()
        approve()
        awaitText(s(Res.string.ext_approve_install, openFilms.name))
        // why: the second press of a double tap, which lands on the next question
        onNodeWithTag("ext-approve-confirm").assertIsNotEnabled().performClick()
        onNodeWithText(s(CoreRes.string.common_cancel)).performClick()
        waitForIdle()
        onNodeWithText("late.open-films.org").assertExists()
        assertEquals(setOf("open-books"), installs.approved.keys)
        approve()
        await("source-install-open-films", there = false)
        assertEquals(setOf("late.open-films.org"), installs.approved["open-films"])
    }

    @Test fun theQuestionNamesTheRepoOfAnotherRepo() = runComposeUiTest(400, 1800) {
        val graph = graph()
        runBlocking { graph.extensions.trustRepo(graph.extensions.previewRepo(OTHER_REPO)) }
        val installs = PressedInstalls(graph)
        installs.result = { entry, _ -> asks(entry, setOf("elsewhere.example.org")) }
        show(graph, installs)
        await("source-open-books")
        press("source-install-elsewhere")
        awaitText(s(Res.string.ext_approve_install, "Elsewhere"))
        onNodeWithText(s(Res.string.ext_from_origin, "other.test")).assertExists()
    }

    @Test fun aFailedInstallReadsTheOffersAgain() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val installs = PressedInstalls(graph, officialFixture)
        installs.result = { _, _ -> error("not found") }
        show(graph, installs)
        await("source-open-books")
        installs.offers = OfficialOffers(officialFixture.offers.map { if (it.entry.id == "open-books") ExtensionOffer(it.entry.copy(version = "1.1.0"), it.manifest.copy(domains = listOf("moved.example.org"))) else it }, unread = 0)
        press("source-install-open-books")
        awaitText(s(CoreRes.string.common_failed, "not found"))
        assertRowSays("open-books", s(Res.string.onboarding_sources_reaches, "moved.example.org"))
        installs.result = { _, _ -> InstallResult.Installed }
        press("source-install-open-books")
        await("source-install-open-books", there = false)
        assertEquals(setOf("moved.example.org"), installs.shown["open-books"])
        assertEquals(2, installs.asked)
    }

    @Test fun theSignedManifestsAudienceHidesAnAdultSource() = runComposeUiTest(400, 1600) {
        val graph = graph()
        val adult = OfficialOffers(officialFixture.offers.map { if (it.entry.id == "open-films") it.copy(manifest = it.manifest.copy(audience = Audience.ADULT)) else it }, unread = 0)
        show(graph, PressedInstalls(graph, adult), ContentGate(sfwMode = true))
        await("source-open-books")
        onNodeWithTag("source-open-films").assertDoesNotExist()
    }

    @Test fun aQuestionThatComesAfterTheIntroductionIsStillAsked() = runComposeUiTest(textDialogWidth, 1800) {
        val bundle = CompletableDeferred<Unit>()
        val graph = graph(official = false, bundle)
        runBlocking { graph.extensions.trustRepo(graph.extensions.previewRepo(OTHER_REPO)) }
        runBlocking { graph.prefs.set(FirstRunPref, FirstRun.DUE) }
        setContent { TestApp(graph, testPlayerUi(graph), firstRun = true) }
        await("first-run-next")
        onNodeWithTag("first-run-next").performClick()
        // why: the app's start adds the official repo, whose rows come above this one and move its button away from a press under way
        await("source-open-books")
        press("source-install-elsewhere")
        onNodeWithText(s(Res.string.onboarding_skip)).performClick()
        await("first-run", there = false)
        onNodeWithTag("ext-approve").assertDoesNotExist()
        bundle.complete(Unit)
        await("ext-approve")
        approve()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.db.extensions().installed("elsewhere") } != null }
        await("ext-approve", there = false)
    }
}
