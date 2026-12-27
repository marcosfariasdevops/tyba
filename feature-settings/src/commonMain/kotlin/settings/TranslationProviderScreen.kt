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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TranslationProviderScreen(vm: TranslationProviderViewModel, back: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val config = state.inUse
    var name by remember(config) { mutableStateOf(config?.name.orEmpty()) }
    var address by remember(config) { mutableStateOf(config?.baseUrl.orEmpty()) }
    var model by remember(config) { mutableStateOf(config?.model.orEmpty()) }
    var alias by remember(config) { mutableStateOf(config?.key?.alias.orEmpty()) }
    var key by remember(config) { mutableStateOf("") }
    var external by remember(config) { mutableStateOf(config?.external ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val unchanged = config != null && name == config.name && address == config.baseUrl &&
        model == config.model && alias == config.key?.alias.orEmpty() && external == config.external && key.isEmpty()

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
            if (state.refused != null) Text(stringResource(SettingsRes.string.ai_provider_error))
            when (state.test.takeIf { unchanged }) {
                is ProviderTest.Connected -> Text(stringResource(SettingsRes.string.ai_provider_test_success))
                is ProviderTest.Failed, is ProviderTest.Invalid -> Text(stringResource(SettingsRes.string.ai_provider_test_failed))
                ProviderTest.LimitReached -> Text(stringResource(SettingsRes.string.ai_provider_test_limit))
                ProviderTest.AskingModels, is ProviderTest.AskingModel, null -> Unit
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(modifier = Modifier.weight(1f), onClick = { config?.let { vm.test(it.draft()) } }, enabled = unchanged && !state.testing) {
                    Text(stringResource(if (state.testing) SettingsRes.string.ai_provider_testing else SettingsRes.string.ai_provider_test))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.save(ProviderDraft(config?.id, name.trim(), address.trim(), model.trim(), external = external, key = if (key.isBlank()) null else KeyDraft(alias.trim(), key)))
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
                config?.let { vm.delete(it.id) }
            },
            onDismiss = { confirmDelete = false },
            destructive = true,
        )
    }
}
