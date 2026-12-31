package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressHour
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressLogPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.withCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Address
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_attention
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_sign_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_summary_attention
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.health_verify
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_recovery_verify
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_channels
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

private const val NOW = 1_800_000_000_000L + 30 * 60_000L

@OptIn(ExperimentalTestApi::class)
class ExtensionHealthUiTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph, section: SettingsSection = SettingsSection.HEALTH) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test
    fun withNothingInstalledOrFollowedItSaysSo() = runComposeUiTest {
        show(testGraph())
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(str(Res.string.health_empty))).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aLimitedSourceNeedsAttentionAndItsPageShowsItsCallsAndChannels() = runComposeUiTest {
        // why: the screen reads the graph's clock; one fixed instant keeps the stored hour bucket and the screen's window the same
        val graph = testFixture(newGraph = { d, _ -> coreTestGraph(db = d, clock = { NOW }) }).graph
        runBlocking {
            graph.subscriptions.importAll(listOf(Subscription("yt", "a", "A"), Subscription("yt", "b", "B")))
            withTimeout(10_000) { graph.prefs.pref(sourceStatsPref("yt")).first { it.lastRoundMillis != null } }
            withTimeout(10_000) { graph.feed.updates.first { !it.running } }
            graph.prefs.set(sourceStatsPref("yt"), SourceStats(retryAtMillis = NOW + 60_000).withCalls(CallCount(40, 3), NOW))
        }
        show(graph)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-yt")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(Res.string.health_attention)).assertExists()
        onNodeWithTag("health-yt").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-requests")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-banner").assertExists()
        onNode(hasAnyAncestor(hasTestTag("health-requests")) and hasText("40"), useUnmergedTree = true).assertExists()
        onNodeWithText(str(CoreRes.string.updates_channels)).performScrollTo().performClick()
        waitUntil { onAllNodes(hasTestTag("channel-cadences")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("A").assertExists()
    }

    @Test
    fun theRowThatOpensItCountsWhatNeedsALook() = runComposeUiTest {
        val graph = testFixture(newGraph = { d, _ -> coreTestGraph(db = d, clock = { NOW }) }).graph
        runBlocking {
            graph.subscriptions.importAll(listOf(Subscription("yt", "a", "A")))
            withTimeout(10_000) { graph.prefs.pref(sourceStatsPref("yt")).first { it.lastRoundMillis != null } }
            withTimeout(10_000) { graph.feed.updates.first { !it.running } }
            graph.prefs.set(sourceStatsPref("yt"), SourceStats(retryAtMillis = NOW + 60_000).withCalls(CallCount(40, 3), NOW))
        }
        show(graph, SettingsSection.SEARCH_KEYS)
        val summary = runBlocking { getPluralString(Res.plurals.health_summary_attention, 1, 1) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(summary)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun feedsCountNoRequestsSoTheirPageShowsNone() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.subscriptions.importAll(listOf(Subscription(RSS_SOURCE, "https://a.example/feed", "A"))) }
        show(graph)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-$RSS_SOURCE")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-$RSS_SOURCE").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-follows")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-requests").assertDoesNotExist()
    }

    @Test
    fun aCheckThisDeviceCannotOpenOffersNoButton() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.subscriptions.importAll(listOf(Subscription("yt", "a", "A"))) }
        graph.get<Pacers>().challenged("yt", ChallengeKind.VERIFY)
        show(graph)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-yt")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-yt").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-banner")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText(str(Res.string.health_verify)) and hasClickAction()).assertDoesNotExist()
        onNodeWithText(str(CoreRes.string.source_recovery_verify)).assertExists()
    }

    @Test
    fun aFinishedCheckCountsForTheExtensionAndASignInDoesNot() = runComposeUiTest {
        val graph = testGraph().apply { device.webView = FakeWebViewBackend() }
        runBlocking {
            graph.db.extensions().insertRepos(listOf(Repo(LOCAL_REPO, "")))
            for (id in listOf("check", "login")) {
                val manifest = """{"id":"$id","name":"$id","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search","webview"]}"""
                graph.db.extensions().upsertInstalled(InstalledExtension(id, LOCAL_REPO, id, "1.0.0", manifest, "globalThis.extension = {};", "", 0))
            }
        }
        val pacers = graph.get<Pacers>()
        pacers.challenged("check", ChallengeKind.VERIFY, "https://example.org/check")
        pacers.challenged("login", ChallengeKind.SIGN_IN, "https://example.org/login")
        show(graph)
        for ((id, button) in listOf("login" to Res.string.health_sign_in, "check" to Res.string.health_verify)) {
            // why: the row holds the same text and can be clicked too, so the button is the one inside it
            val inRow = hasText(str(button)) and hasClickAction() and hasAnyAncestor(hasTestTag("health-$id"))
            waitUntil(timeoutMillis = 10_000) { onAllNodes(inRow).fetchSemanticsNodes().isNotEmpty() }
            onNode(inRow).performClick()
            waitUntil(timeoutMillis = 10_000) { pacers.challenge(id) == null }
        }
        val usage = graph.get<ExtensionUsageRepository>()
        runBlocking {
            withTimeout(10_000) { usage.usage("check").first { ExtensionUse.BROWSER_CHECK in it.hosts } }
            assertTrue(usage.usage("login").first().hosts.isEmpty())
        }
    }

    // why: composing every row in one frame froze the window for a moment with many extensions (#2313)
    @Test
    fun aLongListFillsOverFrames() = runComposeUiTest {
        val row = SemanticsMatcher("a row of the health list") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("health-ext") == true }
        val graph = testGraph()
        runBlocking { graph.subscriptions.importAll((10 until 40).map { Subscription("ext$it", "a", "A") }) }
        mainClock.autoAdvance = false
        show(graph)
        val drawn = mutableListOf<Int>()
        waitUntil(timeoutMillis = 10_000) {
            mainClock.advanceTimeByFrame()
            drawn += onAllNodes(row).fetchSemanticsNodes().size
            drawn.last() == 30
        }
        assertTrue(drawn.first { it > 0 } < 30, "$drawn")
    }

    @Test
    fun aServersRowOpensItsPaths() = runComposeUiTest {
        val graph = testFixture(newGraph = { d, _ -> coreTestGraph(db = d, clock = { NOW }) }).graph
        val browse = Address("api.a.example", "/browse")
        runBlocking {
            graph.subscriptions.importAll(listOf(Subscription("yt", "a", "A")))
            withTimeout(10_000) { graph.prefs.pref(sourceStatsPref("yt")).first { it.lastRoundMillis != null } }
            withTimeout(10_000) { graph.feed.updates.first { !it.running } }
            graph.prefs.set(sourceStatsPref("yt"), SourceStats().withCalls(CallCount(7), NOW))
            graph.prefs.set(AddressLogPref, mapOf("yt" to listOf(AddressHour(NOW - NOW % 3_600_000, listOf(AddressCount(browse.host, browse.path, 7))))))
        }
        show(graph)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-yt")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-yt").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("health-host-api.a.example")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("health-host-api.a.example").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("/browse")).fetchSemanticsNodes().isNotEmpty() }
    }
}
