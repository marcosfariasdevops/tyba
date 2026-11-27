package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.linkSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.rematchAll
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setSourceOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

// why: the suggestions are computed off the UI thread, and a loaded CI machine took longer than 5-10 s (#157)
private const val WAIT = 30_000L

/** Suggested links, one copy per video and the source order (ADR 0040). */
@OptIn(ExperimentalTestApi::class)
class MediaLinkMatchingTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg args: Any) = runBlocking { getString(r, *args) }
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()
    private val yt = Subscription("youtube", "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "alice")

    private fun item(sub: Subscription, id: String, title: String, at: Long) =
        FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id", durationSeconds = 600, publishedAtMillis = at, fetchedAtMillis = now)

    private val pairs = (1..3).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", now - i * day), item(pt, "p$i", "talk number $i", now - i * day + 60_000)) }

    @Test
    fun sourceOrderMovesASourceUp() = runComposeUiTest {
        val lib = testLibrary()
        runBlocking { lib.setSourceOrder(listOf("peertube", "youtube")) }
        setContent { TestHost(lib, shell = testShell(expanded = true)) { SettingsScreen(lib, SettingsSection.SOURCE_ORDER, {}, null) } }
        // why: dragging has no test input here, so this is the accessibility path to the same move
        val up = s(Res.string.source_order_up, "youtube")
        val actions = onNodeWithTag("source-order-youtube").performScrollTo().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label == up }.action() }
        waitUntil(timeoutMillis = WAIT) { runBlocking { lib.prefValue(SourceOrderPref) } == listOf("youtube", "peertube", "rss") }
    }

    @Test
    fun subscriptionsSuggestsAPairAndDismissRemembersIt() = runComposeUiTest {
        kotlinx.coroutines.debug.DebugProbes.install()
        val db = testDatabase()
        val lib = testLibrary(db)
        runBlocking {
            db.subscriptions().upsert(yt)
            db.subscriptions().upsert(pt)
            db.feed().upsertAll(pairs)
        }
        setContent { TestHost(lib) { SubscriptionsScreen(lib, onManageGroups = {}, onBack = {}) } }
        try {
            waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag("suggested-links").fetchSemanticsNodes().isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError(diagnose(db, lib), e)
        }
        onNodeWithTag("suggested-links").performClick()
        onNodeWithText(s(Res.string.match_suggested_matches, 3), substring = true).assertExists()
        onNodeWithText(s(Res.string.match_dismiss)).performClick()
        waitUntil(timeoutMillis = WAIT) { runBlocking { lib.prefValue(DismissedLinksPref) }.size == 1 }
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithText(s(Res.string.match_suggested_none)).fetchSemanticsNodes().isNotEmpty() }
    }

    // why: TEMPORARY (#269) evidence for a hang seen only on the CI runner; removed with the fix
    private fun diagnose(db: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase, lib: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library): String = buildString {
        fun println(s: String) = append(s).append('\n')
        fun probe(name: String, f: kotlinx.coroutines.flow.Flow<*>) = println("DIAG $name: " + runBlocking { kotlinx.coroutines.withTimeoutOrNull(5_000) { f.first().toString().take(300) } ?: "NO EMISSION in 5 s" })
        println("DIAG cpus=" + Runtime.getRuntime().availableProcessors())
        probe("subscriptions", db.subscriptions().observe())
        probe("dismissed", lib.pref(DismissedLinksPref))
        probe("feedCount", db.feed().observeCount())
        probe("linkSuggestions", lib.linkSuggestions())
        println("DIAG recent=" + runBlocking { kotlinx.coroutines.withTimeoutOrNull(5_000) { db.feed().recent("youtube", "UCa", 200).size } })
        val dump = java.io.ByteArrayOutputStream()
        kotlinx.coroutines.debug.DebugProbes.dumpCoroutines(java.io.PrintStream(dump))
        dump.toString().lines().forEach { println("DIAG CO $it") }
    }

    @Test
    fun theFeedShowsOneCopyWithTheOtherSourceBeside() = runComposeUiTest {
        val db = testDatabase()
        val lib = testLibrary(db)
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
            db.subscriptions().upsert(yt)
            db.subscriptions().upsert(pt)
            db.feed().upsertAll(pairs)
            lib.newMediaLink(yt.asMember(), pt.asMember())
            lib.setSourceOrder(listOf("youtube"))
            lib.rematchAll()
        }
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = WAIT) { onAllNodes(hasContentDescription("Talk number 1", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(3, onAllNodes(hasContentDescription("alk number", substring = true) and hasClickAction()).fetchSemanticsNodes().size)
        assertEquals(3, onAllNodes(hasContentDescription(s(Res.string.match_also_on, "peertube")), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
