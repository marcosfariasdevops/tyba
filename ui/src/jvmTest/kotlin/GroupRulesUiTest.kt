package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.GroupBan
import io.gitlab.marcosfariasdev.tyba.core.library.GroupRule
import io.gitlab.marcosfariasdev.tyba.core.library.RuleField
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.core.library.key
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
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
        waitUntil(timeoutMillis = 5_000) { runBlocking { db.groups().bansOf(rule).isNotEmpty() } }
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
        setContent { TestHost(library) { GroupEditorScreen(library, id) {} } }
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
    fun editorPreviewsTheRuleShowsARegexErrorAndUnbans() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        val id = runBlocking {
            db.subscriptions().insertIgnore(listOf(lofi, alpha))
            library.createGroup("Lofi", rule = GroupRule(name, "nothing yet"), banned = listOf(alpha.key))
        }
        setContent { TestHost(library) { GroupEditorScreen(library, id) {} } }
        waitUntil { onAllNodesWithTag("rule-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("lofi")
        onNodeWithText(s(Res.string.groups_rule_matching, 1)).assertExists()
        onNodeWithText(s(Res.string.groups_rule_regex)).performClick()
        onNodeWithTag("rule-text").performTextReplacement("(lofi")
        onNodeWithText(s(Res.string.groups_rule_matching, 0)).assertExists()
        waitUntil { onAllNodesWithText(s(Res.string.groups_rule_invalid, ""), substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("rule-text").performTextReplacement("^lo")
        onNodeWithTag("group-editor-list").performScrollToNode(hasText(s(Res.string.groups_banned, 1)))
        onNodeWithText(s(Res.string.groups_banned, 1)).performClick()
        onNodeWithTag("group-editor-list").performScrollToNode(hasContentDescription(s(Res.string.groups_unban_a11y, alpha.name)))
        onNodeWithContentDescription(s(Res.string.groups_unban_a11y, alpha.name)).performClick()
        onNodeWithText(s(Res.string.common_save)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { db.groups().bansOf(id).isEmpty() } }
        val g = runBlocking { db.groups().get(id)!! }
        assertTrue(g.ruleRegex)
        assertEquals("^lo", g.ruleText)
    }
}
