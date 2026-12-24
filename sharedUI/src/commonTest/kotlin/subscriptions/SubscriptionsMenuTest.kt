package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalBackgroundChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bell and the menu of a follow's card, and the actions of the bar (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class SubscriptionsMenuTest : UiTest() {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val graph = testGraph(testDatabase())
    private val entry = hasTestTag("channel-row") or hasTestTag("channel-cell")

    private fun state(value: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, value)

    private fun ComposeUiTest.show(rail: Boolean = false, checks: Boolean = true) {
        runBlocking { graph.db.subscriptions().insertIgnore(listOf(alpha)) }
        setContent { TestHost(graph, shell = testShell(rail)) { CompositionLocalProvider(LocalBackgroundChecks provides checks) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } } }
        waitUntilAtLeastOneExists(entry, timeoutMillis = 30_000)
    }

    private fun ComposeUiTest.stored(): Subscription = runBlocking { graph.db.subscriptions().list().single { it.key == alpha.key } }

    private fun ComposeUiTest.toggles(label: String, on: Boolean) {
        waitUntilAtLeastOneExists(hasText(label) and state(ToggleableState(on)))
        onNodeWithText(label).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).performClick()
        waitUntilAtLeastOneExists(hasText(label) and state(ToggleableState(!on)))
    }

    @Test fun aLongPressOpensTheMenuWhoseCheckboxRowLeavesItOpen() = runComposeUiTest(1000, 800) {
        show()
        onNode(entry).performTouchInput { longClick() }
        toggles("Always archive", on = false)
        listOf("Groups…", "Add to media link…", "Unfollow").forEach { onNodeWithText(it).assertExists() }
        onNodeWithText("Unfollow").performClick()
        waitUntilAtLeastOneExists(hasText("Unfollow?"))
    }

    @Test fun theBellPicksWhatNotifiesAndWhetherTheInboxListsIt() = runComposeUiTest(1000, 800) {
        runBlocking { graph.prefs.set(NewUploadsPref, true) }
        show()
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: Default"))
        onNodeWithTag("channel-bell").performClick()
        toggles("Show in Inbox", on = true)
        onNodeWithText("Notify: Never").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: Never"))
        assertEquals(NotifyMode.NEVER to false, stored().run { notify to showInInbox })
    }

    @Test fun theBellSaysThatNewUploadsIsOffAndStillHoldsTheInbox() = runComposeUiTest(1000, 800) {
        show()
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: off in Settings"))
        onNodeWithTag("channel-bell").performClick()
        onNodeWithText("Turn on New uploads in Settings").assertExists()
        onAllNodesWithText("Notify: Never").assertCountEquals(0)
        toggles("Show in Inbox", on = true)
    }

    @Test fun theBellSaysThatThePlatformCannotNotifyWhateverIsStored() = runComposeUiTest(1000, 800) {
        runBlocking { graph.prefs.set(NewUploadsPref, true) }
        show(checks = false)
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: not available on this device yet"))
        onNodeWithTag("channel-bell").performClick()
        onNodeWithText("Notifications of new releases are not available on this device yet").assertExists()
        listOf("Notify: Never", "Turn on New uploads in Settings").forEach { onAllNodesWithText(it).assertCountEquals(0) }
        toggles("Show in Inbox", on = true)
    }

    @Test fun theBellSaysThatTheDefaultIsOffWhileOnlyChosenChannelsNotify() = runComposeUiTest(1000, 800) {
        runBlocking {
            graph.prefs.set(NewUploadsPref, true)
            graph.prefs.set(NotifyForPref, NotifyFor.CHOSEN)
        }
        show()
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: Default, off"))
        onNodeWithTag("channel-bell").performClick()
        onNodeWithText("Notify: Always").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Alpha: Always"))
    }

    @Test fun theButtonsOfACardAreWholeAndApart() = runComposeUiTest(390, 800) {
        show()
        val card = onNode(entry).fetchSemanticsNode().boundsInRoot
        val bell = onNodeWithTag("channel-bell").fetchSemanticsNode().touchBoundsInRoot
        val more = onNode(hasContentDescription("More options for Alpha") and hasClickAction()).fetchSemanticsNode().touchBoundsInRoot
        listOf(bell, more).forEach { assertTrue(it.width >= 48f && it.height >= 48f && it.top >= card.top && it.right <= card.right && it.bottom <= card.bottom, "$it in $card") }
        assertTrue(bell.right <= more.left, "$bell beside $more")
    }

    @Test fun aPhoneKeepsAddSortAndTheRestInTheOverflow() = runComposeUiTest(390, 800) {
        show()
        onAllNodes(hasContentDescription("Sort")).assertCountEquals(0)
        onNodeWithTag("subs-more").performClick()
        listOf("Add subscriptions", "Sort", "Manage groups", "View", "Failed subscriptions", "Import and export").forEach { onNodeWithText(it).assertExists() }
        onNodeWithText("Sort").performClick()
        waitUntilAtLeastOneExists(hasText("Recently followed"))
        onNodeWithText("Recently followed").performClick()
        waitUntilDoesNotExist(hasText("Recently followed"))
        onNodeWithTag("subs-more").performClick()
        onNodeWithText("View").performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"))
    }

    @Test fun anotherOrderShowsItsFirstCard() = runComposeUiTest(1000, 800) {
        val many = List(80) { Subscription("rss", "c$it", "Channel ${100 + it}", addedAtMillis = it.toLong()) }
        runBlocking { graph.db.subscriptions().insertIgnore(many) }
        show(rail = true)
        onNodeWithText("Channel 179").assertDoesNotExist()
        onNode(hasContentDescription("Sort")).performClick()
        onNodeWithText("Recently followed").performClick()
        waitUntilAtLeastOneExists(hasText("Channel 179"))
        onNodeWithText("Channel 179").assertIsDisplayed()
    }

    @Test fun aChangedRowLeavesTheListWhereItIsAfterAnOrderThatMovedNothing() = runComposeUiTest(1000, 800) {
        val many = List(80) { Subscription("rss", "c$it", "Channel ${100 + it}") }
        runBlocking {
            graph.prefs.set(NewUploadsPref, true)
            graph.db.subscriptions().insertIgnore(many)
        }
        show(rail = true)
        onNode(hasContentDescription("Sort")).performClick()
        onNodeWithText("Recently followed").performClick()
        waitUntilDoesNotExist(hasText("Recently followed"))
        onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Channel 179"))
        onNodeWithText("Channel 179").assertIsDisplayed()
        runBlocking { graph.subscriptions.setNotify(many.last(), NotifyMode.NEVER) }
        waitUntilAtLeastOneExists(hasContentDescription("Notifications of Channel 179: Never"))
        waitForIdle()
        onNodeWithText("Channel 179").assertIsDisplayed()
    }

    @Test fun cardsHoldTheirPlaceUntilTheFollowsAreRead() = runComposeUiTest(1000, 800) {
        val stored = MutableSharedFlow<List<Subscription>>(replay = 1)
        val slow = object : SubscriptionRepository by graph.subscriptions {
            override fun all() = stored
        }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = remember { testSubscriptionsViewModel(graph, subscriptions = slow) }) } }
        waitUntilAtLeastOneExists(hasTestTag("subs-skeleton"))
        stored.tryEmit(listOf(alpha))
        waitUntilAtLeastOneExists(entry)
        onAllNodesWithTag("subs-skeleton").assertCountEquals(0)
    }

    @Test fun aWideBarHasAddAndSortBesideTheOverflow() = runComposeUiTest(1000, 800) {
        show(rail = true)
        onNode(hasContentDescription("Add subscriptions")).performClick()
        listOf("Find in Browse", "Add a feed", "Import subscriptions").forEach { waitUntilAtLeastOneExists(hasText(it)) }
    }
}
