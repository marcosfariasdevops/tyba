package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

/** Material's outlined field for a secret: dots stand for the [value] its screen keeps unless [shown], and [onValue] gets every edit after [accept] has cut what does not belong. The keyboard's own action hides it where [onDone] is null. */
@Composable
fun SecretTextField(
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    shown: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    onDone: (() -> Unit)? = null,
    accept: (String) -> String = { it },
) {
    // why: not rememberTextFieldState, which writes the text to the saved state of the activity
    val state = remember { TextFieldState(value) }
    val send by rememberUpdatedState(onValue)
    val cut by rememberUpdatedState(accept)
    var told by remember { mutableStateOf(value) }
    val tell = { text: String ->
        if (text != told) {
            told = text
            send(text)
        }
    }
    SideEffect(value) {
        told = value
        if (value != state.text.toString()) state.setTextAndPlaceCursorAtEnd(value)
    }
    // why: an undo or a redo changes the text without passing the input transformation
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { tell(it) } }
    OutlinedSecureTextField(
        state,
        modifier,
        enabled = enabled,
        label = label?.let { { it() } },
        placeholder = placeholder,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        inputTransformation = remember {
            InputTransformation {
                val typed = asCharSequence().toString()
                val kept = cut(typed)
                if (kept != typed) replace(0, length, kept)
                tell(kept)
            }
        },
        textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
    )
}
