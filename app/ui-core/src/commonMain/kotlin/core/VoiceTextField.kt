package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceStep

/**
 * Material's outlined text field with a microphone to speak into it (docs/voice-typing.md), the one every field for words uses. One for a password, a
 * key, an address or a number is a plain field: speech gives none of them right. [modifier] places the field and what voice typing says under it;
 * [fieldModifier] is for the field alone, such as its focus and its test tag. A field that takes code as well as words [dictates] only while it takes words.
 */
@Composable
fun VoiceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    enabled: Boolean = true,
    dictates: Boolean = true,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
) {
    val input = rememberTextAndVoice(value, dictates, onValueChange)
    val offered = enabled && dictates && LocalVoiceTyping.current != null
    // why: Material centres a trailing icon, while in a tall field the microphone belongs at the end of the text; under the field's own line that place is not known
    val corner = offered && !singleLine && supportingText == null
    Layout(
        contents = listOf(
            {
                OutlinedTextField(
                    value = input.text.shown(value),
                    onValueChange = input.text::typed,
                    modifier = fieldModifier,
                    enabled = enabled,
                    label = label,
                    placeholder = placeholder,
                    leadingIcon = leadingIcon,
                    trailingIcon = when {
                        !offered -> trailingIcon
                        corner -> ({ Spacer(Modifier.size(Sizes.touchTarget)) })
                        else -> ({ VoiceTrailing(input.voice, trailingIcon) })
                    },
                    supportingText = supportingText,
                    isError = isError,
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    singleLine = singleLine,
                    minLines = minLines,
                    maxLines = maxLines,
                    colors = spokenColors(input.voice),
                )
            },
            { if (corner) VoiceTrailing(input.voice, trailingIcon) },
            { if (offered) PanelInView(input.voice) },
        ),
        modifier = modifier,
    ) { (fields, buttons, panels), constraints ->
        val field = fields.single().measure(constraints)
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val button = buttons.firstOrNull()?.measure(loose)
        val panel = panels.firstOrNull()?.measure(loose.copy(maxWidth = field.width))
        val gap = if (panel == null) 0 else Spacing.sm.roundToPx()
        val inset = CornerInset.roundToPx()
        layout(field.width, field.height + gap + (panel?.height ?: 0)) {
            field.placeRelative(0, 0)
            button?.placeRelative(field.width - button.width - inset, field.height - button.height - inset)
            panel?.placeRelative(0, field.height + gap)
        }
    }
}

private val CornerInset = 4.dp

/** The field's own icon, then the microphone. */
@Composable
private fun VoiceTrailing(field: SpokenField, own: (@Composable () -> Unit)?) = Row(verticalAlignment = Alignment.CenterVertically) {
    own?.invoke()
    VoiceButton(field)
}

/** The [VoicePanel] of [field], which the page scrolls to when it opens: under the last field of a form it would open out of sight. */
@Composable
private fun PanelInView(field: SpokenField) {
    val step = LocalVoiceTyping.current?.let { rememberVoiceStep(it, field) } ?: return
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(step::class) { place.bringIntoView() }
    VoicePanel(field, Modifier.bringIntoViewRequester(place))
}

/** A field that listens is outlined like one with the focus, which pressing the microphone does not give it: that would open the keyboard. */
@Composable
private fun spokenColors(field: SpokenField): TextFieldColors {
    val step = LocalVoiceTyping.current?.let { rememberVoiceStep(it, field) }
    if (step !is VoiceStep.Listening) return OutlinedTextFieldDefaults.colors()
    return OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedLabelColor = MaterialTheme.colorScheme.primary)
}
