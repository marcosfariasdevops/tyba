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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** #1321: the Feed's filter panel is a bottom sheet below the expanded width class and a side pane from it. */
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
            lib.db.feed().upsertAll(items)
        }
    }

    private fun mediumShell() = Shell(
        Navigator(NavState(), Overlays(PlayerSheet())),
        NavigationSuiteType.ShortNavigationBarCompact,
        windowInfo(700, 800),
    )

    @Test fun compactSheetShowsThePanelAndShowResultsHidesItKeepingTheEdit() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNode(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-sheet")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-filter-show-results").assertExists()
        onNodeWithText("Show results").assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-sheet").assertDoesNotExist()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun onACompactWindowTheFilterActionIsAnIconButtonAndSelectedWhileOpen() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasContentDescription("Filters"))
        action.assertIsNotSelected()
        onNodeWithText("Filters").assertDoesNotExist()
        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-action").assertIsSelected()
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-action").assertIsNotSelected()
    }

    @Test fun fromMediumTheFilterActionIsALabelledButtonAndSelectedWhileOpen() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        action.assertIsNotSelected()
        onNodeWithText("Filters").assertExists()
        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-action").assertIsSelected()
    }

    @Test fun theHideFinishedRowShowsItsLabelAndHelp() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithText("Hide finished").assertExists()
        onNodeWithText("Hide watched").assertDoesNotExist()
        val help = runBlocking { getString(CoreRes.string.help_for, "Hide finished") }
        onNodeWithContentDescription(help).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(
            "Hides items you finished: a video or episode watched to the end or marked watched, a comic chapter or book read to the end, an audiobook's last part. Live streams never count as finished.",
        ).assertExists()
    }

    @Test fun aSourceRowShowsItsSourceIconBesideTheName() = runComposeUiTest(1440, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.extensions().insertRepos(listOf(Repo("https://r.example/index.json", "k")))
            val manifest = """{"id":"rss","name":"RSS","version":"1","minApi":"2.0.0","audience":"general","domains":[],"capabilities":[],"icon":"data:image/png;base64,iVBORw0KGgoA"}"""
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r.example/index.json", "RSS", "1", manifest, "", "sig", 0))
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-rss"))
        waitUntil {
            onAllNodes(
                hasContentDescription("Podcast / RSS") and hasAnyAncestor(hasTestTag("feed-filter-source-rss")),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        onNode(
            hasText("Podcast / RSS") and hasAnyAncestor(hasTestTag("feed-filter-source-rss")),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test fun theInspectCustomActionOnATypeRowOpensTheChannelsDialogOfferingExclusion() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val inspect = runBlocking { getString(CoreRes.string.groups_channels) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performCustomAccessibilityActionWithLabel(inspect)
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-tag-action").assertExists()
        onNodeWithText("Exclude from Feed").assertExists()
        onNodeWithTag("chip-tag-action").performClick()
        waitUntil {
            onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == "Excluded"
            }
        }
    }

    @Test fun onAnExpandedWindowTheFilterPaneReplacesHighlightsAndClosingRestoresThePick() = runComposeUiTest(1440, 900) {
        val lib = highlights()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-VIDEOS"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-VIDEOS").performClick()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntil { onAllNodesWithTag("feed-highlights-pane").fetchSemanticsNodes().isEmpty() }
        onNode(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-pane")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-filter-close").assertExists()
        onNodeWithContentDescription("Close filters").assertExists()
        onNodeWithTag("feed-filter-close").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()
    }

    @Test fun closingTheFilterPaneInTheUnifiedLayoutLeavesOnlyTheGrid() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Vid upload", substring = true))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        onNodeWithTag("feed-filter-close").performClick()
        // why: the grid's pane handle animates out with the side pane, so it is awaited with the panes, not asserted the frame they empty
        waitUntil {
            listOf("feed-filter-pane", "feed-highlights-pane", "feed-grid-pane-handle").all { tag ->
                onAllNodesWithTag(tag).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty }
            }
        }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun everyTappablePanelRowIsAtLeast48DpTall() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-rss"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        listOf("feed-filter-type-PODCAST", "feed-filter-source-rss", "feed-filter-hide-watched").forEach { tag ->
            onNodeWithTag(tag).performScrollTo().assertHeightIsAtLeast(48.dp)
        }
    }

    @Test fun escapingTheOpenPaneClosesItAndRestoresTheHighlightsPane() = runComposeUiTest(1440, 900) {
        val lib = highlights()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
    }

    @Test fun backClosesTheOpenPane() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { SystemBack { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        runOnIdle { systemBack() }
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun escapeInTheSearchFieldLeavesTheOpenPaneAlone() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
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

    @Test fun dismissingTheSheetReturnsFocusToTheFilterAction() = runComposeUiTest(411, 891) {
        val lib = seeded()
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-show-results"))
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-filter-show-results").performSemanticsAction(SemanticsActions.OnClick)
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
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
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-close"))
        runOnIdle { keyboard.use() }
        onNodeWithTag("feed-filter-close").performSemanticsAction(SemanticsActions.OnClick)
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodes(hasTestTag("feed-filter-action") and isFocused()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").assertIsFocused()
    }

    @Test fun resizingFromExpandedToCompactWhileOpenShowsTheSheetWithTheSameSelection() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        var shell by mutableStateOf(testShell(rail = true))
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        fun state(value: String) = waitUntil {
            onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == value
            }
        }
        state("Off")
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("Included")
        shell = testShell()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        state("Included")
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }
}
