package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_uninstall
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ExtensionPageScrollTest : UiTest() {
    private val manifest = buildString {
        append("""{"id":"e","name":"Long Ext","version":"1","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":[],"settings":[""")
        append((0 until 30).joinToString(",") { """{"key":"s$it","type":"toggle","title":"Toggle $it"}""" })
        append("]}")
    }

    private fun ComposeUiTest.openLongPage(shell: Shell) {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("e", "https://r/index.json", "Long Ext", "1", manifest, "", "sig", 0))
        }
        requestedExtensionPage.value = null
        setContent { TestHost(graph, shell = shell) { SettingsScreen(SettingsSection.INSTALLED, { }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        openInstalledExtension("Long Ext")
    }

    private fun ComposeUiTest.assertScrollsToUninstall() {
        val uninstall = runBlocking { getString(Res.string.ext_uninstall) }
        onNodeWithText(uninstall).assertIsNotDisplayed()
        onNodeWithText(uninstall).performScrollTo().assertIsDisplayed()
        onNodeWithText("Toggle 0").assertIsNotDisplayed()
    }

    @Test fun aLongExtensionPageScrollsToItsLastRowInPortrait() = runComposeUiTest(400, 800) {
        openLongPage(testShell())
        assertScrollsToUninstall()
    }

    @Test fun aLongExtensionPageScrollsToItsLastRowInLandscape() = runComposeUiTest(900, 400) {
        openLongPage(Shell(Navigator(NavState(), Overlays(PlayerSheet())), NavigationSuiteType.ShortNavigationBarCompact, windowInfo(900, 400)))
        assertScrollsToUninstall()
    }

    @Test fun aSwipeUpMovesTheFirstToggleOffTheScreen() = runComposeUiTest(400, 800) {
        openLongPage(testShell())
        val before = onNodeWithText("Toggle 0").fetchSemanticsNode().positionInRoot.y
        onNode(hasScrollAction()).performTouchInput { swipeUp() }
        waitForIdle()
        val after = onNodeWithText("Toggle 0").fetchSemanticsNode().positionInRoot.y
        assertTrue(after < before, "before=$before after=$after")
    }
}
