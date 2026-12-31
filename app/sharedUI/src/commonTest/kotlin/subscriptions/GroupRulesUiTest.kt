package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_channels_none
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_left_out_in
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_open_channel
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_invalid
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_matching
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_rule_regex
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_selected_count
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_unban_a11y
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_groups_menu
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_reason_added
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_reason_matched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_manage_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_confirm
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupRulesUiTest : UiTest() {
    private val lofi = Subscription("rss", "https://h/lofi", "Lofi beats")
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val name = setOf(RuleField.NAME)

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }
    private fun plural(r: PluralStringResource, n: Int) = runBlocking { getPluralString(r, n, n) }

    @Test
    fun subscriptionsGroupsDialogBansAMatchAndAddsAPick() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        val (rule, plain) = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.create("Lofi", rule = GroupRule(name, "lofi")) to graph.groups.create("Plain")
        }
        setContent { TestHost(graph) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithText("Lofi beats", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Lofi beats", useUnmergedTree = true).onFirst().performTouchInput { longClick() }
        onNodeWithText(s(SubscriptionsRes.string.subs_groups_menu)).performClick()
        waitUntil { onAllNodesWithTag("group-tick").fetchSemanticsNodes().size == 2 }
        onNodeWithText(s(CoreRes.string.groups_reason_matched)).assertExists()
        onAllNodesWithTag("group-tick")[0].assertIsOn().performClick()
        onAllNodesWithTag("group-tick")[1].assertIsOff().performClick()
        onNodeWithText(s(CoreRes.string.groups_reason_added)).assertExists()
        onNodeWithText(s(CoreRes.string.common_save)).performClick()
        waitUntil { runBlocking { db.groups().bansOf(rule).isNotEmpty() && db.groups().membersOf(plain).isNotEmpty() } }
        assertEquals(listOf(GroupBan(rule, lofi.source, lofi.creatorId)), runBlocking { db.groups().bansOf(rule) })
    }

    @Test
    fun subscribeDialogTicksMatchingGroupsAndUntickingBans() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        val rule = runBlocking { graph.groups.create("Beats", rule = GroupRule(name, "beats")) }
        val model = runBlocking { graph.groups.grouped().first() }
        val creator = CreatorRef("c", "Lofi Beats")
        setContent { TestHost(graph) { SubscribeDialog(model, "none.ext", creator, onDismiss = {}) { ticked, pending -> graph.subscriptions.subscribe("none.ext", creator, ticked, pending) } } }
        waitUntil { onAllNodesWithTag("group-tick").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("group-tick").assertIsOn()
        onNodeWithText(s(CoreRes.string.groups_reason_matched)).assertExists()
        onNodeWithTag("group-tick").performClick().assertIsOff()
        onNodeWithText(s(CoreRes.string.subscribe_confirm)).performClick()
    }

    @Test
    fun aMaskedSubscribeDialogNamesNoOneAndStillTicksByTheName() = runComposeUiTest {
        val graph = testGraph(testDatabase())
        runBlocking { graph.groups.create("Beats", rule = GroupRule(name, "lofi")) }
        val model = runBlocking { graph.groups.grouped().first() }
        setContent { TestHost(graph) { SubscribeDialog(model, "none.ext", CreatorRef("c", "Lofi Beats"), onDismiss = {}, masked = true) { _, _ -> } } }
        waitUntil { onAllNodesWithTag("group-tick").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("group-tick").assertIsOn()
        onAllNodesWithText("Lofi Beats", substring = true).assertCountEquals(0)
        onNodeWithText("•••• •••••", substring = true).assertExists()
    }

    @Test
    fun editorSearchFiltersChannelsAndSelectedComeFirst() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        val cafe = Subscription("rss", "https://h/cafe", "Café Music")
        val id = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha, cafe))
            graph.groups.create("Pick", members = listOf(lofi.key))
        }
        setContent { TestHost(graph) { TestGroupEditor(graph, id, onDone = {}) } }
        waitUntil { onAllNodesWithTag("group-editor-list").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("channel-row"))
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("selected-count").assertTextEquals(plural(SubscriptionsRes.plurals.groups_selected_count, 1))
        onAllNodesWithTag("channel-row")[0].assertIsOn().assertTextContains("Lofi beats", substring = true)
        onNodeWithTag("channel-search").performTextInput("CAFE")
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("channel-row").assertTextContains("Café Music", substring = true).performClick()
        onNodeWithTag("selected-count").assertTextEquals(plural(SubscriptionsRes.plurals.groups_selected_count, 2))
        onNodeWithTag("channel-search").performTextReplacement("zzz")
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().isEmpty() }
        onNodeWithText(s(SubscriptionsRes.string.groups_channels_none)).assertExists()
    }

    @Test
    fun editorChipsCombineAndALeftOutMatchShowsDimmedWithItsGroup() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        val study = Subscription("rss", "https://h/study", "Lofi study")
        val other = Subscription("rss", "https://h/other", "Other")
        val (studyGroup, chill) = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha, study, other))
            val sg = graph.groups.create("Study", members = listOf(study.key))
            sg to graph.groups.create("Chill", rule = GroupRule(name, "lofi"), banned = listOf(alpha.key))
        }
        setContent { TestHost(graph) { TestGroupEditor(graph, chill, onDone = {}) } }
        waitUntil { onAllNodesWithTag("rule-exclude").fetchSemanticsNodes().isNotEmpty() }
        val studyChip = hasText("Study") and hasAnyAncestor(hasTestTag("rule-exclude"))
        onNodeWithTag("group-editor-list").performScrollToNode(studyChip)
        onNode(studyChip).performClick().assertIsSelected()
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("filter-matched"))
        onNodeWithTag("filter-matched").assertIsSelected()
        onNodeWithTag("filter-added").assertIsSelected()
        onNodeWithTag("filter-banned").assertIsNotSelected()
        fun rowNames() = onAllNodesWithTag("channel-row").fetchSemanticsNodes().map { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.joinToString { it.text } }
        fun shows(n: String) = rowNames().any { n in it }
        onNodeWithTag("group-editor-list").performScrollToNode(hasText("Lofi study", substring = true))
        waitUntil { onAllNodesWithTag("left-out", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
        onNodeWithTag("left-out", useUnmergedTree = true).assertTextEquals(s(SubscriptionsRes.string.groups_left_out_in, "Study"))
        onNodeWithTag("selected-count").assertTextEquals(plural(SubscriptionsRes.plurals.groups_selected_count, 1))
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("filter-matched"))
        onNodeWithTag("filter-matched").performClick()
        waitUntil { !shows("Lofi") }
        assertEquals(1, rowNames().size)
        assertTrue(shows("Other"))
        onAllNodesWithTag("banned-row").assertCountEquals(0)
        onNodeWithTag("filter-banned").performClick()
        onNodeWithTag("banned-row").onChildren().filterToOne(hasText("Alpha")).assertExists()
        onNodeWithText(s(CoreRes.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.groups().exclusionsOf(chill).isNotEmpty() } }
        assertEquals(listOf(GroupExclusion(chill, studyGroup)), runBlocking { db.groups().exclusionsOf(chill) })
    }

    @Test
    fun openingAChannelFromTheEditorAndComingBackKeepsTheDraft() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.create("Chill", rule = GroupRule(name, "lofi"))
        }
        setContent { TestApp(graph, testPlayerUi(graph)) }
        val subscriptions = hasContentDescription(s(CoreRes.string.nav_subscriptions)) and hasClickAction()
        onAllNodes(subscriptions).onFirst().performClick()
        onNodeWithTag("subs-more").performClick()
        onNodeWithText(s(CoreRes.string.subs_manage_groups)).performClick()
        val group = hasTestTag("group-row") or hasTestTag("group-card")
        onAllNodes(group).onFirst().performClick()
        onNode(hasSetTextAction() and hasText("Chill")).performTextReplacement("Chill draft")
        onNodeWithTag("rule-text").performTextReplacement("lofi, alpha")
        onNodeWithTag("group-editor-list").performScrollToNode(hasContentDescription(s(SubscriptionsRes.string.groups_open_channel, alpha.name)))
        onNodeWithContentDescription(s(SubscriptionsRes.string.groups_open_channel, alpha.name)).performClick()
        onAllNodesWithContentDescription(s(CoreRes.string.nav_back)).onFirst().performClick()
        onNodeWithTag("group-editor-list").performScrollToNode(hasSetTextAction() and hasText("Chill draft"))
        onNodeWithTag("rule-text").assertTextContains("lofi, alpha")
        assertFalse(runBlocking { db.groups().list().any { it.name == "Chill draft" } })
    }

    @Test
    fun editorPreviewsTheRuleShowsARegexErrorAndUnbans() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        val id = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            graph.groups.create("Lofi", rule = GroupRule(name, "nothing yet"), banned = listOf(alpha.key))
        }
        setContent { TestHost(graph) { TestGroupEditor(graph, id, onDone = {}) } }
        waitUntil { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("lofi")
        onNodeWithText(s(SubscriptionsRes.string.groups_rule_matching, 1)).assertExists()
        onNodeWithText(s(SubscriptionsRes.string.groups_rule_regex)).performClick()
        onNodeWithTag("rule-text").performTextReplacement("(lofi")
        onNodeWithText(s(SubscriptionsRes.string.groups_rule_matching, 0)).assertExists()
        waitUntil { onAllNodesWithText(s(SubscriptionsRes.string.groups_rule_invalid, ""), substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("^lo")
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("filter-banned"))
        onNodeWithTag("filter-banned").performClick()
        onNodeWithTag("group-editor-list").performScrollToNode(hasContentDescription(s(SubscriptionsRes.string.groups_unban_a11y, alpha.name)))
        onNodeWithContentDescription(s(SubscriptionsRes.string.groups_unban_a11y, alpha.name)).performClick()
        onNodeWithText(s(CoreRes.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.groups().bansOf(id).isEmpty() } }
        val g = runBlocking { db.groups().get(id)!! }
        assertTrue(g.ruleRegex)
        assertEquals("^lo", g.ruleText)
    }
}
