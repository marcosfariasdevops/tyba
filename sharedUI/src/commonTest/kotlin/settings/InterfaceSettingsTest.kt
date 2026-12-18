package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.appearance_interface_phone
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.gestures_scope_system
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gestures
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navigationSuiteType
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_interface
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness_help
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InterfaceSettingsTest : UiTest() {
    @Test
    fun autoTakesMaterialsPickForTheWindow() {
        assertEquals(NavigationSuiteType.ShortNavigationBarCompact, navigationSuiteType(UiLayout.AUTO, windowInfo(400, 800)))
        assertEquals(NavigationSuiteType.WideNavigationRailCollapsed, navigationSuiteType(UiLayout.AUTO, windowInfo(800, 1280)))
        assertEquals(NavigationSuiteType.WideNavigationRailCollapsed, navigationSuiteType(UiLayout.AUTO, windowInfo(1400, 900)))
        // why: a phone held sideways is wide but short, so Material keeps a bar, with the icons beside the labels
        assertEquals(NavigationSuiteType.ShortNavigationBarMedium, navigationSuiteType(UiLayout.AUTO, windowInfo(800, 400)))
    }

    @Test
    fun forcedLayoutsIgnoreTheWindow() {
        assertEquals(NavigationSuiteType.WideNavigationRailCollapsed, navigationSuiteType(UiLayout.DESKTOP, windowInfo(400, 800)))
        assertEquals(NavigationSuiteType.ShortNavigationBarCompact, navigationSuiteType(UiLayout.PHONE, windowInfo(1600, 900)))
        assertEquals(NavigationSuiteType.WideNavigationRailCollapsed, navigationSuiteType(UiLayout.TABLET, windowInfo(400, 800)))
    }

    private fun str(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(graph: TestGraph, section: SettingsSection, desktop: Boolean = false, levels: Levels = VideoDim()) = setContent { TestHost(graph, shell = testShell(expanded = true), desktop = desktop, levels = levels) { SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    private class SystemLevels : Levels {
        var asked = 0
        override val offersSystem = true
        override fun brightness(system: Boolean) = 1f
        override fun setBrightness(level: Float, system: Boolean) {}
        override fun requestSystemBrightness(): Boolean {
            asked++
            return false
        }
    }

    @Test
    fun interfaceRowWritesTheSetting() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.LAYOUT)
        onNodeWithTag("ui-layout").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(CoreRes.string.appearance_interface))) and hasAnyAncestor(hasTestTag("ui-layout")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(SettingsRes.string.appearance_interface_phone)).onLast().performClick()
        waitUntil { runBlocking { graph.prefs.pref(UiLayoutPref).first() } == UiLayout.PHONE }
    }

    @Test
    fun gestureSwitches() = runComposeUiTest {
        val graph = testGraph()
        show(graph, SettingsSection.GESTURES)
        Gesture.entries.forEach { onNodeWithTag("gesture-${it.name}").assertExists() }
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gesture-DRAG_VOLUME")), useUnmergedTree = true).performScrollTo().performClick()
        waitUntil { runBlocking { !graph.prefs.gestures().first().on(Gesture.DRAG_VOLUME) } }
        assertTrue(runBlocking { graph.prefs.gestures().first().on(Gesture.SWIPE_UP_FULLSCREEN) })
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gestures-all")), useUnmergedTree = true).performScrollTo().performClick()
        waitUntil { runBlocking { !graph.prefs.gestures().first().enabled } }
        waitForIdle()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gesture-SWIPE_UP_FULLSCREEN")), useUnmergedTree = true).assertIsNotEnabled()
        assertFalse(runBlocking { graph.prefs.gestures().first().on(Gesture.SWIPE_UP_FULLSCREEN) })
    }

    @Test
    fun desktopHidesTheSystemTogglesAndExplainsBrightness() = runComposeUiTest {
        show(testGraph(), SettingsSection.GESTURES, desktop = true)
        onNodeWithTag("gestures-volume-scope").assertDoesNotExist()
        onNodeWithTag("gestures-brightness-scope").assertDoesNotExist()
        onNode(hasTestTag("help") and hasAnyAncestor(hasTestTag("gesture-DRAG_BRIGHTNESS")), useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText(str(CoreRes.string.gestures_brightness_help)).assertExists()
    }

    @Test
    fun systemBrightnessAsksForThePermission() = runComposeUiTest {
        val graph = testGraph()
        val levels = SystemLevels()
        show(graph, SettingsSection.GESTURES, levels = levels)
        onNodeWithTag("gestures-volume-scope").assertExists()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gestures-brightness-scope")), useUnmergedTree = true).performScrollTo().performClick()
        onAllNodesWithText(str(SettingsRes.string.gestures_scope_system)).onLast().performClick()
        waitUntil { runBlocking { graph.prefs.pref(SystemBrightnessPref).first() } }
        assertEquals(1, levels.asked)
        assertFalse(runBlocking { graph.prefs.pref(SystemVolumePref).first() })
    }
}
