package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.inbox_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_channel_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_mode_never
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_unavailable
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class NotifyBellTest : UiTest() {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    @Test fun theBellMenuHoldsTheNotificationChoiceAndTheInboxCheckbox() = runComposeUiTest {
        var shown by mutableStateOf(true)
        var mode by mutableStateOf(NotifyMode.DEFAULT)
        setContent { TestHost(testGraph()) { NotifyBellAction(mode, { mode = it }, shown) { shown = it } } }
        onNodeWithContentDescription(str(CoreRes.string.notify_channel)).performClick()

        val inbox = str(CoreRes.string.inbox_show)
        onNodeWithText(inbox).assertIsOn().assertHasClickAction().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
        onNodeWithText(inbox).performClick()
        onNodeWithText(inbox).assertIsOff()
        assertEquals(false, shown)
        assertEquals(NotifyMode.DEFAULT, mode)

        onNodeWithText(str(CoreRes.string.notify_channel_mode, str(CoreRes.string.notify_mode_never))).performClick()
        assertEquals(NotifyMode.NEVER, mode)
        assertEquals(false, shown)
        onNodeWithText(inbox).assertDoesNotExist()
    }

    @Test fun withoutBackgroundChecksTheBellSaysSoAndKeepsTheInboxCheckbox() = runComposeUiTest {
        var shown by mutableStateOf(true)
        var mode by mutableStateOf(NotifyMode.DEFAULT)
        setContent {
            TestHost(testGraph()) {
                CompositionLocalProvider(LocalBackgroundChecks provides false) { NotifyBellAction(mode, { mode = it }, shown) { shown = it } }
            }
        }
        onNodeWithContentDescription(str(CoreRes.string.notify_channel)).performClick()
        onNodeWithText(str(CoreRes.string.notify_unavailable)).assertIsNotEnabled().performClick()
        onNodeWithText(str(CoreRes.string.notify_channel_mode, str(CoreRes.string.notify_mode_never))).assertDoesNotExist()
        onNodeWithText(str(CoreRes.string.inbox_show)).performClick()
        assertEquals(NotifyMode.DEFAULT to false, mode to shown)
    }
}
