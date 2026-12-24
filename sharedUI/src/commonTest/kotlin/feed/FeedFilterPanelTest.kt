package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.filterHolds
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.tapsSet
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_here_hides
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_here_shows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_hide_watched_same
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** #1321 and #1463: the Feed's staged filter editor is a bottom sheet below the expanded width class and a side pane from it. */
@OptIn(ExperimentalTestApi::class)
class FeedFilterPanelTest : UiTest() {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    private fun seeded() = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = hour))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid", uploadGapMillis = hour))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        lib
    }

    private fun upload(now: Long, id: String, creator: String, type: ContentType = ContentType.VIDEO) = FeedItem("rss", id, creator, creator, type, "${creator.replaceFirstChar { it.uppercase() }} upload", id, publishedAtMillis = now, fetchedAtMillis = now)

    private fun highlights(drowned: Boolean = true) = testGraph(testDatabase()).also { lib ->
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = hour))
            val items = mutableListOf(upload(now, "h1", "hourly"))
            if (drowned) {
                lib.db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * day))
                lib.db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = 30 * day))
                items += listOf(upload(now, "w1", "weekly"), upload(now, "p1", "pod", ContentType.PODCAST))
            }
            lib.publish(items)
        }
    }

    private fun mediumShell() = Shell(
        Navigator(NavState(), Overlays(PlayerSheet())),
        NavigationSuiteType.ShortNavigationBarCompact,
        windowInfo(700, 800),
    )

    private fun ComposeUiTest.openEditor(expanded: Boolean = false) {
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag(if (expanded) "feed-filter-pane" else "feed-filter-sheet"))
    }

    private fun ComposeUiTest.waitForEditorClosed() {
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun compactSheetShowsTheEditorButtonsAndApplyCommitsTheDraft() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        onNodeWithTag("feed-filter-sheet").assertExists()
        onNodeWithTag("feed-filter-pane").assertDoesNotExist()
        onNodeWithTag("feed-filter-cancel").assertExists()
        onNodeWithTag("feed-filter-reset").assertExists()
        onNodeWithTag("feed-filter-apply").assertExists()
        onNodeWithText("Cancel").assertExists()
        onNodeWithText("Reset").assertExists()
        onNodeWithText("Apply").assertExists()
        onNodeWithTag("feed-filter-show-results").assertDoesNotExist()

        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        waitUntil { filterHolds("feed-filter-source-other", Polarity.INCLUDE) }
        onNodeWithTag("feed-filter-apply").performClick()
        waitForEditorClosed()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theFilterActionNamesTheViewTooAndIsSelectedWhileOpen() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasContentDescription("View and filters")).assertIsNotSelected()
        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-action").assertIsSelected()
        onNodeWithTag("feed-filter-cancel").performClick()
        waitForEditorClosed()
        onNodeWithTag("feed-filter-action").assertIsNotSelected()
    }

    @Test fun theHideFinishedRowShowsItsLabelAndHelp() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithText("Hide finished").assertExists()
        onNodeWithText("Hide watched").assertDoesNotExist()
        val help = runBlocking { getString(CoreRes.string.help_for, "Hide finished") }
        onNodeWithContentDescription(help).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(
            "Hides items you finished: a video or episode watched to the end or marked watched, a comic chapter or book read to the end, an audiobook's last part. Live streams never count as finished. Your choice holds in this view and changes no setting. The list starts from Hide finished in Recent, in Settings › Feed & library, unless a saved view holds its own choice.",
        ).assertExists()
    }

    @Test fun theHideFinishedRowSaysWhetherSettingsOrTheViewHolds() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        fun text(r: StringResource) = runBlocking { getString(r) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithText(text(Res.string.feed_hide_watched_same)).assertExists()

        onNodeWithTag("feed-filter-hide-watched").performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasText(text(Res.string.feed_hide_watched_here_hides)))
        onNodeWithTag("feed-filter-apply").performClick()
        waitForEditorClosed()
        assertEquals(false, runBlocking { lib.prefs.pref(HideWatchedPref).first() })

        runBlocking { lib.prefs.set(HideWatchedPref, true) }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasText(text(Res.string.feed_hide_watched_same)))
        onNodeWithTag("feed-filter-hide-watched").performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasText(text(Res.string.feed_hide_watched_here_shows)))
    }

    @Test fun aSourceIsHiddenShownOrNeitherAndItsChipSaysNo() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        pickFilter("feed-filter-source-other")
        waitUntil { filterHolds("feed-filter-source-other", Polarity.INCLUDE) }

        tapsSet("feed", Polarity.EXCLUDE)
        // why: what a tap does changes no pick by itself; the tap that follows moves the source to the other side
        assertTrue(filterHolds("feed-filter-source-other", Polarity.INCLUDE))
        pickFilter("feed-filter-source-other", Polarity.EXCLUDE)
        waitUntil { filterHolds("feed-filter-source-other", Polarity.EXCLUDE) }
        onNodeWithTag("feed-filter-apply").performClick()
        waitForEditorClosed()

        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        val label = runBlocking { getString(CoreRes.string.filter_excluded, "other") }
        onNodeWithTag("feed-active-source-other").assert(hasText(label))
        onNodeWithTag("feed-filter-action").assert(hasContentDescription("Filters, 1 applied"))

        onNodeWithTag("feed-active-source-other").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Vid upload", substring = true))
    }

    @Test fun theGroupsStandInTheOrderOfTheFrame() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        runBlocking { lib.groups.create("Favorites") }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        val tops = listOf("Type", "Group", "Source").map { title -> onNode(hasText(title) and isHeading() and hasAnyAncestor(hasTestTag("feed-filter-pane"))).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        assertTrue(onNodeWithTag("feed-filter-hide-watched").getUnclippedBoundsInRoot().top > tops.last())
    }

    @Test fun theHighlightsKeepTheirPlaceWhileTheFilterPaneTakesTheirs() = runComposeUiTest(1440, 500) {
        val lib = highlights()
        val now = System.currentTimeMillis()
        runBlocking {
            val more = (1..6).map { "more$it" }
            more.forEach { lib.db.subscriptions().upsert(Subscription("rss", it, it, uploadGapMillis = 30 * day)) }
            lib.publish(more.map { upload(now, it, it) })
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-pod"))
        onNode(hasScrollToIndexAction() and hasAnyAncestor(hasTestTag("feed-highlights-pane"))).performScrollToIndex(3)
        waitUntil { onAllNodesWithTag("feed-highlight-work-rss-pod").fetchSemanticsNodes().isEmpty() }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntil { onAllNodesWithTag("feed-highlights-pane").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-close").assertExists()
        onNodeWithContentDescription("Close view and filters").assertExists()
        onNodeWithTag("feed-filter-close").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        waitForIdle()
        onNodeWithTag("feed-highlight-work-rss-pod").assertDoesNotExist()
    }

    @Test fun closingTheFilterPaneInTheUnifiedLayoutLeavesOnlyTheGrid() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Vid upload", substring = true))
        openEditor(expanded = true)
        onNodeWithTag("feed-filter-close").performClick()
        // why: the grid's pane handle animates out with the side pane, so it is awaited with the panes, not asserted the frame they empty
        waitUntil {
            listOf("feed-filter-pane", "feed-highlights-pane", "feed-grid-pane-handle").all { tag ->
                onAllNodesWithTag(tag).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty }
            }
        }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun everyTargetOfThePanelIsAtLeast48DpTall() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-rss"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        listOf("feed-filter-type-PODCAST", "feed-filter-source-rss", "feed-filter-hide-watched").forEach { tag ->
            onNodeWithTag(tag).performScrollTo().fetchSemanticsNode().let { assertTrue(it.touchBoundsInRoot.height >= 48f, tag) }
        }
    }

    @Test fun scrollingTheFilterPaneLeavesTheFeedsBarInPlace() = runComposeUiTest(1440, 700) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        val top = onNodeWithTag("feed-filter-action").getUnclippedBoundsInRoot().top

        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()

        onNodeWithTag("feed-filter-action").assertTopPositionInRootIsEqualTo(top)
        // why: a bar that came back on the way up would shrink the pane, and the pane would jump back to its focused row
        onNodeWithTag("feed-filter-type-VIDEO").performScrollTo().assertIsDisplayed()
    }

    @Test fun escapingTheOpenPaneClosesItAndRestoresTheHighlightsPane() = runComposeUiTest(1440, 900) {
        val lib = highlights()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
    }

    @Test fun backClosesTheOpenPaneAndDiscardsTheDraft() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { SystemBack { FeedScreen({}, onOpenSubscriptions = {}) } } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        waitUntil { filterHolds("feed-filter-source-other", Polarity.INCLUDE) }
        runOnIdle { systemBack() }
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun escapeInTheSearchFieldLeavesTheOpenPaneAlone() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        onNodeWithTag("bar-search").performClick()
        waitForIdle()
        // why: the Feed's search field is the one text field outside the filter pane; a matcher by place, not by order, survives a new field
        val field = onNode(hasSetTextAction() and !hasAnyAncestor(hasTestTag("feed-filter-pane")))
        field.performClick()
        waitForIdle()
        field.assertIsFocused()
        field.performTextInput("pod")
        waitForIdle()
        field.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("feed-filter-pane").assertExists()
    }

    @Test fun dismissingTheSheetByCancelReturnsFocusToTheFilterAction() = runComposeUiTest(411, 891) {
        val lib = seeded()
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) }
        }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-cancel"))
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-filter-cancel").performSemanticsAction(SemanticsActions.OnClick)
        waitForEditorClosed()
        waitUntil { onAllNodes(hasTestTag("feed-filter-action") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").assertIsFocused()
    }

    @Test fun closingThePaneReturnsFocusToTheFilterAction() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) }
        }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-close"))
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-filter-close").performSemanticsAction(SemanticsActions.OnClick)
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodes(hasTestTag("feed-filter-action") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").assertIsFocused()
    }

    @Test fun resizingFromExpandedToCompactWhileOpenShowsTheSheetWithTheSameDraft() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        var shell by mutableStateOf(testShell(rail = true))
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        pickFilter("feed-filter-type-PODCAST")
        shell = testShell()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-apply").performClick()
        waitForEditorClosed()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }
}
