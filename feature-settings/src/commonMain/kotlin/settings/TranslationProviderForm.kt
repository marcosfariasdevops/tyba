package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address_invalid
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address_not_local
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address_not_secure
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_alias
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_alias_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_alias_missing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_gone
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_http_desktop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_blocked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_invalid
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_needed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_not_stored
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_optional
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_paste
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_paste_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_removed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_missing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_open
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_name
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_name_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_name_missing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_no_model_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_outside
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_own
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_rejected_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_rejected_none_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_send
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_send_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_send_unnamed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_silent_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_store_check
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_store_desktop
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_store_device
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_store_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_short
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DraftProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageBack
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextPaster
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The page of one provider, new or saved, with its test and what the test says. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ProviderFormPage(state: TranslationProviderState, form: ProviderForm, actions: ProviderFormActions) {
    var open by remember { mutableStateOf<FormDialog?>(null) }
    val title = form.saved?.name ?: stringResource(if (form.draft.external) SettingsRes.string.ai_provider_outside else SettingsRes.string.ai_provider_own)
    BackHandler { actions.close() }
    // why: with room to spare the buttons sit at the page's end, as in the other forms, and under the fields where the page scrolls
    val viewport = with(LocalDensity.current) { (LocalPageScroll.current?.viewportSize ?: 0).toDp() }
    Column(Modifier.heightIn(min = (viewport - PageInset).coerceAtLeast(0.dp)), Arrangement.SpaceBetween) {
        Column {
            PageBack(actions::close, title)
            Column(Modifier.padding(horizontal = GroupInset), Arrangement.spacedBy(Spacing.md)) {
                if (state.store != null) StoreNotice(actions::checkStore)
                ProviderFields(state, form, actions) { open = FormDialog.MODEL }
            }
            if (form.draft.external) {
                SettingsGroup(Modifier.padding(top = Spacing.sm)) {
                    val label = form.host?.let { stringResource(SettingsRes.string.ai_provider_send, it) } ?: stringResource(SettingsRes.string.ai_provider_send_unnamed)
                    SwitchRow(label, stringResource(SettingsRes.string.ai_provider_send_hint), form.allowed, enabled = form.host != null) { on -> if (on) open = FormDialog.ALLOW else actions.allow(false) }
                }
            }
            Column(Modifier.padding(horizontal = GroupInset, vertical = Spacing.sm)) {
                state.test?.let { TestNotice(it, form, actions::stopTest) }
                if (state.problem == DraftProblem.GONE) StepNote(stringResource(SettingsRes.string.ai_provider_gone), MaterialTheme.colorScheme.error)
                if (form.saved != null) {
                    TextButton({ open = FormDialog.DELETE }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(SettingsRes.string.ai_provider_delete)) }
                }
            }
        }
        // why: an outside service asks before the first text goes to it, so saving one that has no answer yet asks here
        FormActions(state, actions::test) { if (form.draft.external && !form.allowed && form.host != null) open = FormDialog.ALLOW_AND_SAVE else actions.save() }
    }
    FormDialogs(open, state, form, actions) { open = it }
}

/** The space [SettingsPage] keeps over and under its content. */
private val PageInset = Spacing.sm + Spacing.xl

private enum class FormDialog { MODEL, ALLOW, ALLOW_AND_SAVE, REMOVE_KEY, DELETE }

@Composable
private fun FormDialogs(open: FormDialog?, state: TranslationProviderState, form: ProviderForm, actions: ProviderFormActions, show: (FormDialog?) -> Unit) {
    val name = form.saved?.name.orEmpty()
    val alias = form.saved?.key?.alias.orEmpty()
    when (open) {
        FormDialog.MODEL -> ModelDialog(form, { show(null) }) {
            show(null)
            actions.changeModel(it)
        }

        FormDialog.ALLOW, FormDialog.ALLOW_AND_SAVE -> {
            val then = { if (open == FormDialog.ALLOW_AND_SAVE) actions.save() }
            ConsentDialog(
                form.host.orEmpty(),
                onAllow = {
                    show(null)
                    actions.allow(true)
                    then()
                },
                onRefuse = {
                    show(null)
                    then()
                },
                onDismiss = { show(null) },
            )
        }

        FormDialog.REMOVE_KEY -> ConfirmDialog(
            stringResource(SettingsRes.string.ai_provider_remove_key_title, alias),
            stringResource(SettingsRes.string.ai_provider_remove_key_do),
            onConfirm = actions::removeKey,
            onDismiss = { show(null) },
            text = stringResource(SettingsRes.string.ai_provider_remove_key_text, name, alias),
            destructive = true,
        )

        FormDialog.DELETE -> ConfirmDialog(
            stringResource(SettingsRes.string.ai_provider_delete_title, name),
            stringResource(SettingsRes.string.ai_provider_delete_do),
            onConfirm = { form.saved?.let { actions.delete(it.id) } },
            onDismiss = { show(null) },
            text = stringResource(SettingsRes.string.ai_provider_delete_text),
            destructive = true,
        )

        null -> Unit
    }
    val key = form.saved?.key
    if (state.replacing && key != null && open == null) ReplaceKeyDialog(key, state, actions) { show(FormDialog.REMOVE_KEY) }
}

@Composable
private fun StoreNotice(onCheck: () -> Unit) = ProviderNotice(
    Icons.Default.Lock,
    stringResource(if (LocalDesktop.current) SettingsRes.string.ai_provider_store_desktop else SettingsRes.string.ai_provider_store_device),
    stringResource(SettingsRes.string.ai_provider_store_text),
    NoticeTone.ERROR,
) { NoticeAction(stringResource(SettingsRes.string.ai_provider_store_check), onClick = onCheck) }

@Composable
private fun FormActions(state: TranslationProviderState, onTest: () -> Unit, onSave: () -> Unit) = BoxWithConstraints(Modifier.padding(horizontal = GroupInset, vertical = Spacing.sm)) {
    val wide = paneSizeClass(maxWidth).atLeastMedium
    Row(Modifier.fillMaxWidth(), if (wide) Arrangement.SpaceBetween else Arrangement.spacedBy(Spacing.sm)) {
        FilledTonalButton(onTest, enabled = state.canTest) { Text(stringResource(if (wide) SettingsRes.string.ai_provider_test else SettingsRes.string.ai_provider_test_short)) }
        Button(onSave, if (wide) Modifier.widthIn(min = SaveWidth) else Modifier.weight(1f), enabled = state.canSave) { Text(stringResource(SettingsRes.string.ai_provider_save)) }
    }
}

private val SaveWidth = 140.dp

/** The fields, two beside each other where they fit. */
@Composable
private fun ProviderFields(state: TranslationProviderState, form: ProviderForm, actions: ProviderFormActions, onModel: () -> Unit) = BoxWithConstraints {
    val pair: @Composable (@Composable (Modifier) -> Unit, @Composable (Modifier) -> Unit) -> Unit = if (paneSizeClass(maxWidth).atLeastMedium) {
        { first, second ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    } else {
        { first, second ->
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
    val failed = (state.test as? ProviderTest.Failed)?.problem
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        pair(
            { FormField(form.draft.name, actions::changeName, SettingsRes.string.ai_provider_name, SettingsRes.string.ai_provider_name_hint, it, error = SettingsRes.string.ai_provider_name_missing.takeIf { state.problem == DraftProblem.NAME_MISSING }) },
            { AddressField(form.draft.baseUrl, actions::changeAddress, addressError(state.problem, failed), SettingsRes.string.ai_provider_http_desktop.takeIf { !form.draft.external && !LocalDesktop.current }, it) },
        )
        pair(
            { FormField(form.draft.key?.alias.orEmpty(), actions::changeAlias, SettingsRes.string.ai_provider_alias, SettingsRes.string.ai_provider_alias_hint, it, error = SettingsRes.string.ai_provider_alias_missing.takeIf { state.problem == DraftProblem.KEY_NAME_MISSING }) },
            { KeyField(state, form, actions, keyError(state, form, failed), it) },
        )
        ModelField(form, modelError(state.problem, failed), onModel)
    }
}

private fun addressError(problem: DraftProblem?, failed: ProviderProblem?): StringResource? = when (problem) {
    DraftProblem.ADDRESS_INVALID -> SettingsRes.string.ai_provider_address_invalid
    DraftProblem.ADDRESS_NOT_LOCAL -> SettingsRes.string.ai_provider_address_not_local
    DraftProblem.ADDRESS_NOT_SECURE -> SettingsRes.string.ai_provider_address_not_secure
    else -> SettingsRes.string.ai_provider_silent_field.takeIf { failed == ProviderProblem.UNREACHABLE }
}

private fun keyError(state: TranslationProviderState, form: ProviderForm, failed: ProviderProblem?): StringResource? = when {
    // why: the reason a new key was refused shows in the dialog it was typed in
    state.replacing -> null

    failed == ProviderProblem.KEY_REJECTED -> if (form.sent().key == null) SettingsRes.string.ai_provider_rejected_none_field else SettingsRes.string.ai_provider_rejected_field

    form.saved?.key?.saved == true && !form.keyServer && form.draft.key?.secret == null -> SettingsRes.string.ai_provider_key_needed

    else -> secretError(state.problem)
}

internal fun secretError(problem: DraftProblem?): StringResource? = when (problem) {
    DraftProblem.KEY_INVALID -> SettingsRes.string.ai_provider_key_invalid
    DraftProblem.KEY_NEEDED -> SettingsRes.string.ai_provider_rejected_none_field
    DraftProblem.KEY_NOT_STORED -> SettingsRes.string.ai_provider_key_not_stored
    else -> null
}

private fun modelError(problem: DraftProblem?, failed: ProviderProblem?): StringResource? = when {
    problem == DraftProblem.MODEL_MISSING -> SettingsRes.string.ai_provider_model_missing
    failed == ProviderProblem.MODEL_NOT_FOUND -> SettingsRes.string.ai_provider_no_model_field
    else -> null
}

@Composable
private fun FormField(value: String, onValue: (String) -> Unit, label: StringResource, hint: StringResource, modifier: Modifier, error: StringResource?) = VoiceTextField(
    value,
    onValue,
    modifier,
    label = { Text(stringResource(label)) },
    placeholder = { Text(stringResource(hint)) },
    supportingText = error?.let { { Text(stringResource(it)) } },
    isError = error != null,
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
)

@Composable
private fun AddressField(value: String, onValue: (String) -> Unit, error: StringResource?, note: StringResource?, modifier: Modifier) = OutlinedTextField(
    value,
    onValue,
    modifier,
    label = { Text(stringResource(SettingsRes.string.ai_provider_address)) },
    placeholder = { Text("https://") },
    supportingText = (error ?: note)?.let { { Text(stringResource(it)) } },
    isError = error != null,
    singleLine = true,
    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
)

/** The key: masked with the way to replace it while the form keeps the saved one, else a field to paste one in. */
@Composable
private fun KeyField(state: TranslationProviderState, form: ProviderForm, actions: ProviderFormActions, error: StringResource?, modifier: Modifier) {
    val blocked = state.store != null
    val key = form.sent().key
    val note = error ?: when {
        form.saved?.key?.saved == false && key != null && key.secret == null -> SettingsRes.string.ai_provider_key_removed
        form.draft.external || key != null -> SettingsRes.string.ai_provider_key_note
        else -> SettingsRes.string.ai_provider_key_optional
    }
    if (form.keepsKey && !blocked) {
        PickField(MASK, stringResource(SettingsRes.string.ai_provider_key), null, Icons.Default.Edit, stringResource(SettingsRes.string.ai_provider_replace), note, error != null, modifier, actions::openReplace)
    } else {
        SecretField(form.draft.key?.secret.orEmpty(), actions::changeKey, SettingsRes.string.ai_provider_key, note, error != null, modifier, enabled = !blocked)
    }
}

// why: as many dots whatever the key is, so its length does not show
private const val MASK = "••••••••••••••••"

/** A field for a key, typed or pasted, that never shows it. */
@Composable
internal fun SecretField(value: String, onValue: (String) -> Unit, label: StringResource, note: StringResource, isError: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val paste = rememberTextPaster { onValue(it.trim()) }
    OutlinedTextField(
        value,
        onValue,
        modifier,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(if (enabled) SettingsRes.string.ai_provider_key_paste_hint else SettingsRes.string.ai_provider_key_blocked)) },
        trailingIcon = { IconAction(Icons.Default.ContentPaste, stringResource(SettingsRes.string.ai_provider_key_paste), paste, enabled = enabled) },
        supportingText = { Text(stringResource(if (enabled) note else SettingsRes.string.ai_provider_key_blocked)) },
        isError = isError,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
    )
}

@Composable
private fun ModelField(form: ProviderForm, error: StringResource?, onOpen: () -> Unit) = PickField(
    form.draft.modelName.ifBlank { form.draft.model },
    stringResource(SettingsRes.string.ai_provider_model),
    stringResource(SettingsRes.string.ai_provider_model_hint),
    Icons.Default.ExpandMore,
    stringResource(SettingsRes.string.ai_provider_model_open),
    error,
    error != null,
    Modifier.fillMaxWidth(),
    onOpen,
)

/** A field whose value is not typed in it: a press anywhere on it, or its button, opens what changes it. */
@Composable
private fun PickField(value: String, label: String, hint: String?, icon: ImageVector, action: String, note: StringResource?, isError: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val presses = remember { MutableInteractionSource() }
    val current by rememberUpdatedState(onOpen)
    LaunchedEffect(presses) { presses.interactions.collect { if (it is PressInteraction.Release) current() } }
    OutlinedTextField(
        value,
        {},
        modifier,
        readOnly = true,
        label = { Text(label) },
        placeholder = hint?.let { { Text(it) } },
        trailingIcon = { IconAction(icon, action, onOpen) },
        supportingText = note?.let { { Text(stringResource(it)) } },
        isError = isError,
        singleLine = true,
        interactionSource = presses,
    )
}
