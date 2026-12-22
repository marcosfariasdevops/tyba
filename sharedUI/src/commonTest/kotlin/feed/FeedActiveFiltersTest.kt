package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_empty_no_subs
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

/** #1322 and #1463: the Feed's applied filter count, removable active-filter chips and both Clear filters actions. */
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

    private fun ComposeUiTest.openEditor(expanded: Boolean) {
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag(if (expanded) "feed-filter-pane" else "feed-filter-sheet"))
    }

    private fun ComposeUiTest.applyEditor() {
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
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
        waitUntilAtLeastOneExists(hasTestTag(tag))
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForToggle(tag, ToggleableState.On)
    }

    private fun ComposeUiTest.includeType(type: ContentType) {
        val tag = "feed-filter-type-${type.name}-include"
        waitUntilAtLeastOneExists(hasTestTag(tag))
        onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun ComposeUiTest.excludeType(type: ContentType) {
        val tag = "feed-filter-type-${type.name}-exclude"
        waitUntilAtLeastOneExists(hasTestTag(tag))
        onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun ComposeUiTest.includeFrequency(frequency: UploadFrequency) {
        val tag = "feed-filter-frequency-${frequency.name}-include"
        waitUntilAtLeastOneExists(hasTestTag(tag))
        onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun ComposeUiTest.setHideWatched() {
        val tag = "feed-filter-hide-watched"
        waitUntilAtLeastOneExists(hasTestTag(tag))
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForToggle(tag, ToggleableState.On)
    }

    @Test fun atZeroThereIsNoActiveFiltersRowOrBadgeAndTheEditorHasItsOwnButtons() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
        onNode(hasText("0") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertDoesNotExist()

        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-cancel").assertExists()
        onNodeWithTag("feed-filter-reset").assertExists()
        onNodeWithTag("feed-filter-apply").assertExists()
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
    }

    @Test fun withChoicesEachChoiceHasAChipAndAnExcludedOneReadsExcludePrefix() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        selectSource("other")
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        setHideWatched()
        applyEditor()

        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        onNodeWithTag("feed-active-source-other").assertExists()
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-type-PODCAST").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()
        onNodeWithTag("feed-active-hide-watched").assertExists()
        onNode(hasText("Exclude: Podcast") and hasAnyAncestor(hasTestTag("feed-active-type-PODCAST")), useUnmergedTree = true).assertExists()
        val excluded = runBlocking { getString(CoreRes.string.common_excluded) }
        val excludedChip = onNodeWithTag("feed-active-type-PODCAST")
        excludedChip.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, excluded))
        excludedChip.assertContentDescriptionEquals("Remove exclusion: Podcast")
        onNode(hasTestTag("feed-active-excluded") and hasAnyAncestor(hasTestTag("feed-active-type-PODCAST")), useUnmergedTree = true).assertExists()
        onNode(hasTestTag("feed-active-excluded") and hasAnyAncestor(hasTestTag("feed-active-type-VIDEO")), useUnmergedTree = true).assertDoesNotExist()
        val videoChip = onNodeWithTag("feed-active-type-VIDEO")
        videoChip.assertContentDescriptionEquals("Remove filter: Video")
        videoChip.assertHeightIsEqualTo(32.dp)
        videoChip.assertTouchHeightIsEqualTo(48.dp)
        videoChip.assertHasClickAction()
    }

    @Test fun removingByTapDeleteOrBackspaceRemovesOnlyThatChoice() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) }
        }
        openEditor(expanded = true)
        selectSource("other")
        includeType(ContentType.VIDEO)
        excludeType(ContentType.PODCAST)
        includeFrequency(UploadFrequency.DAILY)
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        waitUntilAtLeastOneExists(hasTestTag("feed-active-type-PODCAST"))

        onNodeWithTag("feed-active-type-PODCAST").performClick()

        waitUntil { onAllNodesWithTag("feed-active-type-PODCAST").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-source-other").assertExists()
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()

        runOnIdle { keyboard.use() }
        val frequency = onNodeWithTag("feed-active-frequency-DAILY")
        frequency.performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        frequency.performKeyInput { pressKey(Key.Delete) }

        waitUntil { onAllNodesWithTag("feed-active-frequency-DAILY").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-source-other").assertExists()
        val video = onNodeWithTag("feed-active-type-VIDEO")
        video.assertExists()
        video.performSemanticsAction(SemanticsActions.RequestFocus)
        waitForIdle()
        video.performKeyInput { pressKey(Key.Backspace) }

        waitUntil { onAllNodesWithTag("feed-active-type-VIDEO").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-source-other").assertExists()
    }

    @Test fun theRowClearButtonRemovesEveryChoiceIncludingTheSelectedGroup() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val groupId = runBlocking { lib.groups.create("Favorites", members = listOf(SubKey("rss", "pod"))) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = true)
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$groupId-include"))
        onNodeWithTag("feed-filter-group-$groupId-include").performScrollTo().performClick()
        includeType(ContentType.VIDEO)
        includeFrequency(UploadFrequency.DAILY)
        setHideWatched()
        applyEditor()

        waitUntilAtLeastOneExists(hasTestTag("feed-active-filters"))
        waitUntilAtLeastOneExists(hasTestTag("feed-active-group-$groupId"))
        onNodeWithTag("feed-active-type-VIDEO").assertExists()
        onNodeWithTag("feed-active-frequency-DAILY").assertExists()
        onNodeWithTag("feed-active-hide-watched").assertExists()

        onNodeWithTag("feed-active-clear").performClick()

        waitUntil { onAllNodesWithTag("feed-active-filters").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
        onNodeWithTag("feed-active-group-$groupId").assertDoesNotExist()
        onNodeWithTag("feed-active-type-VIDEO").assertDoesNotExist()
        waitUntilAtLeastOneExists(hasContentDescription("Pod upload", substring = true))
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun onACompactWindowTheEditorAppliesAndTheFilterActionShowsTheCount() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = false)
        selectSource("other")
        includeFrequency(UploadFrequency.DAILY)
        setHideWatched()
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-hide-watched"))

        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasContentDescription("Filters, 3 applied"))
        onNode(hasText("3") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
    }

    @Test fun fromMediumTheLabelledFilterButtonShowsTheCountAndItsContentDescription() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor(expanded = false)
        selectSource("other")
        includeFrequency(UploadFrequency.DAILY)
        setHideWatched()
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-hide-watched"))

        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        action.assert(hasContentDescription("Filters, 3 applied"))
        onNode(hasText("3") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
    }

    @Composable
    private fun QuickRow(applied: Int) = FeedQuickRow(listOf(MediaChoice(null)), MediaChipState.All, {}, applied, filtersOpen = false, onToggleFilters = {})

    @Test fun aPickedFamilyTheFeedHoldsNothingOfKeepsItsChip() = runComposeUiTest(411, 891) {
        setContent { TestHost(testGraph()) { FeedQuickRow(listOf(MediaChoice(null), MediaChoice(FeedKind.VIDEOS)), MediaChipState.Single(FeedKind.PODCASTS), {}, applied = 0, filtersOpen = false, onToggleFilters = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-media-PODCASTS"))
        onNodeWithTag("feed-media-PODCASTS").assertIsSelected()
        onNodeWithTag("feed-media-all").assertIsNotSelected()
    }

    @Test fun atNinetyNineTheCompactFilterBadgeShowsTheExactCount() = runComposeUiTest(411, 891) {
        setContent { TestHost(testGraph()) { QuickRow(99) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").assert(hasContentDescription("Filters, 99 applied"))
        onNode(hasText("99") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
        onNode(hasText("99+") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun aboveNinetyNineTheLabelledFilterBadgeShows99Plus() = runComposeUiTest(700, 900) {
        setContent { TestHost(testGraph(), shell = mediumShell()) { QuickRow(100) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").assert(hasContentDescription("Filters, 100 applied"))
        onNode(hasText("99+") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertExists()
        onNode(hasText("100") and hasAnyAncestor(hasTestTag("feed-filter-action")), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun withNoSubscriptionsSavedHideFinishedShowsNoChipOrFilterAction() = runComposeUiTest(1440, 900) {
        val lib = testGraph(testDatabase())
        runBlocking { lib.prefs.set(HideWatchedPref, true) }
        val empty = runBlocking { getString(Res.string.feed_empty_no_subs) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText(empty))
        onNodeWithTag("feed-filter-action").assertDoesNotExist()
        onNodeWithTag("feed-active-filters").assertDoesNotExist()
        onNodeWithTag("feed-active-hide-watched").assertDoesNotExist()
    }
}
