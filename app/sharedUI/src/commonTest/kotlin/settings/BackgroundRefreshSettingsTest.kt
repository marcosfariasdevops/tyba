package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktopNotifications
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscriptionsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundLimit
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.LocalBackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.backgroundLimit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_close_quits
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_desktop_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_desktop_tray
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ios_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refresh_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_allowed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_blocked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_system_missing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_delayed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_battery_stopped
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_ios_decides
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.refresh_ios_off
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.LocalSystemChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SystemChecks
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SystemRefresh
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/ui.md: notifications, refresh, the Inbox and what is followed are four things, each with its own words and its own effect. */
@OptIn(ExperimentalTestApi::class)
class BackgroundRefreshSettingsTest : UiTest() {
    private val refresh = Setting.all.single { it.pref == BackgroundRefreshPref }
    private val every = Setting.all.single { it.pref == BackgroundCheckPref }

    private class Reach(allowed: Boolean = true, limit: BackgroundLimit = BackgroundLimit.NONE) : BackgroundReach {
        val asked = mutableListOf<String>()
        override val batteryExempt = MutableStateFlow(limit == BackgroundLimit.NONE)
        override val notificationsAllowed = MutableStateFlow(allowed)
        override val backgroundLimit = MutableStateFlow(limit)
        override var needsNotificationPermission = false
        override fun allowNotifications() {
            if (needsNotificationPermission) asked += "allow" else openNotificationSettings()
        }
        override fun requestBatteryExemption() {
            asked += "exemption"
        }
        override fun openNotificationSettings() {
            asked += "notifications"
        }
        override fun openAppSettings() {
            asked += "app"
        }
    }

    private class Ios : SystemChecks {
        var opened = 0
        override val notificationsAllowed = MutableStateFlow(true)
        override val refresh = MutableStateFlow(SystemRefresh.ALLOWED)
        override fun openSettings() {
            opened++
        }
    }

    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun graphWith(vararg prefs: Pair<Pref<Boolean>, Boolean>): TestGraph = testGraph().also { graph ->
        runBlocking {
            prefs.forEach { (pref, on) ->
                graph.prefs.set(pref, on)
                graph.prefs.prefState(pref).first { it == on }
            }
        }
    }

    private fun stored(graph: TestGraph, pref: Pref<Boolean>) = runBlocking { graph.prefs.pref(pref).first() }

    private fun ComposeUiTest.show(
        graph: TestGraph,
        section: SettingsSection = SettingsSection.NOTIFICATIONS,
        desktop: Boolean = false,
        reach: BackgroundReach? = null,
        notifications: DesktopNotifications = DesktopNotifications.SERVICE,
        shell: Shell = testShell(expanded = true),
        checks: SystemChecks? = null,
    ) = setContent {
        TestHost(graph, shell = shell, desktop = desktop) {
            CompositionLocalProvider(LocalBackgroundReach provides reach, LocalDesktopNotifications provides notifications, LocalSystemChecks provides checks) {
                SettingsScreen(section, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
    }

    private fun ComposeUiTest.switch(setting: Setting) = onNode(isToggleable() and hasText(s(setting.title)))

    @Test
    fun aMissingPermissionIsAllowedFromItsRow() = runComposeUiTest {
        val reach = Reach(allowed = false).apply { needsNotificationPermission = true }
        show(testGraph(), reach = reach)
        onNodeWithText(s(Res.string.notify_system_missing)).assertExists()
        onNodeWithTag("notify-system-open").performScrollTo().performClick()
        assertEquals(listOf("allow"), reach.asked)
    }

    @Test
    fun refreshIsASectionApartFromNotifications() {
        assertEquals(SettingsSection.UPDATES_SMART, refresh.section)
        assertEquals(SettingsSection.UPDATES_SMART, every.section)
        assertEquals(SettingsSection.NOTIFICATIONS, Setting.notifyUploads.section)
        assertEquals("Refresh", s(SettingsSection.UPDATES_SMART.title))
        assertTrue(Setting.all.indexOf(refresh) < Setting.all.indexOf(every))
    }

    @Test
    fun eachSwitchWritesOnlyItsOwnPref() = runComposeUiTest {
        val graph = graphWith(NewUploadsPref to false, BackgroundRefreshPref to true)
        show(graph)
        switch(Setting.notifyUploads).performScrollTo().performClick()
        waitUntil { stored(graph, NewUploadsPref) }
        assertTrue(stored(graph, BackgroundRefreshPref))
        switch(refresh).performScrollTo().performClick()
        waitUntil { !stored(graph, BackgroundRefreshPref) }
        assertTrue(stored(graph, NewUploadsPref))
    }

    @Test
    fun theIntervalWaitsForBackgroundRefreshNotForNotifications() = runComposeUiTest {
        show(graphWith(NewUploadsPref to false, BackgroundRefreshPref to false))
        val interval = onNode(hasText(s(every.title)) and hasClickAction())
        interval.performScrollTo().assertIsNotEnabled()
        switch(refresh).performScrollTo().performClick()
        waitForIdle()
        interval.assertIsEnabled()
    }

    @Test
    fun blockedNotificationsSaySoAndOpenTheSystemsSettings() = runComposeUiTest {
        val reach = Reach(allowed = false)
        show(graphWith(NewUploadsPref to true), reach = reach)
        onNodeWithText(s(Res.string.notify_system_blocked)).assertExists()
        onNodeWithTag("notify-system-open", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(listOf("notifications"), reach.asked)
        runOnIdle { reach.notificationsAllowed.value = true }
        waitForIdle()
        onNodeWithText(s(Res.string.notify_system_allowed)).assertExists()
        onNodeWithTag("notify-system-open", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun eachBatteryLimitSaysWhatItDoesAndOffersItsOwnWayOut() = runComposeUiTest {
        val reach = Reach(limit = BackgroundLimit.DELAYED)
        show(graphWith(BackgroundRefreshPref to true), reach = reach)
        onNodeWithText(s(Res.string.refresh_battery_delayed)).assertExists()
        onNodeWithTag("refresh-battery-fix", useUnmergedTree = true).performScrollTo().performClick()
        runOnIdle { reach.backgroundLimit.value = BackgroundLimit.STOPPED }
        waitForIdle()
        onNodeWithText(s(Res.string.refresh_battery_stopped)).assertExists()
        onNodeWithTag("refresh-battery-fix", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(listOf("exemption", "app"), reach.asked)
        runOnIdle { reach.backgroundLimit.value = BackgroundLimit.NONE }
        waitForIdle()
        onNodeWithText(s(Res.string.refresh_battery_none)).assertExists()
        onNodeWithTag("refresh-battery-fix", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun iosSaysThatItDecidesWhenAndWhatItDoesNotAllow() = runComposeUiTest {
        val ios = Ios()
        show(graphWith(NewUploadsPref to true, BackgroundRefreshPref to true), checks = ios)
        onNodeWithText(s(Res.string.refresh_ios_decides)).assertExists()
        onNodeWithText(s(Res.string.notify_ios_blocked)).assertDoesNotExist()
        onNodeWithTag("system-checks-open", useUnmergedTree = true).assertDoesNotExist()
        runOnIdle { ios.notificationsAllowed.value = false }
        waitForIdle()
        onNodeWithText(s(Res.string.notify_ios_blocked)).assertExists()
        onNodeWithTag("system-checks-open", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(1, ios.opened)
        runOnIdle {
            ios.notificationsAllowed.value = true
            ios.refresh.value = SystemRefresh.OFF
        }
        waitForIdle()
        onNodeWithText(s(Res.string.refresh_ios_decides)).assertDoesNotExist()
        onNodeWithText(s(Res.string.refresh_ios_off)).assertExists()
        onNodeWithTag("system-checks-open", useUnmergedTree = true).performScrollTo().performClick()
        assertEquals(2, ios.opened)
        runOnIdle { ios.refresh.value = SystemRefresh.UNAVAILABLE }
        waitForIdle()
        onNodeWithText(s(Res.string.refresh_ios_off)).assertExists()
        onNodeWithTag("system-checks-open", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun iosHasNothingToSayAboutWhatIsOff() = runComposeUiTest {
        val ios = Ios().apply {
            notificationsAllowed.value = false
            refresh.value = SystemRefresh.OFF
        }
        show(graphWith(NewUploadsPref to false, BackgroundRefreshPref to false), checks = ios)
        listOf(Res.string.notify_ios_blocked, Res.string.refresh_ios_decides, Res.string.refresh_ios_off).forEach { onNodeWithText(s(it)).assertDoesNotExist() }
    }

    @Test
    fun noBatteryRowWhileNothingRunsInTheBackground() = runComposeUiTest {
        show(graphWith(BackgroundRefreshPref to false), reach = Reach(limit = BackgroundLimit.STOPPED))
        onNodeWithText(s(Setting.refreshBattery.title)).assertDoesNotExist()
    }

    @Test
    fun aRestrictedAppIsStoppedWhateverElseHolds() {
        assertEquals(BackgroundLimit.STOPPED, backgroundLimit(exempt = false, restricted = true))
        assertEquals(BackgroundLimit.STOPPED, backgroundLimit(exempt = true, restricted = true))
        assertEquals(BackgroundLimit.DELAYED, backgroundLimit(exempt = false, restricted = false))
        assertEquals(BackgroundLimit.NONE, backgroundLimit(exempt = true, restricted = false))
    }

    @Test
    fun notificationsSayWhenNothingChecksInTheBackground() = runComposeUiTest {
        show(graphWith(NewUploadsPref to true, BackgroundRefreshPref to true))
        val note = s(Res.string.notify_refresh_off)
        onNodeWithText(note).assertDoesNotExist()
        switch(refresh).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(note).assertExists()
        switch(Setting.notifyUploads).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(note).assertDoesNotExist()
    }

    private fun desktopNote(notifications: DesktopNotifications, on: Boolean, shown: StringResource?) = runComposeUiTest {
        show(graphWith(NewUploadsPref to on), desktop = true, notifications = notifications)
        listOf(Res.string.notify_desktop_none, Res.string.notify_desktop_tray).forEach {
            if (it == shown) onNodeWithText(s(it)).assertExists() else onNodeWithText(s(it)).assertDoesNotExist()
        }
    }

    @Test
    fun aDesktopWithNowhereToPostSaysSo() = desktopNote(DesktopNotifications.NONE, on = true, shown = Res.string.notify_desktop_none)

    @Test
    fun aDesktopThatPostsFromTheTrayAloneSaysSo() = desktopNote(DesktopNotifications.TRAY, on = true, shown = Res.string.notify_desktop_tray)

    @Test
    fun aDesktopThatPostsSaysNothing() = desktopNote(DesktopNotifications.SERVICE, on = true, shown = null)

    @Test
    fun aDesktopWithNotificationsOffSaysNothing() = desktopNote(DesktopNotifications.NONE, on = false, shown = null)

    @Test
    fun closingTheWindowIsMentionedOnlyWhileChecksRun() = runComposeUiTest {
        show(graphWith(BackgroundRefreshPref to true), desktop = true)
        onNodeWithText(s(Res.string.notify_close_quits)).assertExists()
        switch(refresh).performScrollTo().performClick()
        waitForIdle()
        onNodeWithText(s(Res.string.notify_close_quits)).assertDoesNotExist()
    }

    @Test
    fun eachFollowsOwnChoicesAreOneTapAway() = runComposeUiTest {
        val stack = NavState()
        show(testGraph(), shell = testShell(expanded = true, stack = stack))
        onNodeWithText(s(Setting.notifyFollows.title)).performScrollTo().performClick()
        runOnIdle { assertEquals(SubscriptionsRoute, stack.top) }
    }

    @Test
    fun aStoredHideFinishedCanBeTurnedOffAgain() = runComposeUiTest {
        val graph = graphWith(HideWatchedPref to true)
        assertEquals(HideWatchedPref, Setting.feedHideFinished.pref)
        assertEquals(PrefScope.SYNCED, Setting.feedHideFinished.scope)
        show(graph, SettingsSection.FEED)
        switch(Setting.feedHideFinished).performScrollTo().assertIsOn().performClick()
        waitUntil { !stored(graph, HideWatchedPref) }
        switch(Setting.feedHideFinished).assertIsOff()
    }
}
