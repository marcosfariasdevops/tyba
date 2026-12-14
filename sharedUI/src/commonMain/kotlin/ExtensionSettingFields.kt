package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.normalizeServerUrl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sendsSecretInClear
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_secret_cleartext
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_secret_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_secret_unset
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_server_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.groupTile
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingFieldRow(
    title: String,
    hint: String?,
    value: String,
    onValue: (String) -> Unit,
    tag: String,
    masked: Boolean,
    keyboard: KeyboardType,
    canSave: Boolean,
    onSave: () -> Unit,
    onClear: (() -> Unit)?,
    note: String? = null,
    noteIsError: Boolean = false,
) {
    Column(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) {
        OutlinedTextField(
            value,
            onValue,
            Modifier.fillMaxWidth().testTag(tag),
            label = { Text(title) },
            supportingText = hint?.let { { Text(it) } },
            singleLine = true,
            visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            if (onClear != null) TextButton(onClear, Modifier.testTag("$tag-clear")) { Text(stringResource(Res.string.common_clear)) }
            FilledTonalButton(onSave, Modifier.testTag("$tag-save"), enabled = canSave) { Text(stringResource(Res.string.common_save)) }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (noteIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
internal fun TextSettingField(title: String, hint: String?, stored: String?, tag: String, save: (String?) -> Unit) {
    var draft by remember(stored) { mutableStateOf(stored.orEmpty()) }
    SettingFieldRow(
        title, hint, draft, { draft = it }, tag, masked = false, keyboard = KeyboardType.Text,
        canSave = draft.trim() != stored.orEmpty(),
        onSave = { save(draft.trim().ifEmpty { null }) },
        onClear = stored?.let { { save(null) } },
    )
}

@Composable
internal fun ServerSettingField(title: String, hint: String?, stored: String?, tag: String, save: (String?) -> Unit) {
    var draft by remember(stored) { mutableStateOf(stored.orEmpty()) }
    var invalid by remember { mutableStateOf(false) }
    SettingFieldRow(
        title, hint, draft, { draft = it }, tag, masked = false, keyboard = KeyboardType.Uri,
        canSave = draft.trim() != stored.orEmpty(),
        onSave = {
            if (draft.isBlank()) {
                invalid = false
                save(null)
            } else {
                runCatching { normalizeServerUrl(draft) }.onSuccess {
                    save(it)
                    draft = it
                    invalid = false
                }.onFailure { invalid = true }
            }
        },
        onClear = stored?.let { { save(null) } },
        note = if (invalid) stringResource(Res.string.ext_server_invalid) else null,
        noteIsError = true,
    )
}

/** [SecretSettingField] over [library]'s settings; a screen on a ViewModel takes the form with the stored state. */
@Composable
internal fun SecretSettingField(library: Library, extensionId: String, spec: SettingSpec, title: String, hint: String?, cleartextHost: String?) {
    val secret = rememberPref(library.prefs, extensionSecretPref(extensionId, spec.key))
    SecretSettingField(spec, title, hint, cleartextHost, secret.value != null, secret::set)
}

/**
 * A secret of an extension's settings (`extensionSecretPref`): never shown back, only whether one is [stored]; [onSet] stores the one typed, or
 * null to clear it. [cleartextHost] names the server it would go to unencrypted ([cleartextServer]).
 */
@Composable
internal fun SecretSettingField(spec: SettingSpec, title: String, hint: String?, cleartextHost: String?, stored: Boolean, onSet: (String?) -> Unit) {
    var draft by remember { mutableStateOf("") }
    SettingFieldRow(
        title, hint, draft, { draft = it }, "ext-setting-${spec.key}", masked = true, keyboard = KeyboardType.Password,
        canSave = draft.isNotEmpty(),
        onSave = {
            onSet(draft)
            draft = ""
        },
        onClear = if (stored) ({ onSet(null) }) else null,
        note = stringResource(if (stored) Res.string.ext_secret_saved else Res.string.ext_secret_unset),
    )
    if (cleartextHost != null) SettingNote(stringResource(Res.string.ext_secret_cleartext, cleartextHost), MaterialTheme.colorScheme.error)
}

@Composable
internal fun rememberCleartextServer(library: Library, extensionId: String, specs: List<SettingSpec>): String? = cleartextServer(specs.filter { it.type == SETTING_SERVER }.map { spec -> key(spec.key) { rememberPref(library.prefs, extensionSettingPref(extensionId, spec.key)).value } })

/** The host of the first of [servers] (the values of an extension's server settings) a secret would go to unencrypted, or null for none. */
internal fun cleartextServer(servers: List<String?>): String? = servers.firstOrNull { it != null && sendsSecretInClear(it) }?.substringAfter("://")?.substringBefore('/')
