package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_dismiss
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_matches
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_suggested_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.EXTENSIONS_WAIT
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.match_also_on
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

// why: the suggestions are computed on Dispatchers.Default in real time, which a loaded CI machine slows (#157)
private const val WAIT = 30_000L

// why: v2, whose StandardTestDispatcher runs effects on the test thread; the v1 runner's UnconfinedTestDispatcher resumes a
// collectAsState of a flowOn(Default) flow on a worker thread, whose state write races the frame and can be missed for good (#269)

/** Suggested links, one copy per video and the source order (docs/library.md). */
@OptIn(ExperimentalTestApi::class)
class MediaLinkMatchingTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg args: Any) = runBlocking { getString(r, *args) }
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val yt = Subscription("youtube", "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "alice")

    private fun item(sub: Subscription, id: String, title: String, at: Long) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id", durationSeconds = 600, publishedAtMillis = at, fetchedAtMillis = now)

    private val pairs = (1..3).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", now - i * day), item(pt, "p$i", "talk number $i", now - i * day + 60_000)) }

    @Test
    fun sourceOrderMovesASourceUp() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { lib.mediaLinkRepository.setSourceOrder(listOf("peertube", "youtube")) }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.SOURCE_ORDER, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        // why: the order loads through ExtensionsViewModel, whose scope runs on the real Main dispatcher and not the test's clock
        waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithTag("source-order-youtube").fetchSemanticsNodes().isNotEmpty() }
        // why: dragging has no test input here, so this is the accessibility path to the same move
        val up = s(SubscriptionsRes.string.source_order_up, "youtube")
        val actions = onNodeWithTag("source-order-youtube").performScrollTo().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label == up }.action() }
        waitUntil(timeoutMillis = WAIT) { runBlocking { lib.prefs.prefValue(SourceOrderPref) } == listOf("youtube", "peertube", "rss") }
    }

    @Test
    fun subscriptionsSuggestsAPairAndDismissRemembersIt() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(yt)
            db.subscriptions().upsert(pt)
            db.feed().upsertAll(pairs)
        }
        setContent { TestHost(lib) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(lib)) } }
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag("suggested-links").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("suggested-links").performClick()
        onNodeWithText(s(SubscriptionsRes.string.match_suggested_matches, 3), substring = true).assertExists()
        onNodeWithText(s(SubscriptionsRes.string.match_dismiss)).performClick()
        waitUntil(timeoutMillis = WAIT) { runBlocking { lib.prefs.prefValue(DismissedLinksPref) }.size == 1 }
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithText(s(SubscriptionsRes.string.match_suggested_none)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theFeedShowsOneCopyWithTheOtherSourceBeside() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(yt)
            db.subscriptions().upsert(pt)
            db.feed().upsertAll(pairs)
            lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
            lib.mediaLinkRepository.setSourceOrder(listOf("youtube"))
            lib.mediaLinkRepository.rematchAll()
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = WAIT) { onAllNodes(hasContentDescription("Talk number 1", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(3, onAllNodes(hasContentDescription("alk number", substring = true) and hasClickAction()).fetchSemanticsNodes().size)
        assertEquals(3, onAllNodes(hasContentDescription(s(CoreRes.string.match_also_on, "peertube")), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
