package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The undo of a [SecretTextField]. */
// why: here and not in commonTest, since Robolectric's keyboard types the letter of a shortcut (Ctrl+Z gives a z), which a device does not
@OptIn(ExperimentalTestApi::class)
class SecretTextFieldUndoTest : UiTest() {
    private var value by mutableStateOf("")

    @Test fun anUndoReachesTheScreen() = runComposeUiTest {
        setContent { SecretTextField(value, { value = it }, Modifier.testTag("secret")) }
        onNodeWithTag("secret").performTextInput("wrong")
        assertEquals("wrong", value)
        // why: macOS undoes with Command, the others with Ctrl
        for (modifier in listOf(Key.CtrlLeft, Key.MetaLeft)) {
            if (value.isNotEmpty()) onNodeWithTag("secret").performKeyInput { withKeyDown(modifier) { pressKey(Key.Z) } }
            waitForIdle()
        }
        assertEquals("", value)
    }
}
