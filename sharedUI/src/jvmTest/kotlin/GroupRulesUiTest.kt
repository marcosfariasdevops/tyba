package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.createGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_channels_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_left_out_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_open_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_reason_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_reason_matched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_rule_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_rule_matching
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_rule_regex
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_selected_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_unban_a11y
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_groups_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_groups_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_manage_groups
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subscribe_confirm
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupRulesUiTest {
    private val lofi = Subscription("rss", "https://h/lofi", "Lofi beats")
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val name = setOf(RuleField.NAME)

    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test
    fun subscriptionsGroupsDialogBansAMatchAndAddsAPick() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val (rule, plain) = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            library.createGroup("Lofi", rule = GroupRule(name, "lofi")) to library.createGroup("Plain")
        }
        setContent { TestHost(library) { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } }
        waitUntil { onAllNodesWithText("Lofi beats", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Lofi beats", useUnmergedTree = true).onFirst().performTouchInput { longClick() }
        onNodeWithText(s(Res.string.subs_groups_menu)).performClick()
        waitUntil { onAllNodesWithTag("group-tick").fetchSemanticsNodes().size == 2 }
        onNodeWithText(s(Res.string.groups_reason_matched)).assertExists()
        onAllNodesWithTag("group-tick")[0].assertIsOn().performClick()
        onAllNodesWithTag("group-tick")[1].assertIsOff().performClick()
        onNodeWithText(s(Res.string.groups_reason_added)).assertExists()
        onNodeWithText(s(Res.string.common_save)).performClick()
        waitUntil { runBlocking { db.groups().bansOf(rule).isNotEmpty() && db.groups().membersOf(plain).isNotEmpty() } }
        assertEquals(listOf(GroupBan(rule, lofi.source, lofi.creatorId)), runBlocking { db.groups().bansOf(rule) })
    }

    @Test
    fun subscribeDialogTicksMatchingGroupsAndUntickingBans() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val rule = runBlocking { library.createGroup("Beats", rule = GroupRule(name, "beats")) }
        setContent { TestHost(library) { SubscribeDialog(library, "none.ext", CreatorRef("c", "Lofi Beats"), onDismiss = {}) } }
        waitUntil { onAllNodesWithTag("group-tick").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("group-tick").assertIsOn()
        onNodeWithText(s(Res.string.groups_reason_matched)).assertExists()
        onNodeWithTag("group-tick").performClick().assertIsOff()
        onNodeWithText(s(Res.string.subscribe_confirm)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.groups().bansOf(rule).isNotEmpty() } }
    }

    @Test
    fun editorSearchFiltersChannelsAndSelectedComeFirst() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val cafe = Subscription("rss", "https://h/cafe", "Café Music")
        val id = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha, cafe))
            library.createGroup("Pick", members = listOf(lofi.key))
        }
        setContent { TestHost(library) { GroupEditorScreen(library, id, onDone = {}) } }
        waitUntil { onAllNodesWithTag("group-editor-list").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("channel-row"))
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("selected-count").assertTextEquals(s(Res.string.groups_selected_count, 1))
        onAllNodesWithTag("channel-row")[0].assertIsOn().assertTextContains("Lofi beats", substring = true)
        onNodeWithTag("channel-search").performTextInput("CAFE")
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("channel-row").assertTextContains("Café Music", substring = true).performClick()
        onNodeWithTag("selected-count").assertTextEquals(s(Res.string.groups_selected_count, 2))
        onNodeWithTag("channel-search").performTextReplacement("zzz")
        waitUntil { onAllNodesWithTag("channel-row").fetchSemanticsNodes().isEmpty() }
        onNodeWithText(s(Res.string.groups_channels_none)).assertExists()
    }

    @Test
    fun editorChipsCombineAndALeftOutMatchShowsDimmedWithItsGroup() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val study = Subscription("rss", "https://h/study", "Lofi study")
        val other = Subscription("rss", "https://h/other", "Other")
        val (studyGroup, chill) = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha, study, other))
            val sg = library.createGroup("Study", members = listOf(study.key))
            sg to library.createGroup("Chill", rule = GroupRule(name, "lofi"), banned = listOf(alpha.key))
        }
        setContent { TestHost(library) { GroupEditorScreen(library, chill, onDone = {}) } }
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
        onNodeWithTag("left-out", useUnmergedTree = true).assertTextEquals(s(Res.string.groups_left_out_in, "Study"))
        onNodeWithTag("selected-count").assertTextEquals(s(Res.string.groups_selected_count, 1))
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("filter-matched"))
        onNodeWithTag("filter-matched").performClick()
        waitUntil { !shows("Lofi") }
        assertEquals(1, rowNames().size)
        assertTrue(shows("Other"))
        onAllNodesWithTag("banned-row").assertCountEquals(0)
        onNodeWithTag("filter-banned").performClick()
        onNodeWithTag("banned-row").onChildren().filterToOne(hasText("Alpha")).assertExists()
        onNodeWithText(s(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.groups().exclusionsOf(chill).isNotEmpty() } }
        assertEquals(listOf(GroupExclusion(chill, studyGroup)), runBlocking { db.groups().exclusionsOf(chill) })
    }

    @Test
    fun openingAChannelFromTheEditorAndComingBackKeepsTheDraft() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            library.createGroup("Chill", rule = GroupRule(name, "lofi"))
        }
        setContent { App(library, testPlayerUi(library)) }
        val subscriptions = hasContentDescription(s(Res.string.nav_subscriptions)) and hasClickAction()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(subscriptions).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(subscriptions).onFirst().performClick()
        val manage = (hasText(s(Res.string.subs_groups_short)) or hasContentDescription(s(Res.string.subs_manage_groups))) and hasClickAction()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(manage).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(manage).onFirst().performClick()
        val group = hasTestTag("group-row") or hasTestTag("group-card")
        waitUntil(timeoutMillis = 15_000) { onAllNodes(group).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(group).onFirst().performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isNotEmpty() }
        onNode(hasSetTextAction() and hasText("Chill")).performTextReplacement("Chill draft")
        onNodeWithTag("rule-text").performTextReplacement("lofi, alpha")
        onNodeWithTag("group-editor-list").performScrollToNode(hasContentDescription(s(Res.string.groups_open_channel, alpha.name)))
        onNodeWithContentDescription(s(Res.string.groups_open_channel, alpha.name)).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isEmpty() }
        onAllNodesWithContentDescription(s(Res.string.nav_back)).onFirst().performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("group-editor-list").performScrollToNode(hasSetTextAction() and hasText("Chill draft"))
        onNodeWithTag("rule-text").assertTextContains("lofi, alpha")
        assertFalse(runBlocking { db.groups().list().any { it.name == "Chill draft" } })
    }

    @Test
    fun editorPreviewsTheRuleShowsARegexErrorAndUnbans() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val id = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            library.createGroup("Lofi", rule = GroupRule(name, "nothing yet"), banned = listOf(alpha.key))
        }
        setContent { TestHost(library) { GroupEditorScreen(library, id, onDone = {}) } }
        waitUntil { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("lofi")
        onNodeWithText(s(Res.string.groups_rule_matching, 1)).assertExists()
        onNodeWithText(s(Res.string.groups_rule_regex)).performClick()
        onNodeWithTag("rule-text").performTextReplacement("(lofi")
        onNodeWithText(s(Res.string.groups_rule_matching, 0)).assertExists()
        waitUntil { onAllNodesWithText(s(Res.string.groups_rule_invalid, ""), substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("^lo")
        onNodeWithTag("group-editor-list").performScrollToNode(hasTestTag("filter-banned"))
        onNodeWithTag("filter-banned").performClick()
        onNodeWithTag("group-editor-list").performScrollToNode(hasContentDescription(s(Res.string.groups_unban_a11y, alpha.name)))
        onNodeWithContentDescription(s(Res.string.groups_unban_a11y, alpha.name)).performClick()
        onNodeWithText(s(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { db.groups().bansOf(id).isEmpty() } }
        val g = runBlocking { db.groups().get(id)!! }
        assertTrue(g.ruleRegex)
        assertEquals("^lo", g.ruleText)
    }
}
