package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A search hit lands on the row of its setting (docs/ui.md): each setting has a place on its page that takes the hit. */
@OptIn(ExperimentalTestApi::class)
class SettingsLandingTest : UiTest() {
    private val focus = SettingFocus()
    private var section by mutableStateOf<SettingsSection?>(null)

    private fun ComposeUiTest.open(desktop: Boolean) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        setContent { TestHost(graph, shell = shell, desktop = desktop) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}), focus = focus) } }
        waitForIdle()
    }

    private fun ComposeUiTest.hit(setting: Setting) {
        runOnIdle {
            focus.seek(setting)
            section = setting.section
        }
        waitForIdle()
    }

    // why: these name a page of the extensions feature, which opens at its top, so nothing on it is theirs to land on
    private val pages = setOf(Setting.extInstalledTitle, Setting.sourceOrderTitle, Setting.extReposTitle, Setting.extAddTitle)

    private fun everyHitLands(desktop: Boolean) = runComposeUiTest(1300, 2400) {
        open(desktop)
        val passed = Setting.all.filter { it.shownOn(desktop) }.filter {
            hit(it)
            focus.landed !== it
        }
        // why: what runs the test decides whether these two show (SettingsInventoryTest); a device's name is not asked in a row of its own, but its button always shows
        val either = setOf(Setting.bookHyphenation, Setting.a11yCcScope)
        val expected = (conditionalSettings + pages - Setting.devicesName - either).filter { it.shownOn(desktop) }
        assertEquals(expected.map { it.id }.sorted(), (passed - either).map { it.id }.sorted())
    }

    @Test fun everyHitLandsOnTheDesktop() = everyHitLands(desktop = true)

    @Test fun everyHitLandsOnAndroid() = everyHitLands(desktop = false)

    @Test fun aHitOnARowThatDoesNotShowLandsOnTheSettingThatShowsIt() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.netDohUrl)
        waitUntil(timeoutMillis = 10_000) { focus.landed === Setting.netDoh }
        waitUntil(timeoutMillis = 10_000) { focus.target == null }
    }

    @Test fun aHitWithNothingToLandOnIsDropped() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.hiddenChannelsTitle)
        waitUntil(timeoutMillis = 10_000) { focus.target == null }
        assertNull(focus.landed)
        assertNull(focus.section)
    }

    @Test fun leavingTheSectionDropsTheHit() = runComposeUiTest(1300, 900) {
        open(desktop = true)
        hit(Setting.hiddenChannelsTitle)
        runOnIdle { section = SettingsSection.ABOUT }
        waitForIdle()
        assertNull(focus.target)
    }
}
