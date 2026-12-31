package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UNWATCHED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadCadence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.WeeklySlot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_stop
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_slot_tuesday
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_800_000_000_000L + 30 * 60_000L
private const val DAY = 24 * 3_600_000L

@OptIn(ExperimentalTestApi::class)
class UpdatesSettingsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph, section: SettingsSection) = setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    @Test
    fun categoryHoldsNotificationsSmartUpdatesAndAutoload() = assertEquals(listOf(SettingsSection.NOTIFICATIONS, SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD), SettingsCategory.NOTIFICATIONS.sections)

    @Test
    fun aChannelWithAWeeklySlotShowsItInItsLine() = runComposeUiTest {
        val sub = Subscription("yt", "a", "A")
        val cadence = UploadCadence(7 * DAY, NOW - DAY)
        setContent {
            TestHost(testGraph()) {
                Text(channelCadenceLine(ChannelUpdate(sub, UNWATCHED, cadence, NOW + 3_600_000, slot = WeeklySlot(DayOfWeek.TUESDAY, 18 * 60)), NOW), Modifier.testTag("slot"))
                Text(channelCadenceLine(ChannelUpdate(sub, UNWATCHED, cadence, NOW + 3_600_000), NOW), Modifier.testTag("gap"))
            }
        }
        onNode(hasTestTag("slot") and hasText(str(Res.string.updates_slot_tuesday), substring = true)).assertExists()
        onNode(hasTestTag("gap") and hasText(str(Res.string.updates_slot_tuesday), substring = true)).assertDoesNotExist()
        onNode(hasTestTag("gap") and hasText("7", substring = true)).assertExists()
    }

    @Test
    fun toggleWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.UPDATES_SMART)
        onAllNodesWithTag("tier-cadence-RARE").assertCountEquals(0)
        onNodeWithTag("smart-updates").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("smart-updates")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { !runBlocking { graph.prefs.pref(SmartUpdatesPref).first() } }
    }

    @Test
    fun refreshNowRowOffersRefreshWhileIdle() = runComposeUiTest {
        show(testGraph(), SettingsSection.UPDATES_SMART)
        onNodeWithTag("updates-refresh").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("updates-refresh")) and hasText(str(Res.string.feed_refresh))).assertExists()
        onNode(hasAnyAncestor(hasTestTag("updates-refresh")) and hasText(str(Res.string.feed_stop))).assertDoesNotExist()
    }
}
