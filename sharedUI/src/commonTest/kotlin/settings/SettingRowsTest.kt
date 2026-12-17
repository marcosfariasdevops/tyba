package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SettingRowsTest : UiTest() {
    @Test
    fun aSwitchRowIsOneToggleableSwitchNodeCarryingItsTitleAndHint() = runComposeUiTest {
        var on by mutableStateOf(false)
        setContent { SettingsGroup { SwitchRow("Wi-Fi only", "Skip mobile data", on) { on = it } } }
        onNodeWithText("Wi-Fi only")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertTextContains("Skip mobile data", substring = true)
            .assertIsOff()
            .performClick()
        onNodeWithText("Wi-Fi only").assertIsOn()
    }

    @Test
    fun aSettingsRowExposesItsHintInTheSameNodeAsItsTitle() = runComposeUiTest {
        var clicks = 0
        setContent { SettingsGroup { SettingRow("Proxy", "Off", onClick = { clicks++ }) } }
        onNodeWithText("Proxy").assertTextContains("Off", substring = true).performClick()
        kotlin.test.assertEquals(1, clicks)
    }
}
