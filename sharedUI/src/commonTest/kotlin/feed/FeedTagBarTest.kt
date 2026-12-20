package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.within
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_excluded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_has_rule
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** #1319: the Feed's tag bar scrolls its chips and keeps the filter action at its trailing end. */
@OptIn(ExperimentalTestApi::class)
class FeedTagBarTest : UiTest() {
    @Test fun withManyGroupsAndCategoriesTheBarScrollsAndTheFilterActionStaysShown() = runComposeUiTest(1000, 800) {
        val groups = (1..30).map { Group(it.toLong(), "Group $it", it - 1) }
        val categories = (1..30).map { "Category $it" }
        val scope = FeedFilter().within(ScopeChoices(groups, CategoryMode.VIDEO, categories))
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.width(360.dp)) {
                    FeedTagBar(scope, {}, {}, filterAction = {
                        FilledTonalIconButton({}, Modifier.testTag("feed-filter-action")) { Icon(Icons.Default.FilterList, null) }
                    })
                }
            }
        }
        onNodeWithTag("feed-filter-action").assertIsDisplayed()
        onNodeWithTag("feed-tag-category-Category 30").assertDoesNotExist()

        onNode(hasScrollAction()).performScrollToNode(hasTestTag("feed-tag-category-Category 30"))
        onNodeWithTag("feed-tag-category-Category 30").assertIsDisplayed()
        onNodeWithTag("feed-filter-action").assertIsDisplayed()
    }

    @Test fun withNoGroupsOrCategoriesTheFilterActionSitsAtTheTrailingEnd() = runComposeUiTest(1000, 800) {
        val scope = FeedFilter().within(ScopeChoices(emptyList(), CategoryMode.VIDEO, emptyList()))
        val margin = testShell().window.windowMargin
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.width(360.dp).testTag("feed-tag-bar")) {
                    FeedTagBar(scope, {}, {}, filterAction = {
                        FilledTonalIconButton({}, Modifier.testTag("feed-filter-action")) { Icon(Icons.Default.FilterList, null) }
                    })
                }
            }
        }
        val bar = onNodeWithTag("feed-tag-bar").getBoundsInRoot()
        val action = onNodeWithTag("feed-filter-action").getBoundsInRoot()
        // why: Material's 40 dp tonal icon button sits centred in its 48 dp touch target, so its visual edge is 4 dp inside the margin
        assertEquals((bar.right - margin - Spacing.xs).value, action.right.value, 0.5f)
        onNodeWithTag("feed-tag-all").assertDoesNotExist()
    }

    @Test fun allTagsClearsOnlyGroupAndCategoryPicks() = runComposeUiTest(1000, 800) {
        val groups = listOf(Group(1, "News", 0), Group(2, "Music", 1))
        val choices = ScopeChoices(groups, CategoryMode.VIDEO, listOf("Gaming", "Tech"))
        val initial = FeedFilter(
            groupId = 1,
            types = setOf(ContentType.VIDEO),
            sources = setOf("rss"),
            categories = setOf("Gaming"),
            frequencies = setOf(UploadFrequency.DAILY),
            subscriptions = setOf(SubKey("rss", "v")),
            excludedGroups = setOf(2),
            excludedTypes = setOf(ContentType.PODCAST),
            excludedCategories = setOf("Tech"),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        )
        var filter by mutableStateOf(initial)
        val graph = testGraph()
        setContent {
            val scope = filter.within(choices)
            TestHost(graph) { FeedTagBar(scope, {}, { filter = it }, filterAction = {}) }
        }
        onNodeWithTag("feed-tag-all").assertIsNotSelected()
        onNodeWithTag("feed-tag-all").performClick()
        waitForIdle()
        assertEquals(
            initial.copy(groupId = null, excludedGroups = emptySet(), categories = emptySet(), excludedCategories = emptySet()),
            filter,
        )
        onNodeWithTag("feed-tag-all").assertIsSelected()
    }

    @Test fun oneGroupIsIncludedAtATimeAndSeveralCategoriesCanBe() = runComposeUiTest(1000, 800) {
        val groups = listOf(Group(1, "News", 0), Group(2, "Music", 1))
        val choices = ScopeChoices(groups, CategoryMode.VIDEO, listOf("Gaming", "Tech"))
        var filter by mutableStateOf(FeedFilter())
        val graph = testGraph()
        setContent {
            val scope = filter.within(choices)
            TestHost(graph) { FeedTagBar(scope, {}, { filter = it }, filterAction = {}) }
        }
        onNodeWithTag("feed-tag-group-1").performClick()
        waitForIdle()
        assertEquals(1L, filter.groupId)
        onNodeWithTag("feed-tag-group-1").assertIsSelected()
        onNodeWithTag("feed-tag-group-2").performClick()
        waitForIdle()
        assertEquals(2L, filter.groupId)
        onNodeWithTag("feed-tag-group-1").assertIsNotSelected()
        onNodeWithTag("feed-tag-group-2").assertIsSelected()
        onNodeWithTag("feed-tag-category-Gaming").performClick()
        waitForIdle()
        onNodeWithTag("feed-tag-category-Tech").performClick()
        waitForIdle()
        assertEquals(setOf("Gaming", "Tech"), filter.categories)
        onNodeWithTag("feed-tag-category-Gaming").assertIsSelected()
        onNodeWithTag("feed-tag-category-Tech").assertIsSelected()
    }

    @Test fun aSmartGroupShowsTheSparkle() = runComposeUiTest(1000, 800) {
        val groups = listOf(
            Group(1, "Manual", 0),
            Group(2, "Smart", 1, ruleFields = setOf(RuleField.NAME), ruleText = "news"),
        )
        val scope = FeedFilter().within(ScopeChoices(groups, CategoryMode.VIDEO, listOf("Gaming")))
        val rule = runBlocking { getString(CoreRes.string.groups_has_rule) }
        setContent { TestHost(testGraph()) { FeedTagBar(scope, {}, {}, filterAction = {}) } }
        onNode(hasContentDescription(rule) and hasAnyAncestor(hasTestTag("feed-tag-group-2")), useUnmergedTree = true).assertExists()
        onNode(hasContentDescription(rule) and hasAnyAncestor(hasTestTag("feed-tag-group-1")), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun anExcludedChipHasTheExcludedStateDescription() = runComposeUiTest(1000, 800) {
        val groups = listOf(Group(1, "News", 0))
        val scope = FeedFilter(excludedGroups = setOf(1), excludedCategories = setOf("Gaming"))
            .within(ScopeChoices(groups, CategoryMode.VIDEO, listOf("Gaming")))
        val excluded = runBlocking { getString(CoreRes.string.common_excluded) }
        setContent { TestHost(testGraph()) { FeedTagBar(scope, {}, {}, filterAction = {}) } }
        val matcher = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, excluded)
        onNodeWithTag("feed-tag-group-1").assert(matcher)
        onNodeWithTag("feed-tag-category-Gaming").assert(matcher)
    }
}
