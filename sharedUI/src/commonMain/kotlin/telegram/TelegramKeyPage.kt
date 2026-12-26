package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextPaster
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_about
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_first
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_hash_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_hash_wrong
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_id_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_id_wrong
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_once
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_paste
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_paste_here
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_remove_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_remove_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_signs_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_copy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_copy_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_form
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_form_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_open_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_tools
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_step_tools_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_later_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_names
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_names_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_vpn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_key_trouble_vpn_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_refused_key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.telegram_untold
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Asks for the person's own API key, with how to make one beside it (ADR 0029). */
@Composable
internal fun TelegramKeyPage(page: TelegramPage.Key, state: TelegramUiState, form: TelegramForm, events: TelegramEvents, wide: Boolean) {
    var removing by remember { mutableStateOf(false) }
    TelegramStepLayout(
        wide,
        actions = {
            Button(events.onSaveKey, Modifier.fillMaxWidth().testTag("telegram-key-save"), enabled = state.ready && form.keyId.isNotBlank() && form.keyHash.isNotBlank()) { Text(stringResource(Res.string.telegram_continue)) }
            if (page.stored) {
                TextButton({ removing = true }, Modifier.fillMaxWidth().testTag("telegram-key-remove"), enabled = !state.busy) { Text(stringResource(Res.string.telegram_key_remove), color = MaterialTheme.colorScheme.error) }
            }
        },
        aside = { KeyGuide(wide) },
    ) {
        if (state.untold) StepNote(stringResource(Res.string.telegram_untold), MaterialTheme.colorScheme.error)
        KeyFields(state, form, events)
        StepNotes(state, shownElsewhere = state.refusal == TelegramRefusal.Key)
        StepNote(stringResource(Res.string.telegram_key_about))
        if (page.signedIn) StepNote(stringResource(Res.string.telegram_key_signs_out))
    }
    if (removing) {
        ConfirmDialog(
            stringResource(Res.string.telegram_key_remove_title),
            stringResource(Res.string.telegram_key_remove),
            onConfirm = events.onRemoveKey,
            onDismiss = { removing = false },
            text = stringResource(Res.string.telegram_key_remove_text),
            destructive = true,
        )
    }
}

@Composable
private fun KeyFields(state: TelegramUiState, form: TelegramForm, events: TelegramEvents) {
    val idWrong = form.keyChecked && !TelegramKey.isId(form.keyId)
    val hashWrong = form.keyChecked && !TelegramKey.isHash(form.keyHash)
    val rejected = state.refusal == TelegramRefusal.Key
    fun edit(change: () -> Unit) {
        change()
        form.keyChecked = false
        events.onEdit()
    }
    val pasteId = rememberTextPaster { edit { form.keyId = it.trim() } }
    val pasteHash = rememberTextPaster { edit { form.keyHash = it.trim() } }
    OutlinedTextField(
        form.keyId,
        { edit { form.keyId = it } },
        Modifier.fillMaxWidth().testTag("telegram-key-id"),
        label = { Text("api_id") },
        placeholder = { Text(stringResource(Res.string.telegram_key_paste_here)) },
        trailingIcon = { IconAction(Icons.Default.ContentPaste, stringResource(Res.string.telegram_key_paste, "api_id"), pasteId) },
        supportingText = { Text(stringResource(if (idWrong) Res.string.telegram_key_id_wrong else Res.string.telegram_key_id_hint)) },
        isError = idWrong || rejected,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
    SecretField(
        form.keyHash,
        { edit { form.keyHash = it } },
        "api_hash",
        Modifier.testTag("telegram-key-hash"),
        placeholder = stringResource(Res.string.telegram_key_paste_here),
        supporting = stringResource(
            when {
                rejected -> Res.string.telegram_refused_key
                hashWrong -> Res.string.telegram_key_hash_wrong
                else -> Res.string.telegram_key_hash_hint
            },
        ),
        isError = hashWrong || rejected,
        onDone = events.onSaveKey,
        whenEmpty = { IconAction(Icons.Default.ContentPaste, stringResource(Res.string.telegram_key_paste, "api_hash"), pasteHash) },
    )
}

/** A field whose text is hidden until its eye is pressed; [whenEmpty] is what stands there while it holds nothing. */
@Composable
internal fun SecretField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    onDone: () -> Unit = {},
    whenEmpty: (@Composable () -> Unit)? = null,
) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value,
        onValue,
        modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        trailingIcon = if (value.isEmpty()) {
            whenEmpty
        } else {
            { IconAction(if (shown) Icons.Default.VisibilityOff else Icons.Default.Visibility, stringResource(if (shown) Res.string.telegram_hide else Res.string.telegram_show), { shown = !shown }) }
        },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

@Composable
private fun KeyGuide(wide: Boolean) {
    val browser = LocalUriHandler.current
    var trouble by remember { mutableStateOf(false) }
    if (wide) StepHeading(stringResource(Res.string.telegram_key_first), stringResource(Res.string.telegram_key_once), wide = true)
    if (trouble) {
        KeyTrouble { trouble = false }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            KeyStep(1, Res.string.telegram_key_step_open, Res.string.telegram_key_step_open_hint)
            KeyStep(2, Res.string.telegram_key_step_tools, Res.string.telegram_key_step_tools_hint)
            KeyStep(3, Res.string.telegram_key_step_form, Res.string.telegram_key_step_form_hint)
            KeyStep(4, Res.string.telegram_key_step_copy, Res.string.telegram_key_step_copy_hint)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        FilledTonalButton({ browser.openWeb(KEY_SITE) }, Modifier.testTag("telegram-key-site")) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.telegram_key_open))
        }
        if (!trouble) TextButton({ trouble = true }, Modifier.testTag("telegram-key-trouble")) { Text(stringResource(Res.string.telegram_key_trouble)) }
    }
}

private const val KEY_SITE = "https://my.telegram.org"

@Composable
private fun KeyStep(number: Int, title: StringResource, hint: StringResource) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.lg)) {
    Surface(Modifier.size(StepSize).clearAndSetSemantics {}, CircleShape, MaterialTheme.colorScheme.secondaryContainer) {
        Box(contentAlignment = Alignment.Center) { Text(number.toString(), style = MaterialTheme.typography.labelLarge) }
    }
    TitledText(title, hint)
}

private val StepSize = 32.dp

/** What to try when the site makes no key and only says ERROR. */
@Composable
private fun KeyTrouble(onClose: () -> Unit) = Surface(Modifier.fillMaxWidth().testTag("telegram-key-help"), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.padding(start = TileInset, end = Spacing.sm, top = Spacing.sm, bottom = TileInset), Arrangement.spacedBy(Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.telegram_key_trouble_title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_close), onClose)
        }
        Column(Modifier.padding(end = Spacing.md), Arrangement.spacedBy(Spacing.lg)) {
            TitledText(Res.string.telegram_key_trouble_vpn, Res.string.telegram_key_trouble_vpn_hint)
            TitledText(Res.string.telegram_key_trouble_names, Res.string.telegram_key_trouble_names_hint)
            TitledText(Res.string.telegram_key_trouble_later, Res.string.telegram_key_trouble_later_hint)
        }
    }
}
