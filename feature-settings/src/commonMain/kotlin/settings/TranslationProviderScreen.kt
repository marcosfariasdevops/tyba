package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_address
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_alias
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_message
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_delete_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_description
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_error
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_key_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_name
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_limit
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_test_success
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_testing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_title
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationEndpoint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TranslationProviderScreen(vm: TranslationSettingsViewModel, back: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val config = state.configuration
    var name by remember(config) { mutableStateOf(config?.endpoint?.name.orEmpty()) }
    var address by remember(config) { mutableStateOf(config?.endpoint?.baseUrl.orEmpty()) }
    var model by remember(config) { mutableStateOf(config?.endpoint?.model.orEmpty()) }
    var alias by remember(config) { mutableStateOf(config?.alias.orEmpty()) }
    var key by remember(config) { mutableStateOf("") }
    var external by remember(config) { mutableStateOf(config?.endpoint?.allowExternal ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val unchanged = config != null && name == config.endpoint.name && address == config.endpoint.baseUrl &&
        model == config.endpoint.model && alias == config.alias.orEmpty() && external == config.endpoint.allowExternal && key.isEmpty()

    SubPage(stringResource(SettingsRes.string.ai_provider_title), back) {
        Column(Modifier.fillMaxWidth().padding(horizontal = TileInset), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(stringResource(SettingsRes.string.ai_provider_description))
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SettingsRes.string.ai_provider_name)) }, singleLine = true)
            OutlinedTextField(address, {
                if (address != it) external = false
                address = it
            }, Modifier.fillMaxWidth(), label = { Text(stringResource(SettingsRes.string.ai_provider_address)) }, singleLine = true)
            OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SettingsRes.string.ai_provider_model)) }, singleLine = true)
            OutlinedTextField(alias, { alias = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SettingsRes.string.ai_provider_alias)) }, singleLine = true)
            OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SettingsRes.string.ai_provider_key)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
            Text(stringResource(SettingsRes.string.ai_provider_key_hint))
            SwitchRow(stringResource(SettingsRes.string.ai_provider_consent), checked = external, onChange = { external = it })
            if (state.error == TranslationSettingsError.Configuration) Text(stringResource(SettingsRes.string.ai_provider_error))
            when (if (unchanged) state.connection else TranslationConnectionStatus.NotTested) {
                TranslationConnectionStatus.Success -> Text(stringResource(SettingsRes.string.ai_provider_test_success))
                TranslationConnectionStatus.Failed -> Text(stringResource(SettingsRes.string.ai_provider_test_failed))
                TranslationConnectionStatus.LimitReached -> Text(stringResource(SettingsRes.string.ai_provider_test_limit))
                TranslationConnectionStatus.NotTested -> Unit
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = vm::testConnection, enabled = unchanged && !state.testing) {
                    Text(stringResource(if (state.testing) SettingsRes.string.ai_provider_testing else SettingsRes.string.ai_provider_test))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.configure(TranslationEndpoint(address.trim(), model.trim(), external, name.trim()), alias.trim().ifBlank { null }, key.ifBlank { null })
                    },
                    enabled = !unchanged && !state.testing && name.isNotBlank() && address.isNotBlank() && model.isNotBlank() && (alias.isBlank() == key.isBlank()),
                ) { Text(stringResource(SettingsRes.string.ai_provider_save)) }
            }
            Text(stringResource(SettingsRes.string.ai_provider_test_hint))
            if (config != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(SettingsRes.string.ai_provider_delete)) }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(SettingsRes.string.ai_provider_delete_title),
            text = stringResource(SettingsRes.string.ai_provider_delete_message),
            confirmLabel = stringResource(SettingsRes.string.ai_provider_delete),
            onConfirm = {
                confirmDelete = false
                vm.disable()
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}
