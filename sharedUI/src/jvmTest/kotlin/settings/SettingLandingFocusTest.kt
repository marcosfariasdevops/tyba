package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

// why: on the desktop only, as Android's touch mode focuses no row
@OptIn(ExperimentalTestApi::class)
class SettingLandingFocusTest {
    @Test fun aHitGivesTheRowTheKeyboard() = runComposeUiTest {
        val graph = testGraph()
        val focus = SettingFocus().also { it.seek(Setting.aboutSource) }
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalSettingFocus provides focus) {
                    SettingRow(Setting.aboutLicense, onClick = {})
                    SettingRow(Setting.aboutSource, onClick = {})
                }
            }
        }
        waitUntil(timeoutMillis = 10_000) { focus.target == null }
        onNode(hasText(runBlocking { getString(Setting.aboutSource.title) }) and hasClickAction()).assertIsFocused()
    }
}
