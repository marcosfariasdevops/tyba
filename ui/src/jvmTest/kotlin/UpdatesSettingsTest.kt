package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.core.library.SourceStats
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.WatchTier
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.core.library.sourceStats
import kotlinx.coroutines.withTimeout
import io.gitlab.marcosfariasdev.tyba.core.library.tierCadencePref
import io.gitlab.marcosfariasdev.tyba.core.library.withCalls
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class UpdatesSettingsTest {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library, section: SettingsSection) =
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, section, {}, null) } }

    @Test
    fun categoryHoldsNotificationsSmartUpdatesAutoloadAndSources() =
        assertEquals(listOf(SettingsSection.NOTIFICATIONS, SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD, SettingsSection.UPDATES_SOURCES), SettingsCategory.UPDATES.sections)

    @Test
    fun toggleAndTierCadenceWriteTheSettings() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.UPDATES_SMART)
        WatchTier.entries.forEach { onNodeWithTag("tier-cadence-${it.name}").assertExists() }
        onNodeWithTag("tier-cadence-RARE").performScrollTo()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("tier-cadence-RARE")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.updates_every_refresh)).onLast().performClick()
        waitUntil { runBlocking { library.pref(tierCadencePref(WatchTier.RARE)).first() } == 0L }
        onNodeWithTag("smart-updates").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("smart-updates")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { !runBlocking { library.pref(SmartUpdatesPref).first() } }
    }

    @Test
    fun sourceStatsShowTiersCallsAndTheSourceLimit() = runComposeUiTest {
        val library = testLibrary()
        val now = System.currentTimeMillis()
        runBlocking {
            library.subscriptions.importAll(listOf(Subscription("yt", "a", "A"), Subscription("yt", "b", "B")))
            withTimeout(10_000) { library.sourceStats("yt").first { it.lastRoundMillis != null } }
            library.set(sourceStatsPref("yt"), SourceStats(retryAtMillis = now + 60_000).withCalls(CallCount(40, 3), now))
        }
        show(library, SettingsSection.UPDATES_SOURCES)
        waitUntil { onAllNodesWithTag("source-stats-yt").fetchSemanticsNodes().isNotEmpty() }
        onNode(hasAnyAncestor(hasTestTag("source-stats-yt")) and hasText("40 ", substring = true), useUnmergedTree = true).assertExists()
        onNodeWithText(str(Res.string.updates_rate_limit)).assertExists()
        onNodeWithText(str(Res.string.updates_channels)).performScrollTo().performClick()
        waitUntil { onAllNodesWithTag("channel-cadences").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("A").assertExists()
    }
}
