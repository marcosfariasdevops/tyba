package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_scope_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_scope_synced
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Where a setting applies (docs/ui.md): the section says it once, and a row says it only when it differs. */
@OptIn(ExperimentalTestApi::class)
class SettingScopeTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    @Test fun aSettingHasTheScopeOfItsPref() {
        val wrong = Setting.all.filter { s -> s.pref?.let { it.scope != s.scope } == true }
        assertEquals(emptyList(), wrong.map { it.id })
        assertEquals(PrefScope.DEVICE, Setting.netProxy.scope)
        assertEquals(PrefScope.SYNCED, Setting.netDoh.scope)
        assertNull(Setting.dataImport.scope)
    }

    @Test fun aSectionSyncsUnlessAllItStoresStaysHere() {
        assertEquals(PrefScope.SYNCED, Setting.scopeOf(SettingsSection.QUALITY))
        assertEquals(PrefScope.DEVICE, Setting.scopeOf(SettingsSection.SCREEN_LAYOUTS))
        assertEquals(PrefScope.DEVICE, Setting.scopeOf(SettingsSection.APP_LOCK))
        assertEquals(PrefScope.DEVICE, Setting.scopeOf(SettingsSection.SYNC_DATA))
        assertNull(Setting.scopeOf(SettingsSection.TRANSFER))
        // why: its title already says it
        assertNull(Setting.scopeOf(SettingsSection.THIS_DEVICE))
    }

    // why: the previews are the themes of this device but for high contrast, which syncs; the line under them says so, so the header can say the rest
    @Test fun theThemeStaysHereThoughHighContrastSyncs() {
        assertEquals(PrefScope.DEVICE, Setting.scopeOf(SettingsSection.THEME))
        assertEquals(PrefScope.SYNCED, Setting.a11yHighContrast.scope)
        assertEquals(true, Setting.langTitle.staysHere)
    }

    @Test fun onlyARowThatDiffersFromItsSectionSaysWhereItApplies() {
        assertEquals(true, Setting.playbackKeepAwake.staysHere)
        assertEquals(false, Setting.playbackQuality.staysHere)
        assertEquals(false, Setting.lockTimeout.staysHere)
        assertEquals(false, Setting.dataImport.staysHere)
    }

    private fun labels(category: SettingsCategory, synced: Int, device: Int) = runComposeUiTest(1300, 2400) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell, desktop = true) { SettingsScreen(category.sections.first(), {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        onAllNodesWithText(s(CoreRes.string.settings_scope_synced), useUnmergedTree = true).assertCountEquals(synced)
        onAllNodesWithText(s(CoreRes.string.settings_scope_device), useUnmergedTree = true).assertCountEquals(device)
    }

    // why: four of its sections sync and the gestures stay here, each said by its header; keeping the screen on is the one row that stays here in a section that syncs
    @Test fun aHeaderSaysItForItsRowsAndARowForItself() = labels(SettingsCategory.PLAYBACK, synced = 4, device = 2)

    // why: the only section of its page has no header, so the line over the rows says it, and the proxy that it stays here
    @Test fun aSectionWithNoHeaderSaysItOverItsRows() = labels(SettingsCategory.NETWORK, synced = 1, device = 1)
}
