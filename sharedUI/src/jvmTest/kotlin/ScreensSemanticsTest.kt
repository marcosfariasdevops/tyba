package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.player.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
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
                    library.setDensity(LayoutScreen.SUBSCRIPTIONS, density)
                }
                setContent { TestHost(library) { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } }
                // why: the subscription row loads from Room on another dispatcher, which waitForIdle does not wait for (#327)
                waitUntilAtLeastOneExists(hasText("Alpha"), 15_000)
                val alpha = onAllNodes(hasText("Alpha"))
                alpha.assertCountEquals(1)
                assertEquals(s(Res.string.channel_open), alpha[0].fetchSemanticsNode().config[SemanticsActions.OnClick].label)
            }
        }
    }

    @Test
    fun settingsPageHasHeading() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.QUALITY, {}, null) } }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertCountEquals(1 + SettingsCategory.PLAYBACK.sections.size) // the page heading and one per section; the search bar holds no title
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
