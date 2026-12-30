package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.input.ImeAction
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SecretTextFieldTest : UiTest() {
    private var value by mutableStateOf("")

    private fun ComposeUiTest.show(accept: (String) -> String = { it }) = setContent {
        SecretTextField(value, { value = it }, Modifier.testTag("secret"), accept = accept)
    }

    @Test
    fun everyEditReachesTheScreenAndTheFieldSaysItIsAPassword() = runComposeUiTest {
        show()
        onNodeWithTag("secret").performTextInput("ab")
        onNodeWithTag("secret").performTextInput("c")
        assertEquals("abc", value)
        onNodeWithTag("secret").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
    }

    @Test
    fun whatAcceptCutsStaysOutOfTheField() = runComposeUiTest {
        show { typed -> typed.filter { it in '0'..'9' } }
        onNodeWithTag("secret").performTextInput("1a")
        onNodeWithTag("secret").performTextInput("b2")
        assertEquals("12", value)
    }

    @Test
    fun aValueTheScreenChangesReplacesTheText() = runComposeUiTest {
        value = "wrong"
        show()
        value = ""
        waitForIdle()
        onNodeWithTag("secret").performTextInput("right")
        assertEquals("right", value)
    }

    @Test
    fun anUndoReachesTheScreen() = runComposeUiTest {
        show()
        onNodeWithTag("secret").performTextInput("wrong")
        assertEquals("wrong", value)
        // why: iOS and macOS undo with Command, the others with Ctrl
        for (modifier in listOf(Key.CtrlLeft, Key.MetaLeft)) {
            if (value.isNotEmpty()) onNodeWithTag("secret").performKeyInput { withKeyDown(modifier) { pressKey(Key.Z) } }
            waitForIdle()
        }
        assertEquals("", value)
    }

    @Test
    fun doneHidesTheKeyboardUnlessTheScreenHasItsOwnUse() = runComposeUiTest {
        var hidden = 0
        var done = 0
        val keyboard = object : SoftwareKeyboardController {
            override fun show() = Unit

            override fun hide() {
                hidden++
            }
        }
        var onDone by mutableStateOf<(() -> Unit)?>(null)
        setContent {
            CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                SecretTextField(value, { value = it }, Modifier.testTag("secret"), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), onDone = onDone)
            }
        }
        onNodeWithTag("secret").performImeAction()
        assertEquals(1 to 0, hidden to done)
        onDone = { done++ }
        waitForIdle()
        onNodeWithTag("secret").performImeAction()
        assertEquals(1 to 1, hidden to done)
    }
}
