package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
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
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** #1322: the Feed's applied filter count, removable active-filter chips and both Clear filters actions. */
@OptIn(ExperimentalTestApi::class)
class FeedActiveFiltersTest : UiTest() {
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun seeded(): TestGraph = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = 7 * day, family = "PODCAST"))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid", uploadGapMillis = hour, family = "VIDEO"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        lib
    }

    private fun mediumShell() = Shell(
        Navigator(NavState(), Overlays(PlayerSheet())),
        NavigationSuiteType.ShortNavigationBarCompact,
        windowInfo(700, 800),
    )

    private fun ComposeUiTest.openPanel() {
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
    }

    private fun ComposeUiTest.closePanel(expanded: Boolean) {
        if (expanded) {
            onNodeWithTag("feed-filter-close").performClick()
            waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        } else {
            onNodeWithTag("feed-filter-show-results").performClick()
            waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        }
    }

    private fun ComposeUiTest.waitForState(tag: String, value: String) {
        waitUntil {
            onAllNodesWithTag(tag).fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == value
            }
        }
    }

    private fun ComposeUiTest.waitForToggle(tag: String, value: ToggleableState) {
        waitUntil {
            onAllNodesWithTag(tag).fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.ToggleableState) == value
            }
        }
    }

    private fun ComposeUiTest.selectSource(source: String) {
        val tag = "feed-filter-source-$source"
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForToggle(tag, ToggleableState.On)
    }

    private fun ComposeUiTest.includeType(type: ContentType) {
        val tag = "feed-filter-type-${type.name}"
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForState(tag, "Included")
    }

    private fun ComposeUiTest.excludeType(type: ContentType) {
        val tag = "feed-filter-type-${type.name}"
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForState(tag, "Included")
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForState(tag, "Excluded")
    }

    private fun ComposeUiTest.includeFrequency(frequency: UploadFrequency) {
        val tag = "feed-filter-frequency-${frequency.name}"
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForState(tag, "Included")
    }

    private fun ComposeUiTest.setHideWatched() {
        val tag = "feed-filter-hide-watched"
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForToggle(tag, ToggleableState.On)
    }

    @Test fun atZeroThereIsNoActiveFiltersRowOrBadgeAndThePanelShowsNoCountOrClear() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
        onNode(hasText("0") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertDoesNotExist()

        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        onNode(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-sheet")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-filter-clear").assertDoesNotExist()
    }

    @Test fun withChoicesEachChoiceHasAChipAndAnExcludedOneShowsAsExcluded() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        selectSource("other")
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        setHideWatched()
        closePanel(expanded = true)

        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        onNodeWithTag("feed-active-source-other").assertExists()
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-type-PODCAST").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()
        onNodeWithTag("feed-active-hide-watched").assertExists()
        val excluded = runBlocking { getString(CoreRes.string.common_excluded) }
        onNodeWithTag("feed-active-type-PODCAST").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, excluded))
        onNodeWithTag("feed-active-type-VIDEO").assert(hasContentDescription("Remove filter: Videos"))
        onNodeWithTag("feed-active-type-PODCAST").assert(hasContentDescription("Remove exclusion: Podcasts"))
    }

    @Test fun removingByCloseIconAndByDeleteKeyRemovesOnlyThatChoice() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        selectSource("other")
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        closePanel(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        waitUntilAtLeastOneExists(hasTestTag("feed-active-type-PODCAST"))

        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("feed-active-type-PODCAST")), useUnmergedTree = true).performClick()

        waitUntil { onAllNodesWithTag("feed-active-type-PODCAST").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-source-other").assertExists()
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()

        val frequency = onNodeWithTag("feed-active-frequency-DAILY")
        frequency.performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        frequency.performKeyInput { pressKey(Key.Delete) }

        waitUntil { onAllNodesWithTag("feed-active-frequency-DAILY").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-source-other").assertExists()
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
    }

    @Test fun theRowClearButtonRemovesEveryChoiceAndKeepsASelectedTagChip() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val groupId = runBlocking { lib.groups.create("Favorites", members = listOf(SubKey("rss", "pod"))) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        closePanel(expanded = true)

        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        waitUntilAtLeastOneExists(hasTestTag("feed-tag-group-$groupId"))
        onNodeWithTag("feed-tag-group-$groupId").performClick()
        waitUntil {
            onAllNodesWithTag("feed-tag-group-$groupId").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.Selected) == true
            }
        }
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-type-PODCAST").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()

        onNodeWithTag("feed-active-clear").performClick()

        waitUntil { onAllNodesWithTag("feed-active-filters").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
        onNodeWithTag("feed-active-type-VIDEO").assertDoesNotExist()
        onNodeWithTag("feed-tag-group-$groupId").assertIsSelected()
    }

    @Test fun onACompactWindowTheSheetTitleAndTheFilterActionShowTheCount() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        selectSource("other")
        includeType(ContentType.VIDEO)
        setHideWatched()
        waitUntil {
            onAllNodes(hasText("Filters (3)") and hasAnyAncestor(hasTestTag("feed-filter-sheet")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("feed-filter-clear").assertExists()
        closePanel(expanded = false)
        waitUntilAtLeastOneExists(hasTestTag("feed-active-hide-watched"))

        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasContentDescription("Filters, 3 applied"))
        onNode(hasText("3") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
    }

    @Test fun fromMediumTheLabelledFilterButtonShowsTheCountAndItsContentDescription() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        selectSource("other")
        includeType(ContentType.VIDEO)
        setHideWatched()
        closePanel(expanded = false)
        waitUntilAtLeastOneExists(hasTestTag("feed-active-hide-watched"))

        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        action.assert(hasContentDescription("Filters, 3 applied"))
        onNode(hasText("3") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
    }

    @Test fun thePaneTitleShowsTheCountAndItsClearButtonClearsAppliedChoices() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openPanel()
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        waitUntil {
            onAllNodes(hasText("Filters (3)") and hasAnyAncestor(hasTestTag("feed-filter-pane")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val clear = onNodeWithTag("feed-filter-clear")
        clear.assertExists()
        clear.assert(hasText("Clear filters"))
        clear.performClick()

        waitUntil {
            onAllNodes(hasText("Filters (3)") and hasAnyAncestor(hasTestTag("feed-filter-pane")), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() &&
                onAllNodes(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-pane")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("feed-filter-clear").assertDoesNotExist()
        closePanel(expanded = true)
        waitUntil { onAllNodesWithTag("feed-active-filters").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
    }
}
