package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categorySegment
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** #580: a long press, a secondary click or the accessibility action on a group or category chip lists its channels. */
@OptIn(ExperimentalTestApi::class)
class ChipChannelsDialogTest : UiTest() {
    private val lofi = Subscription("rss", "https://h/lofi", "Lofi beats")
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test fun chipInspectableFiresOnLongPress() = runComposeUiTest(1000, 800) {
        var fired = 0
        setContent {
            TestHost(testGraph()) {
                Text("chip", Modifier.size(80.dp).chipInspectable("k", "Inspect") { fired++ })
            }
        }
        onNodeWithText("chip").performTouchInput { longClick() }
        waitForIdle()
        assertEquals(1, fired)
    }

    @Test fun chipInspectableFiresOnSecondaryClick() = runComposeUiTest(1000, 800) {
        var fired = 0
        setContent {
            TestHost(testGraph()) {
                Text("chip", Modifier.size(80.dp).chipInspectable("k", "Inspect") { fired++ })
            }
        }
        onNodeWithText("chip").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(1, fired)
    }

    @Test fun manualGroupChipLongPressOpensTheDialog() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.create("Lofi", members = listOf(lofi.key))
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithText("Lofi").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Lofi").performTouchInput { longClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-channels-dialog").assertExists()
    }

    @Test fun ruleGroupChipRightClickOpensTheDialog() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.create("Beats", rule = GroupRule(setOf(RuleField.NAME), "lofi"))
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithText("Beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Beats").performMouseInput { rightClick() }
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-channels-dialog").assertExists()
    }

    @Test fun autoCategoryChipLongPressFiresInspect() = runComposeUiTest(1000, 800) {
        var inspected: String? = null
        val chip = categorySegment(listOf("Xyzzy"), emptySet(), "Categories", onInspect = { inspected = it }) { }.chips.single()
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { chip.content() } }
        onNodeWithText("Xyzzy").performTouchInput { longClick() }
        waitForIdle()
        assertEquals("Xyzzy", inspected)
    }

    @Test fun autoCategoryChipRightClickFiresInspect() = runComposeUiTest(1000, 800) {
        var inspected: String? = null
        val chip = categorySegment(listOf("Xyzzy"), emptySet(), "Categories", onInspect = { inspected = it }) { }.chips.single()
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { chip.content() } }
        onNodeWithText("Xyzzy").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals("Xyzzy", inspected)
    }

    @Test fun userGroupDialogListsItsChannelsAndManageFocusesTheGroup() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val group = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            val id = graph.groups.create("Lofi", members = listOf(lofi.key))
            graph.groups.grouped().first().groups.first { it.id == id }
        }
        val grouped = runBlocking { graph.groups.grouped().first() }
        var managed: GroupsFocus? = null
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChipChannelsDialog(grouped, emptyMap(), ChipInspect.UserGroup(group), onDismiss = {}, onManage = { managed = it })
            }
        }
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.groups_edit)).performClick()
        assertEquals(GroupsFocus.UserGroup(group.id), managed)
    }

    @Test fun categoryDialogListsTheCategorysChannels() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val group = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            val id = db.groups().insert(Group(name = "Gaming", position = 9, autoCategory = "gaming"))
            db.groups().addMembers(listOf(GroupMember(id, lofi.source, lofi.creatorId)))
            graph.groups.grouped().first().groups.first { it.id == id }
        }
        val grouped = runBlocking { graph.groups.grouped().first() }
        val categoriesOf = runBlocking { graph.groups.channelCategories().first() }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChipChannelsDialog(grouped, categoriesOf, ChipInspect.AutoCategory(group.autoCategory!!), onDismiss = {}, onManage = {})
            }
        }
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Lofi beats").assertCountEquals(1)
        onNodeWithText("Alpha").assertDoesNotExist()
    }

    @Test fun tappingAChannelOpensIt() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val group = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi))
            val id = graph.groups.create("Lofi", members = listOf(lofi.key))
            graph.groups.grouped().first().groups.first { it.id == id }
        }
        val grouped = runBlocking { graph.groups.grouped().first() }
        val stack = NavState()
        setContent {
            TestHost(graph, shell = testShell(expanded = true, stack = stack)) {
                ChipChannelsDialog(grouped, emptyMap(), ChipInspect.UserGroup(group), onDismiss = {}, onManage = {})
            }
        }
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Lofi beats").performClick()
        waitUntil { stack.channels.isNotEmpty() }
        assertEquals("rss", stack.channels.single().source)
    }

    @Test fun theTagMenuActionExcludesAndThenIncludesTheTag() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val group = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            val id = graph.groups.create("Lofi", members = listOf(lofi.key))
            graph.groups.grouped().first().groups.first { it.id == id }
        }
        val grouped = runBlocking { graph.groups.grouped().first() }
        var excluded by mutableStateOf(false)
        var changes = 0
        var dismissed = 0
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChipChannelsDialog(grouped, emptyMap(), ChipInspect.UserGroup(group), onDismiss = { dismissed++ }, onManage = {}, excluded = excluded, onSetExcluded = {
                    excluded = it
                    changes++
                })
            }
        }
        waitUntil { onAllNodesWithText("Exclude from Feed").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Exclude from Feed").performClick()
        assertEquals(true, excluded)
        assertEquals(1, changes)
        assertEquals(1, dismissed)
        waitUntil { onAllNodesWithText("Include").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Include").performClick()
        assertEquals(false, excluded)
        assertEquals(2, changes)
    }

    @Test fun typeAndFrequencyMenusListTheirChannelsWithoutGroupManagement() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val grouped = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.grouped().first()
        }
        var target by mutableStateOf<ChipInspect>(ChipInspect.Type(ContentType.VIDEO))
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChipChannelsDialog(
                    grouped,
                    emptyMap(),
                    target,
                    onDismiss = {},
                    onManage = {},
                    typesOf = mapOf(lofi.key to setOf(HeldType(ContentType.VIDEO, series = false)), alpha.key to setOf(HeldType(ContentType.PODCAST, series = false))),
                    frequenciesOf = mapOf(lofi.key to UploadFrequency.DAILY, alpha.key to UploadFrequency.WEEKLY),
                )
            }
        }
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertDoesNotExist()
        onNodeWithText(s(CoreRes.string.groups_edit)).assertDoesNotExist()
        target = ChipInspect.Frequency(UploadFrequency.WEEKLY)
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Lofi beats").assertDoesNotExist()
    }

    @Test fun aChannelIsListedUnderSeriesByItsEpisodesAndUnderVideoByItsOtherVideos() = runComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val typesOf = mapOf(lofi.key to setOf(HeldType(ContentType.VIDEO, series = false)), alpha.key to setOf(HeldType(ContentType.VIDEO, series = true)))
        val grouped = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.grouped().first()
        }
        var target by mutableStateOf<ChipInspect>(ChipInspect.Series)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChipChannelsDialog(grouped, emptyMap(), target, onDismiss = {}, onManage = {}, typesOf = typesOf)
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Lofi beats").assertDoesNotExist()
        target = ChipInspect.Type(ContentType.VIDEO)
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertDoesNotExist()
    }
}
