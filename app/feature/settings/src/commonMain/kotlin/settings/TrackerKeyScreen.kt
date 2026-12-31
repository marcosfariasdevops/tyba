package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_cancel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_about
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_connect
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_copy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_copy_address
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_copy_anilist
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_copy_mal
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_digits
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_failed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_first
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_form
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_form_anilist
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_form_mal
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_hex
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_once
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_open
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_open_anilist
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_open_anilist_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_open_mal
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_open_mal_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_paste
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_paste_here
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_remove_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_remove_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_wrong_digits
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_key_wrong_hex
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.trackers_waiting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TRACKER_REDIRECT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextCopier
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTextPaster
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

/** Settings › Trackers › the person's own Client ID of [service], with how to make one beside it (ADR 0005). */
@Composable
fun TrackerKeyScreen(service: TrackerService, onBack: () -> Unit) {
    // why: Koin keeps a ViewModel under its key until the owner is cleared, and the introduction opens the page of each service under one owner
    val session = rememberSaveable { Random.nextLong() }
    TrackerKeyScreen(service, onBack, koinViewModel(key = "tracker-key-$session", parameters = keyParameters(service)))
}

/** The service the [TrackerKeyViewModel] is made for, as the Koin parameter of its module. */
private fun keyParameters(service: TrackerService): ParametersDefinition = { parametersOf(service) }

@Composable
fun TrackerKeyScreen(service: TrackerService, onBack: () -> Unit, viewModel: TrackerKeyViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    val leave by rememberUpdatedState(onBack)
    SideEffect(state.done) { if (state.done) leave() }
    val text = viewModel.typed ?: state.stored.orEmpty()
    val save = { viewModel.save { browser.openWeb(it) } }
    val name = stringResource(Setting.tracker(service).title)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("tracker-key-page")) {
        val wide = paneSizeClass(maxWidth).atLeastExpanded
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(if (wide) SettingsRes.string.trackers_key_connect else SettingsRes.string.trackers_key_title, name), onBack)
            LoadingBar(state.waiting)
            StepLayout(
                wide,
                actions = { KeyActions(name, state, canSave = text.isNotBlank(), onSave = save, onCancel = viewModel::cancel, onRemove = viewModel::remove) },
                aside = {
                    if (wide) StepHeading(stringResource(SettingsRes.string.trackers_key_first, name), stringResource(SettingsRes.string.trackers_key_once))
                    KeyGuide(service.guide, name) { browser.openWeb(it) }
                },
            ) {
                KeyField(service.guide, state, text, viewModel::edit, save)
                if (state.waiting) StepNote(stringResource(SettingsRes.string.trackers_waiting))
                if (state.failed) StepNote(stringResource(SettingsRes.string.trackers_key_failed), MaterialTheme.colorScheme.error)
                StepNote(stringResource(SettingsRes.string.trackers_key_about))
            }
        }
    }
}

@Composable
private fun KeyActions(name: String, state: TrackerKeyUiState, canSave: Boolean, onSave: () -> Unit, onCancel: () -> Unit, onRemove: () -> Unit) {
    var removing by remember { mutableStateOf(false) }
    if (state.waiting) {
        TextButton(onCancel, Modifier.fillMaxWidth().testTag("tracker-key-cancel")) { Text(stringResource(SettingsRes.string.trackers_cancel)) }
    } else {
        Button(onSave, Modifier.fillMaxWidth().testTag("tracker-key-save"), enabled = canSave) { Text(stringResource(SettingsRes.string.trackers_key_save)) }
        if (state.stored != null) {
            TextButton({ removing = true }, Modifier.fillMaxWidth().testTag("tracker-key-remove")) { Text(stringResource(SettingsRes.string.trackers_key_remove), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (removing) {
        ConfirmDialog(
            stringResource(SettingsRes.string.trackers_key_remove_title, name),
            stringResource(SettingsRes.string.trackers_key_remove),
            onConfirm = onRemove,
            onDismiss = { removing = false },
            text = stringResource(SettingsRes.string.trackers_key_remove_text, name),
            destructive = true,
        )
    }
}

@Composable
private fun KeyField(guide: KeyGuideTexts, state: TrackerKeyUiState, text: String, onEdit: (String) -> Unit, onSave: () -> Unit) {
    val paste = rememberTextPaster { onEdit(it.trim()) }
    OutlinedTextField(
        text,
        onEdit,
        Modifier.fillMaxWidth().testTag("tracker-key-id"),
        enabled = !state.waiting,
        label = { Text("Client ID") },
        placeholder = { Text(stringResource(SettingsRes.string.trackers_key_paste_here)) },
        trailingIcon = { IconAction(Icons.Default.ContentPaste, stringResource(SettingsRes.string.trackers_key_paste), paste, enabled = !state.waiting) },
        supportingText = { Text(stringResource(if (state.wrong) guide.wrong else guide.shape)) },
        isError = state.wrong || state.failed,
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = guide.keyboard, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
    )
}

/** What a service's own site asks for; [addresses] go into its form under the names it gives them there. */
private class KeyGuideTexts(
    val site: String,
    val open: StringResource,
    val openHint: StringResource,
    val form: StringResource,
    val addresses: List<Pair<String, String>>,
    val copy: StringResource,
    val shape: StringResource,
    val wrong: StringResource,
    val keyboard: KeyboardType,
)

private val TrackerService.guide: KeyGuideTexts get() = when (this) {
    TrackerService.ANILIST -> AniListGuide
    TrackerService.MAL -> MalGuide
}

private val AniListGuide = KeyGuideTexts(
    site = "https://anilist.co/settings/developer",
    open = SettingsRes.string.trackers_key_open_anilist,
    openHint = SettingsRes.string.trackers_key_open_anilist_hint,
    form = SettingsRes.string.trackers_key_form_anilist,
    addresses = listOf("Redirect URL" to TRACKER_REDIRECT),
    copy = SettingsRes.string.trackers_key_copy_anilist,
    shape = SettingsRes.string.trackers_key_digits,
    wrong = SettingsRes.string.trackers_key_wrong_digits,
    keyboard = KeyboardType.Number,
)

private val MalGuide = KeyGuideTexts(
    site = "https://myanimelist.net/apiconfig",
    open = SettingsRes.string.trackers_key_open_mal,
    openHint = SettingsRes.string.trackers_key_open_mal_hint,
    form = SettingsRes.string.trackers_key_form_mal,
    addresses = listOf("App Redirect URL" to TRACKER_REDIRECT, "Homepage URL" to "https://marcosfariasdevops.github.io/tyba/"),
    copy = SettingsRes.string.trackers_key_copy_mal,
    shape = SettingsRes.string.trackers_key_hex,
    wrong = SettingsRes.string.trackers_key_wrong_hex,
    keyboard = KeyboardType.Ascii,
)

@Composable
private fun KeyGuide(guide: KeyGuideTexts, name: String, open: (String) -> Unit) {
    val copy = rememberTextCopier()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        NumberedStep(1, stringResource(guide.open), stringResource(guide.openHint))
        NumberedStep(2, stringResource(SettingsRes.string.trackers_key_form), stringResource(guide.form)) {
            guide.addresses.forEach { (label, address) -> AddressRow(label, address) { copy(address) } }
        }
        NumberedStep(3, stringResource(SettingsRes.string.trackers_key_copy), stringResource(guide.copy))
    }
    FilledTonalButton({ open(guide.site) }, Modifier.testTag("tracker-key-site")) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(SettingsRes.string.trackers_key_open, name))
    }
}

@Composable
private fun AddressRow(label: String, address: String, onCopy: () -> Unit) = Surface(Modifier.fillMaxWidth().padding(top = Spacing.sm), MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceContainerHigh) {
    Row(Modifier.padding(start = TileInset, top = Spacing.xs, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(address, style = MaterialTheme.typography.bodyMedium)
        }
        IconAction(Icons.Default.ContentCopy, stringResource(SettingsRes.string.trackers_key_copy_address, label), onCopy)
    }
}
