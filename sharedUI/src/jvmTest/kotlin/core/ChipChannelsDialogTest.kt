package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categorySegment
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** #580: a long press, a secondary click or the accessibility action on a group or category chip lists its channels. */
@OptIn(ExperimentalTestApi::class)
class ChipChannelsDialogTest {
    private val lofi = Subscription("rss", "https://h/lofi", "Lofi beats")
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test fun chipInspectableFiresOnLongPress() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun chipInspectableFiresOnSecondaryClick() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun manualGroupChipLongPressOpensTheDialog() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun ruleGroupChipRightClickOpensTheDialog() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun autoCategoryChipLongPressFiresInspect() = runDesktopComposeUiTest(1000, 800) {
        var inspected: String? = null
        val chip = categorySegment(listOf("Xyzzy"), emptySet(), "Categories", onInspect = { inspected = it }) { }.chips.single()
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { chip.content() } }
        onNodeWithText("Xyzzy").performTouchInput { longClick() }
        waitForIdle()
        assertEquals("Xyzzy", inspected)
    }

    @Test fun autoCategoryChipRightClickFiresInspect() = runDesktopComposeUiTest(1000, 800) {
        var inspected: String? = null
        val chip = categorySegment(listOf("Xyzzy"), emptySet(), "Categories", onInspect = { inspected = it }) { }.chips.single()
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { chip.content() } }
        onNodeWithText("Xyzzy").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals("Xyzzy", inspected)
    }

    @Test fun userGroupDialogListsItsChannelsAndManageFocusesTheGroup() = runDesktopComposeUiTest(1000, 800) {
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
        onNodeWithText(s(Res.string.groups_edit)).performClick()
        assertEquals(GroupsFocus.UserGroup(group.id), managed)
    }

    @Test fun categoryDialogListsTheCategorysChannels() = runDesktopComposeUiTest(1000, 800) {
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

    @Test fun tappingAChannelOpensIt() = runDesktopComposeUiTest(1000, 800) {
        val db = testDatabase()
        val graph = testGraph(db)
        val group = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi))
            val id = graph.groups.create("Lofi", members = listOf(lofi.key))
            graph.groups.grouped().first().groups.first { it.id == id }
        }
        val grouped = runBlocking { graph.groups.grouped().first() }
        val opened = mutableListOf<ChannelRoute>()
        setContent {
            TestHost(graph, shell = testShell(expanded = true, openChannel = { opened += it })) {
                ChipChannelsDialog(grouped, emptyMap(), ChipInspect.UserGroup(group), onDismiss = {}, onManage = {})
            }
        }
        waitUntil { onAllNodesWithText("Lofi beats").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Lofi beats").performClick()
        waitUntil { opened.isNotEmpty() }
        assertEquals("rss", opened.single().source)
    }
}
