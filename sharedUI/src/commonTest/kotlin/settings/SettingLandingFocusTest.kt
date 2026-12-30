package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** A search hit gives its row the keyboard (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class SettingLandingFocusTest : UiTest() {
    @Test fun aHitGivesTheRowTheKeyboard() = runComposeUiTest {
        val graph = testGraph()
        val focus = SettingFocus()
        val keyboard = KeyboardMode()
        setContent {
            keyboard.Capture()
            TestHost(graph) {
                CompositionLocalProvider(LocalSettingFocus provides focus) {
                    SettingRow(Setting.aboutLicense, onClick = {})
                    SettingRow(Setting.aboutSource, onClick = {})
                }
            }
        }
        // why: in touch mode, where the Android host starts, no row takes the focus, so the hit comes from a keyboard
        waitForIdle()
        keyboard.use()
        runOnIdle { focus.seek(Setting.aboutSource) }
        waitFor { focus.target == null }
        onNode(hasText(runBlocking { getString(Setting.aboutSource.title) }) and hasClickAction()).assertIsFocused()
    }
}
