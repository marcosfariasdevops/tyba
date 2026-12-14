package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.player.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScreensSemanticsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test
    fun seekBarExposesProgressAndSeeks() = runComposeUiTest {
        val library = testLibrary()
        var sought = -1L
        setContent { TestHost(library) { SeekBar(60_000, 120_000, 0, emptyList(), emptyList(), { sought = it }) } }
        val node = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        node.assert(SemanticsMatcher("range value 60000") { it.config[SemanticsProperties.ProgressBarRangeInfo].current == 60_000f })
        runOnUiThread { node.fetchSemanticsNode().config[SemanticsActions.SetProgress].action!!(90_000f) }
        assertEquals(90_000L, sought)
    }

    @Test
    fun channelIsOneNodeWithOpenLabel() {
        for (density in listOf(FeedDensity.LIST, FeedDensity.AUTO)) {
            runComposeUiTest {
                val db = testDatabase()
                val library = testLibrary(db)
                runBlocking {
                    db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
                    library.prefs.set(LayoutScreen.SUBSCRIPTIONS.pref, density)
                }
                setContent { TestHost(library) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(library)) } }
                val alpha = onAllNodes(hasText("Alpha"))
                alpha.assertCountEquals(1)
                assertEquals(s(Res.string.channel_open), alpha[0].fetchSemanticsNode().config[SemanticsActions.OnClick].label)
            }
        }
    }

    @Test
    fun settingsPageHasHeading() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.QUALITY, {}, null, lock = null, onJoinWatch = {}) } }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(2 + SettingsCategory.WATCHING.sections.count { it.page == null }) // the page heading, one per section and one over the tiles of the sections that are pages; the search bar holds no title
    }

    @Test
    fun switchRowIsOneSwitchNode() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { SwitchRow("t", null, false) {} } }
        onAllNodes(hasText("t")).assertCountEquals(1)
        onNodeWithText("t").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
    }
}
