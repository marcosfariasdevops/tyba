package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScreensSemanticsTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun seekBarExposesProgressAndSeeks() = runComposeUiTest {
        val graph = testGraph()
        var sought = -1L
        setContent { TestHost(graph) { SeekBar(60_000, 120_000, 0, emptyList(), emptyList(), { sought = it }) } }
        val node = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        node.assert(SemanticsMatcher("range value 60000") { it.config[SemanticsProperties.ProgressBarRangeInfo].current == 60_000f })
        runOnUiThread { node.fetchSemanticsNode().config[SemanticsActions.SetProgress].action!!(90_000f) }
        assertEquals(90_000L, sought)
    }

    @Test
    fun channelRowIsOneNodeWithOpenLabel() = assertChannelIsOneNode(FeedDensity.LIST)

    @Test
    fun channelCellIsOneNodeWithOpenLabel() = assertChannelIsOneNode(FeedDensity.AUTO)

    private fun assertChannelIsOneNode(density: FeedDensity) = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            graph.prefs.set(LayoutScreen.SUBSCRIPTIONS.pref, density)
        }
        setContent { TestHost(graph) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        waitUntilAtLeastOneExists(hasText("Alpha")) // why: the subscriptions load asynchronously after the first frame
        val alpha = onAllNodes(hasText("Alpha"))
        alpha.assertCountEquals(1)
        assertEquals(s(CoreRes.string.channel_open), alpha[0].fetchSemanticsNode().config[SemanticsActions.OnClick].label)
    }

    @Test
    fun settingsPageHasHeading() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.QUALITY, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(CategoryGroup.entries.size + 1 + SettingsCategory.PLAYBACK.sections.size) // one per group of categories, the page heading and one per section; the search bar holds no title
    }

    @Test
    fun settingsTilesOfPagesHaveOneHeading() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.TRACKERS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(CategoryGroup.entries.size + 2 + SettingsCategory.INTEGRATIONS.sections.count { it.page == null }) // one per group of categories, the page heading, one per section and one over the tiles of the sections that are pages
    }

    @Test
    fun switchRowIsOneSwitchNode() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph) { SwitchRow("t", null, false) {} } }
        onAllNodes(hasText("t")).assertCountEquals(1)
        onNodeWithText("t").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
    }
}
