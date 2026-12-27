package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.filterHolds
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** #736 and #1463: the filter editor hides types, frequencies, categories and groups with its switch on Hide. */
@OptIn(ExperimentalTestApi::class)
class FeedExclusionChipsTest : UiTest() {
    private val day = 24 * 60 * 60 * 1000L

    private fun seeded(): TestGraph {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.prefs.set(AutoCategoryPref, true)
            db.subscriptions().upsert(Subscription("rss", "v", "Video channel", category = "Gaming", uploadGapMillis = day, family = "VIDEO"))
            db.subscriptions().upsert(Subscription("rss", "p", "Podcast channel", category = "Tech", uploadGapMillis = 7 * day, family = "PODCAST"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "v1", "v", "Video channel", ContentType.VIDEO, "Vid upload", "u1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("rss", "p1", "p", "Podcast channel", ContentType.PODCAST, "Pod upload", "u2", publishedAtMillis = now - 1_000, fetchedAtMillis = now),
                ),
            )
            lib.groups.create("Favorites", members = listOf(SubKey("rss", "v")))
            lib.groups.create("Talk", members = listOf(SubKey("rss", "p")))
        }
        return lib
    }

    private fun ComposeUiTest.openEditor() {
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
    }

    private fun ComposeUiTest.applyEditor() {
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun theEditorExcludesATypeAndClearingTheAppliedChipBringsItBack() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        pickFilter("feed-filter-type-PODCAST", Polarity.EXCLUDE)
        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-type-PODCAST"))
        onNode(hasText("No Podcasts") and hasAnyAncestor(hasTestTag("feed-active-type-PODCAST")), useUnmergedTree = true).assertExists()

        onNodeWithTag("feed-active-type-PODCAST").performClick()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        waitUntil { onAllNodesWithTag("feed-active-type-PODCAST").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun aHiddenFrequencyLeavesTheListAndItsAppliedChipSaysNo() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-DAILY"))
        pickFilter("feed-filter-frequency-DAILY", Polarity.EXCLUDE)
        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-frequency-DAILY"))
        onNode(hasText("No Daily") and hasAnyAncestor(hasTestTag("feed-active-frequency-DAILY")), useUnmergedTree = true).assertExists()
    }

    @Test fun aHiddenCategoryLeavesTheListAndItsAppliedChipSaysNo() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-category-Gaming"))
        pickFilter("feed-filter-category-Gaming", Polarity.EXCLUDE)
        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-category-Gaming"))
        onNode(hasText("No Gaming") and hasAnyAncestor(hasTestTag("feed-active-category-Gaming")), useUnmergedTree = true).assertExists()
    }

    @Test fun aHiddenGroupLeavesTheListAndItsAppliedChipUsesItsName() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        val favorites = runBlocking { lib.db.groups().list() }.first { it.name == "Favorites" }.id
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$favorites"))
        pickFilter("feed-filter-group-$favorites", Polarity.EXCLUDE)
        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-group-$favorites"))
        onNode(hasText("No Favorites") and hasAnyAncestor(hasTestTag("feed-active-group-$favorites")), useUnmergedTree = true).assertExists()

        onNodeWithTag("feed-active-group-$favorites").performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun excludingFromALongPressedTypeRowsDialogEditsTheDraftAndNotTheList() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performTouchInput { longClick() }
        waitUntilAtLeastOneExists(hasTestTag("chip-channels-dialog"))
        onNodeWithTag("chip-tag-action").performClick()

        waitUntil { filterHolds("feed-filter-type-PODCAST", Polarity.EXCLUDE) }
        onNodeWithTag("chip-channels-dialog").assertDoesNotExist()
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        onNodeWithTag("feed-active-type-PODCAST").assertDoesNotExist()

        applyEditor()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun rightClickingAFrequencyRowOpensTheChannelsDialog() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-DAILY"))
        onNodeWithTag("feed-filter-frequency-DAILY").performScrollTo().performMouseInput { rightClick() }
        waitUntilAtLeastOneExists(hasTestTag("chip-channels-dialog"))
        onNodeWithTag("chip-tag-action").assertExists()
    }

    @Test fun theInspectCustomActionOpensAGroupChipsChannelsDialog() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        val favorites = runBlocking { lib.db.groups().list() }.first { it.name == "Favorites" }.id
        val inspect = runBlocking { getString(CoreRes.string.groups_channels) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$favorites"))
        onNodeWithTag("feed-filter-group-$favorites").performCustomAccessibilityActionWithLabel(inspect)
        waitUntilAtLeastOneExists(hasTestTag("chip-channels-dialog"))
        onNodeWithTag("chip-tag-action").performClick()
        waitUntil { filterHolds("feed-filter-group-$favorites", Polarity.EXCLUDE) }
    }

    @Test fun onlyOneGroupCanBeIncludedAtATime() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        val groups = runBlocking { lib.db.groups().list() }
        val favorites = groups.first { it.name == "Favorites" }.id
        val talk = groups.first { it.name == "Talk" }.id
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        openEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-group-$favorites"))
        pickFilter("feed-filter-group-$favorites")
        pickFilter("feed-filter-group-$talk")
        applyEditor()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-group-$talk"))
        onNodeWithTag("feed-active-group-$favorites").assertDoesNotExist()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }
}
