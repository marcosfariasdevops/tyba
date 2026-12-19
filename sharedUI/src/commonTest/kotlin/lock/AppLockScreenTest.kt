package io.gitlab.marcosfariasdev.tyba.sharedui.lock

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.Attempt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.SecretKind
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DevicesRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_code_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_forgot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_no_screen_lock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_recovery_use
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_unlock
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_devices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class AppLockScreenTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private class DeviceAuth(var secure: Boolean, var answer: Boolean = true) : OsAuth {
        var asked = 0
        override fun available() = secure
        override suspend fun verify(reason: String): Boolean {
            asked++
            return answer
        }
    }

    private fun locked(graph: TestGraph) = AppLock(CoroutineScope(UnconfinedTestDispatcher()), graph.clock).apply { configure(true, LockTimeout.ONE_MINUTE) }

    private fun ComposeUiTest.showLock(graph: TestGraph, lock: AppLock, auth: OsAuth? = null) = setContent { TestHost(graph) { LockScreen(graph.lockSecrets, graph.clock, LockUi(lock, auth)) } }

    private fun ComposeUiTest.settings(graph: TestGraph, lock: AppLock, auth: OsAuth? = null) = setContent {
        TestHost(graph, shell = testShell(expanded = true)) {
            SettingsScreen(SettingsSection.APP_LOCK, {}, null, slots = rememberSettingsSlots(LockUi(lock, auth), onJoinWatch = {}))
        }
    }

    @Test
    fun privacyCategoryHoldsTheLockSearchNetworkAndWireGuard() = assertEquals(listOf(SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY, SettingsSection.NETWORK, SettingsSection.WIREGUARD), SettingsCategory.PRIVACY.sections)

    @Test
    fun wrongPinThenRightPinUnlocks() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.lockSecrets.setSecret(SecretKind.PIN, "2468") }
        val lock = locked(graph)
        showLock(graph, lock)
        onNodeWithTag("lock-field").performTextInput("1111")
        onNodeWithText(str(Res.string.lock_unlock)).performClick()
        assertEquals(LockState.LOCKED, lock.state.value)
        onNodeWithTag("lock-field").performTextInput("2468")
        onNodeWithText(str(Res.string.lock_unlock)).performClick()
    }

    @Test
    fun recoveryCodeSetsANewPinAndShowsANewCode() = runComposeUiTest {
        val graph = testGraph()
        val code = runBlocking { graph.lockSecrets.setSecret(SecretKind.PIN, "2468") }
        val lock = locked(graph)
        showLock(graph, lock)
        onNodeWithText(str(Res.string.lock_forgot)).performClick()
        onNodeWithTag("lock-field").performTextInput(code)
        onNodeWithText(str(Res.string.lock_recovery_use)).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("lock-new").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("lock-new").performTextInput("1357")
        onNodeWithTag("lock-repeat").performTextInput("1357")
        onNodeWithText(str(Res.string.lock_next)).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("lock-code").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("lock-code").assert(hasText(code).not())
        onNodeWithText(str(CoreRes.string.common_done)).assertIsNotEnabled()
        assertEquals(LockState.LOCKED, lock.state.value)
        onNodeWithText(str(Res.string.lock_code_saved)).performClick()
        onNodeWithText(str(CoreRes.string.common_done)).performClick()
        waitUntil(timeoutMillis = 15_000) { lock.state.value == LockState.OPEN }
        assertIs<Attempt.Wrong>(runBlocking { graph.lockSecrets.check("2468") })
        assertEquals(Attempt.Ok, runBlocking { graph.lockSecrets.check("1357") })
    }

    @Test
    fun deviceCredentialIsAskedAtOnce() = runComposeUiTest {
        val graph = testGraph()
        val auth = DeviceAuth(secure = true, answer = false)
        val lock = locked(graph)
        showLock(graph, lock, auth)
        assertEquals(LockState.LOCKED, lock.state.value)
        auth.answer = true
        onNodeWithText(str(Res.string.lock_unlock)).performClick()
    }

    @Test
    fun noScreenLockDisablesTheSwitch() = runComposeUiTest {
        val graph = testGraph()
        settings(graph, locked(graph), DeviceAuth(secure = false))
        onNodeWithText(str(Res.string.lock_no_screen_lock)).assertExists()
        onNode(hasAnyAncestor(hasTestTag("lock-switch")) and isToggleable(), useUnmergedTree = true).assertIsNotEnabled()
    }

    @Test
    fun desktopSwitchTurnsOnOnlyAfterTheCodeIsSaved() = runComposeUiTest {
        val graph = testGraph()
        settings(graph, AppLock(CoroutineScope(UnconfinedTestDispatcher()), graph.clock).apply { configure(false, LockTimeout.ONE_MINUTE) })
        onNode(hasAnyAncestor(hasTestTag("lock-switch")) and isToggleable(), useUnmergedTree = true).performClick()
        onNodeWithTag("lock-new").performTextInput("2468")
        onNodeWithTag("lock-repeat").performTextInput("2468")
        onNodeWithText(str(Res.string.lock_next)).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("lock-code").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(false, runBlocking { graph.prefs.pref(AppLockPref).first() })
        onNodeWithText(str(Res.string.lock_code_saved)).performClick()
        onNodeWithText(str(CoreRes.string.common_done)).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { graph.prefs.pref(AppLockPref).first() } }
        onNodeWithText(str(CoreRes.string.lock_now)).assertExists()
        onNode(hasAnyAncestor(hasTestTag("lock-switch")) and isToggleable(), useUnmergedTree = true).performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { !graph.prefs.pref(AppLockPref).first() } }
        assertNull(runBlocking { graph.lockSecrets.kind() })
    }

    private fun ComposeUiTest.devicesShown() = onAllNodesWithText(str(CoreRes.string.settings_cat_devices)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theNavigatorSurvivesALockAndUnlock() = runComposeUiTest {
        val graph = testGraph()
        val lock = locked(graph).apply { unlock() }
        val requests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
        setContent { TestApp(graph, testPlayerUi(graph), desktop = DesktopUi(openDevices = requests), lock = lock) }
        requests.tryEmit(DevicesRequest())
        waitUntil(timeoutMillis = 15_000) { devicesShown() }
        lock.lockNow()
        waitUntil(timeoutMillis = 15_000) { !devicesShown() }
        lock.unlock()
        waitUntil(timeoutMillis = 15_000) { devicesShown() }
    }

    @Test
    fun aTrayRequestWhileLockedOpensAfterTheUnlock() = runComposeUiTest {
        val graph = testGraph()
        val lock = locked(graph)
        val requests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
        setContent { TestApp(graph, testPlayerUi(graph), desktop = DesktopUi(openDevices = requests), lock = lock) }
        waitForIdle()
        requests.tryEmit(DevicesRequest())
        waitForIdle()
        assertEquals(false, devicesShown())
        lock.unlock()
        waitUntil(timeoutMillis = 15_000) { devicesShown() }
    }
}
