package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.count
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

private const val WAIT = 30_000L

/** The Subscriptions "Media links" chip: on it lists only media link rows, off it lists everything again. */
@OptIn(ExperimentalTestApi::class)
class SubscriptionsLinkFilterTest {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val gamma = Subscription("third", "g", "Gamma")
    private val db = testDatabase()
    private val library: Library = testLibrary(db)

    // why: the grid or the list density decides which of the two tags a row carries
    private fun ComposeUiTest.count(vararg tags: String) = tags.sumOf { onAllNodesWithTag(it).fetchSemanticsNodes().size }
    private fun ComposeUiTest.await(count: Int, vararg tags: String) = waitUntil(timeoutMillis = WAIT) { count(*tags) == count }

    @Test fun theChipHidesTheStandaloneRowsAndShowsThemAgain() = runDesktopComposeUiTest(1000, 800) {
        runBlocking {
            db.subscriptions().insertIgnore(listOf(alpha, clips, gamma))
            library.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
        }
        setContent { TestHost(library, shell = testShell()) { SubscriptionsScreen(library, {}, {}, viewModel = testSubscriptionsViewModel(library)) } }
        await(1, "link-row", "link-cell")
        await(1, "channel-row", "channel-cell")
        waitUntil(timeoutMillis = WAIT) { count("subs-filter-links") == 1 }
        onNodeWithTag("subs-filter-links").performClick()
        await(0, "channel-row", "channel-cell")
        await(1, "link-row", "link-cell")
        onNodeWithTag("subs-filter-links").performClick()
        await(1, "channel-row", "channel-cell")
    }

    @Test fun withoutAMediaLinkThereIsNoChip() = runDesktopComposeUiTest(1000, 800) {
        runBlocking { db.subscriptions().insertIgnore(listOf(alpha, gamma)) }
        setContent { TestHost(library, shell = testShell()) { SubscriptionsScreen(library, {}, {}, viewModel = testSubscriptionsViewModel(library)) } }
        await(2, "channel-row", "channel-cell")
        waitForIdle()
        check(count("subs-filter-links") == 0)
    }
}
