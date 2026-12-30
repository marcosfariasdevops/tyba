package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_never
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_no
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_sent
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_consent_yes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_from
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_other_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_other_name
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_search
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_test_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_model_use
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_remove_key
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace_new
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace_note
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_replace_text
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentShapes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Asks whether text may go to [host], and says what is and is not sent. [onRefuse] is the answer "Not now", [onDismiss] no answer. */
@Composable
internal fun ConsentDialog(host: String, onAllow: () -> Unit, onRefuse: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("ai-provider-consent"),
    icon = { Icon(Icons.Outlined.Cloud, null) },
    title = { Text(stringResource(SettingsRes.string.ai_provider_consent_title, host)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.md)) {
            Text(stringResource(SettingsRes.string.ai_provider_consent_text))
            Fact(Icons.Default.Check, stringResource(SettingsRes.string.ai_provider_consent_sent))
            Fact(Icons.Default.Lock, stringResource(SettingsRes.string.ai_provider_consent_never))
        }
    },
    confirmButton = { TextButton(onAllow) { Text(stringResource(SettingsRes.string.ai_provider_consent_yes)) } },
    dismissButton = { TextButton(onRefuse) { Text(stringResource(SettingsRes.string.ai_provider_consent_no)) } },
)

@Composable
private fun Fact(icon: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
    Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
}

/** A new key for the saved provider, which takes the name of [key] and its next version; [onRemove] asks before the key goes. */
@Composable
internal fun ReplaceKeyDialog(key: ProviderKey, state: TranslationProviderState, actions: ProviderKeyActions, onRemove: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    SideEffect(focus) { focus.requestFocus() }
    val error = secretError(state.refused)
    AdaptiveDialog(actions::closeReplace, fullSheet = true, tag = "ai-provider-replace") { padding ->
        Column(padding.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.lg)) {
            Text(stringResource(SettingsRes.string.ai_provider_replace), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(SettingsRes.string.ai_provider_replace_text, key.alias, key.version, key.version + 1),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecretField(typed, { typed = it }, SettingsRes.string.ai_provider_replace_new, error ?: SettingsRes.string.ai_provider_replace_note, error != null, Modifier.fillMaxWidth().focusRequester(focus))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton(onRemove, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(SettingsRes.string.ai_provider_remove_key)) }
                Button({ actions.replaceKey(typed) }, enabled = typed.isNotBlank() && !state.saving) { Text(stringResource(SettingsRes.string.ai_provider_replace_do)) }
            }
        }
    }
}

/** The models the last test listed, with a search, and a field for one the list does not have. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ModelDialog(form: ProviderForm, onDismiss: () -> Unit, onPick: (ProviderModel) -> Unit) {
    val listed = form.models.any { it.id == form.draft.model }
    var query by remember { mutableStateOf("") }
    var other by remember { mutableStateOf(form.models.isEmpty() || (form.draft.model.isNotBlank() && !listed)) }
    var typed by remember { mutableStateOf(if (listed) "" else form.draft.model) }
    val shown = remember(form.models, query) { form.models.matching(query) }
    AdaptiveDialog(
        stringResource(SettingsRes.string.ai_provider_model),
        onDismiss,
        confirmButton = { if (other) TextButton({ onPick(ProviderModel(typed.trim())) }, enabled = typed.isNotBlank()) { Text(stringResource(SettingsRes.string.ai_provider_model_use)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "ai-provider-models",
        header = { if (form.models.isNotEmpty()) ModelSearch(query, form.models.size) { query = it } },
    ) {
        LazyColumn(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(shown, key = { _, model -> "model ${model.id}" }) { index, model ->
                ModelRow(model.name, model.id.takeIf { it != model.name }, !other && model.id == form.draft.model, index, shown.size + 1) { onPick(model) }
            }
            item("other") {
                ModelRow(stringResource(SettingsRes.string.ai_provider_model_other), stringResource(SettingsRes.string.ai_provider_model_other_hint), other, shown.size, shown.size + 1) { other = true }
            }
            if (other) {
                item("typed") {
                    OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth().padding(top = Spacing.sm).testTag("ai-provider-model-name"), label = { Text(stringResource(SettingsRes.string.ai_provider_model_other_name)) }, singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done))
                }
            }
            item("note") {
                val note = when {
                    form.models.isEmpty() -> SettingsRes.string.ai_provider_model_test_first
                    shown.isEmpty() -> SettingsRes.string.ai_provider_model_none
                    else -> SettingsRes.string.ai_provider_model_from
                }
                Text(stringResource(note), Modifier.padding(top = Spacing.md), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The models with every word of [query] in their name or id. */
internal fun List<ProviderModel>.matching(query: String): List<ProviderModel> {
    val words = query.split(' ').filter { it.isNotBlank() }
    return filter { model -> words.all { model.name.contains(it, ignoreCase = true) || model.id.contains(it, ignoreCase = true) } }
}

@Composable
private fun ModelSearch(query: String, models: Int, onQuery: (String) -> Unit) = VoiceTextField(
    query,
    onQuery,
    Modifier.fillMaxWidth().padding(bottom = Spacing.md),
    fieldModifier = Modifier.testTag("ai-provider-model-search"),
    placeholder = { Text(pluralStringResource(SettingsRes.plurals.ai_provider_model_search, models, count(models))) },
    leadingIcon = { Icon(Icons.Default.Search, null) },
    trailingIcon = if (query.isEmpty()) null else ({ IconAction(Icons.Default.Close, stringResource(CoreRes.string.search_clear), { onQuery("") }) }),
    singleLine = true,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModelRow(name: String, id: String?, selected: Boolean, index: Int, count: Int, onPick: () -> Unit) = SegmentedListItem(
    selected,
    onPick,
    segmentShapes(index, count),
    Modifier.fillMaxWidth(),
    leadingContent = { RadioButton(selected, null) },
    supportingContent = id?.let { { Text(it) } },
    verticalAlignment = Alignment.CenterVertically,
    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
) { Text(name, fontWeight = FontWeight.Medium) }
