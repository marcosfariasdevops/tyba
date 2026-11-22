package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Gesture
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.core.library.gestures
import io.gitlab.marcosfariasdev.tyba.core.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.core.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.core.library.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.ui.player.Levels
import io.gitlab.marcosfariasdev.tyba.ui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InterfaceSettingsTest {
    @Test
    fun autoFollowsOrientationOnAndroid() {
        assertEquals(NavLayout.BOTTOM, navLayout(UiLayout.AUTO, desktop = false, 400.dp, 800.dp))
        assertEquals(NavLayout.BOTTOM, navLayout(UiLayout.AUTO, desktop = false, 800.dp, 1280.dp))
        assertEquals(NavLayout.RAIL, navLayout(UiLayout.AUTO, desktop = false, 1280.dp, 800.dp))
        assertEquals(NavLayout.RAIL, navLayout(UiLayout.AUTO, desktop = false, 1400.dp, 900.dp))
    }

    @Test
    fun autoOnDesktopIsByWidth() {
        assertEquals(NavLayout.TOP, navLayout(UiLayout.AUTO, desktop = true, 1200.dp, 1400.dp))
        assertEquals(NavLayout.RAIL, navLayout(UiLayout.AUTO, desktop = true, 700.dp, 1000.dp))
        assertEquals(NavLayout.BOTTOM, navLayout(UiLayout.AUTO, desktop = true, 500.dp, 800.dp))
    }

    @Test
    fun forcedLayoutsIgnoreTheWindow() {
        assertEquals(NavLayout.TOP, navLayout(UiLayout.DESKTOP, desktop = false, 800.dp, 1280.dp))
        assertEquals(NavLayout.TOP, navLayout(UiLayout.DESKTOP, desktop = true, 700.dp, 900.dp))
        assertEquals(NavLayout.TOP, navLayout(UiLayout.DESKTOP, desktop = false, 1280.dp, 800.dp))
        assertEquals(NavLayout.BOTTOM, navLayout(UiLayout.PHONE, desktop = true, 1600.dp, 900.dp))
        assertEquals(NavLayout.RAIL, navLayout(UiLayout.TABLET, desktop = true, 1600.dp, 900.dp))
        assertEquals(NavLayout.RAIL, navLayout(UiLayout.TABLET, desktop = false, 800.dp, 1280.dp))
    }

    private fun str(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library, section: SettingsSection, desktop: Boolean = false, levels: Levels = VideoDim()) =
        setContent { TestHost(library, shell = testShell(wide = true), desktop = desktop, levels = levels) { SettingsScreen(library, section, {}, null) } }

    private class SystemLevels : Levels {
        var asked = 0
        override val offersSystem = true
        override fun brightness(system: Boolean) = 1f
        override fun setBrightness(level: Float, system: Boolean) {}
        override fun requestSystemBrightness(): Boolean { asked++; return false }
    }

    @Test
    fun interfaceRowWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.LAYOUT)
        onNodeWithTag("ui-layout").performScrollTo()
        onNode(hasClickAction() and hasAnyDescendant(hasText(str(Res.string.appearance_interface))) and hasAnyAncestor(hasTestTag("ui-layout")), useUnmergedTree = true).performClick()
        onAllNodesWithText(str(Res.string.appearance_interface_phone)).onLast().performClick()
        waitUntil { runBlocking { library.pref(UiLayoutPref).first() } == UiLayout.PHONE }
    }

    @Test
    fun gestureSwitches() = runComposeUiTest {
        val library = testLibrary()
        show(library, SettingsSection.GESTURES)
        Gesture.entries.forEach { onNodeWithTag("gesture-${it.name}").assertExists() }
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gesture-DRAG_VOLUME")), useUnmergedTree = true).performScrollTo().performClick()
        waitUntil { runBlocking { !library.gestures().first().on(Gesture.DRAG_VOLUME) } }
        assertTrue(runBlocking { library.gestures().first().on(Gesture.SWIPE_UP_FULLSCREEN) })
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gestures-all")), useUnmergedTree = true).performScrollTo().performClick()
        waitUntil { runBlocking { !library.gestures().first().enabled } }
        waitForIdle()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gesture-SWIPE_UP_FULLSCREEN")), useUnmergedTree = true).assertIsNotEnabled()
        assertFalse(runBlocking { library.gestures().first().on(Gesture.SWIPE_UP_FULLSCREEN) })
    }

    @Test
    fun desktopHidesTheSystemTogglesAndExplainsBrightness() = runComposeUiTest {
        show(testLibrary(), SettingsSection.GESTURES, desktop = true)
        onNodeWithTag("gestures-volume-scope").assertDoesNotExist()
        onNodeWithTag("gestures-brightness-scope").assertDoesNotExist()
        onNode(hasTestTag("help") and hasAnyAncestor(hasTestTag("gesture-DRAG_BRIGHTNESS")), useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText(str(Res.string.gestures_brightness_help)).assertExists()
    }

    @Test
    fun systemBrightnessAsksForThePermission() = runComposeUiTest {
        val library = testLibrary()
        val levels = SystemLevels()
        show(library, SettingsSection.GESTURES, levels = levels)
        onNodeWithTag("gestures-volume-scope").assertExists()
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("gestures-brightness-scope")), useUnmergedTree = true).performScrollTo().performClick()
        onAllNodesWithText(str(Res.string.gestures_scope_system)).onLast().performClick()
        waitUntil { runBlocking { library.pref(SystemBrightnessPref).first() } }
        assertEquals(1, levels.asked)
        assertFalse(runBlocking { library.pref(SystemVolumePref).first() })
    }
}
