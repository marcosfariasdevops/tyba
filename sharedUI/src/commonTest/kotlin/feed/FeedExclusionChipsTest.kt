package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** #736: a tag's chip menu and the filter panel can exclude tags; exclusion wins and an excluded chip clears on tap. */
@OptIn(ExperimentalTestApi::class)
class FeedExclusionChipsTest : UiTest() {
    private val day = 24 * 60 * 60 * 1000L

    private fun seeded(): io.gitlab.marcosfariasdev.tyba.testing.TestGraph {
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

    @Test fun theFilterPanelExcludesATypeAndClearingItBringsItBack() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().isNotEmpty() }
        fun state(value: String) = waitUntil {
            onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.StateDescription) == value }
        }
        state("Off")
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("Included")
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        state("Excluded")
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        state("Off")
    }

    @Test fun longPressingAGroupChipExcludesItsChannelsAndTappingItClearsTheExclusion() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        val favorites = runBlocking { lib.db.groups().list() }.first { it.name == "Favorites" }.id
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-tag-group-$favorites").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-tag-group-$favorites").performTouchInput { longClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Exclude from Feed").performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
        onNodeWithTag("feed-tag-group-$favorites").performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun longPressingACategoryChipExcludesItsChannels() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-tag-category-Gaming").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-tag-category-Gaming").performTouchInput { longClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Exclude from Feed").performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }

    @Test fun theFilterPanelExcludesAFrequency() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-frequency-DAILY").fetchSemanticsNodes().isNotEmpty() }
        fun state(value: String) = waitUntil {
            onAllNodesWithTag("feed-filter-frequency-DAILY").fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.StateDescription) == value }
        }
        state("Off")
        onNodeWithTag("feed-filter-frequency-DAILY").performScrollTo().performClick()
        state("Included")
        onNodeWithTag("feed-filter-frequency-DAILY").performScrollTo().performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        state("Excluded")
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }

    @Test fun theFilterPanelExcludesACategory() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-category-Gaming").fetchSemanticsNodes().isNotEmpty() }
        fun state(value: String) = waitUntil {
            onAllNodesWithTag("feed-filter-category-Gaming").fetchSemanticsNodes().any { it.config.getOrNull(SemanticsProperties.StateDescription) == value }
        }
        state("Off")
        onNodeWithTag("feed-filter-category-Gaming").performScrollTo().performClick()
        state("Included")
        onNodeWithTag("feed-filter-category-Gaming").performScrollTo().performClick()
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        state("Excluded")
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }

    @Test fun longPressingAPanelTypeRowOpensTheChannelsDialog() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performTouchInput { longClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-tag-action").assertExists()
    }

    @Test fun rightClickingAPanelFrequencyRowOpensTheChannelsDialog() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-frequency-DAILY").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-frequency-DAILY").performScrollTo().performMouseInput { rightClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-tag-action").assertExists()
    }

    @Test fun theFilterPanelCyclesTagsAndKeepsOneIncludedGroup() = runComposeUiTest(400, 900) {
        val lib = seeded()
        val groups = runBlocking { lib.db.groups().list() }
        val favorites = groups.first { it.name == "Favorites" }.id
        val talk = groups.first { it.name == "Talk" }.id
        setContent {
            TestHost(lib, shell = testShell()) {
                CompositionLocalProvider(LocalCompactWindow provides true) { FeedScreen({}, onOpenSubscriptions = {}) }
            }
        }
        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().isNotEmpty() }
        fun state(tag: String, value: String, toggle: ToggleableState) = waitUntil {
            onAllNodesWithTag(tag).fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == value &&
                    it.config.getOrNull(SemanticsProperties.ToggleableState) == toggle
            }
        }
        state("feed-filter-type-PODCAST", "Off", ToggleableState.Off)
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("feed-filter-type-PODCAST", "Included", ToggleableState.On)
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("feed-filter-type-PODCAST", "Excluded", ToggleableState.Indeterminate)
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("feed-filter-type-PODCAST", "Off", ToggleableState.Off)
        onNodeWithTag("feed-filter-group-$favorites").performScrollTo().performClick()
        state("feed-filter-group-$favorites", "Included", ToggleableState.On)
        onNodeWithTag("feed-filter-group-$talk").performScrollTo().performClick()
        state("feed-filter-group-$talk", "Included", ToggleableState.On)
        state("feed-filter-group-$favorites", "Off", ToggleableState.Off)
    }

    @Test fun theInspectCustomActionOpensTheChannelsDialog() = runComposeUiTest(1600, 900) {
        val lib = seeded()
        val favorites = runBlocking { lib.db.groups().list() }.first { it.name == "Favorites" }.id
        val inspect = runBlocking { getString(CoreRes.string.groups_channels) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodesWithTag("feed-tag-group-$favorites").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-tag-group-$favorites").performCustomAccessibilityActionWithLabel(inspect)
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
    }
}
