package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.core.library.SourceStats
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.core.library.sourceStats
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary as coreTestLibrary
import kotlinx.coroutines.withTimeout
import io.gitlab.marcosfariasdev.tyba.core.library.withCalls
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_800_000_000_000L + 30 * 60_000L

@OptIn(ExperimentalTestApi::class)
class UpdatesSettingsTest {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library, section: SettingsSection) =
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, section, {}, null) } }

    @Test
    fun categoryHoldsNotificationsSmartUpdatesAndAutoload() =
        assertEquals(listOf(SettingsSection.NOTIFICATIONS, SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD), SettingsCategory.UPDATES.sections)

    @Test
    fun toggleWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.UPDATES_SMART)
        onAllNodesWithTag("tier-cadence-RARE").assertCountEquals(0)
        onNodeWithTag("smart-updates").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("smart-updates")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { !runBlocking { library.pref(SmartUpdatesPref).first() } }
    }

    @Test
    fun refreshNowRowOffersRefreshWhileIdle() = runComposeUiTest {
        show(testLibrary(), SettingsSection.UPDATES_SMART)
        onNodeWithTag("updates-refresh").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("updates-refresh")) and hasText(str(Res.string.feed_refresh))).assertExists()
        onNode(hasAnyAncestor(hasTestTag("updates-refresh")) and hasText(str(Res.string.feed_stop))).assertDoesNotExist()
    }

    @Test
    fun sourceStatsShowTiersCallsAndTheSourceLimit() = runComposeUiTest {
        // why: the screen reads library.clock(); one fixed instant keeps the stored hour bucket and the screen's window the same
        val library = testFixture(newLibrary = { d, _ -> coreTestLibrary(db = d, clock = { NOW }) }).library
        runBlocking {
            library.subscriptions.importAll(listOf(Subscription("yt", "a", "A"), Subscription("yt", "b", "B")))
            withTimeout(10_000) { library.sourceStats("yt").first { it.lastRoundMillis != null } }
            withTimeout(10_000) { library.updates.first { !it.running } }
            library.set(sourceStatsPref("yt"), SourceStats(retryAtMillis = NOW + 60_000).withCalls(CallCount(40, 3), NOW))
        }
        show(library, SettingsSection.UPDATES_SMART)
        waitUntil { onAllNodesWithTag("source-stats-yt").fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasAnyAncestor(hasTestTag("source-stats-yt")) and hasText("40", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(Res.string.updates_rate_limit)).assertExists()
        onNodeWithText(str(Res.string.updates_channels)).performScrollTo().performClick()
        waitUntil { onAllNodesWithTag("channel-cadences").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("A").assertExists()
    }
}
