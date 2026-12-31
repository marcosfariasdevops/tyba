package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_add_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_app_language
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_cancel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_gap_detector
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_gap_language
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_gap_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_mismatch
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_mismatch_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_storage_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_unread
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_import_unread_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_importing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_languages
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_progress
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_remove_ask
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_remove_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.voice_start_in
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceDownloadDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.downloadAgain
import io.gitlab.marcosfariasdev.tyba.sharedui.core.downloadProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.megabytes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentShapes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.voiceSize
import io.gitlab.marcosfariasdev.tyba.sharedui.core.voiceTitle
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_storage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_typing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_typing_hint
import okio.Buffer
import okio.Source
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the person is asked on the page. */
private sealed interface VoiceDialog {
    data object Add : VoiceDialog

    class Metered(val languages: VoiceLanguages) : VoiceDialog

    class Remove(val languages: VoiceLanguages) : VoiceDialog
}

/** What the rows and dialogs of the page do. */
private class VoiceEvents(val download: (VoiceModel, overMetered: Boolean) -> Unit, val cancel: (VoiceModel) -> Unit, val remove: (VoiceModel) -> Unit, val import: (List<suspend () -> Source?>) -> Unit)

/** Settings › Artificial intelligence › Voice typing (docs/voice-typing.md): its switch, and while it is on its languages, the one it starts in and the files a person brings. */
@Composable
internal fun VoiceTypingScreen(vm: VoiceTypingViewModel, prefs: PrefStore, back: () -> Unit) = SubPage(stringResource(CoreRes.string.voice_typing), back) {
    val on = rememberPref(prefs, VoiceTypingPref)
    VoiceSwitch(on)
    val loaded by vm.state.collectAsStateWithLifecycle()
    val metered by vm.metered.collectAsStateWithLifecycle()
    val state = loaded
    val events = remember(vm) { VoiceEvents(vm::download, vm::cancel, vm::remove, vm::import) }
    if (on.value && state != null) VoiceSettings(state, vm.detector, metered, prefs, events)
}

@Composable
private fun VoiceSwitch(on: PrefState<Boolean>) = Surface(
    modifier = Modifier.padding(horizontal = GroupInset),
    shape = MaterialTheme.shapes.extraLarge,
    color = if (on.value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    SwitchRow(stringResource(CoreRes.string.voice_typing), stringResource(CoreRes.string.voice_typing_hint), on.value, onChange = on::set)
}

@Composable
private fun VoiceSettings(state: VoiceTypingState, detector: String, metered: Boolean, prefs: PrefStore, events: VoiceEvents) {
    var dialog by remember { mutableStateOf<VoiceDialog?>(null) }
    ImportNotice(state.picked, detector)
    SectionHeader(stringResource(SettingsRes.string.voice_languages), inset = GroupInset)
    SettingsGroup {
        state.here.forEach { languages -> key(languages.model.name) { HereRow(languages) { dialog = VoiceDialog.Remove(languages) } } }
        val (asked, rest) = state.missing.partition { it.model in state.downloads }
        asked.forEach { languages -> key(languages.model.name) { AskedRow(languages.model, state.downloads.getValue(languages.model), events) } }
        if (rest.isNotEmpty()) {
            SettingRow(stringResource(SettingsRes.string.voice_add), addHint(rest), Modifier.testTag("voice-add"), { dialog = VoiceDialog.Add }) { Icon(Icons.Default.Add, null) }
        }
    }
    SettingsGroup {
        StartIn(prefs, state.here)
        ImportRow(state.picked.running, events.import)
    }
    dialog?.let { VoiceDialogs(it, state, metered, events) { next -> dialog = next } }
}

/** How many languages can still be added and how large their downloads are. */
@Composable
private fun addHint(missing: List<VoiceLanguages>): String {
    val count = missing.flatMap { it.model.languages }.distinct().size
    return pluralStringResource(SettingsRes.plurals.voice_add_hint, count, count, megabytes(missing.minOf { it.bytes }), megabytes(missing.maxOf { it.bytes }))
}

@Composable
private fun HereRow(languages: VoiceLanguages, onRemove: () -> Unit) {
    val name = voiceTitle(languages.model)
    ModelRow(languages.model, voiceSize(languages.bytes)) { IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.voice_remove, name), onRemove) }
}

@Composable
private fun AskedRow(model: VoiceModel, download: ModelDownload, events: VoiceEvents) {
    val cancel: @Composable RowScope.() -> Unit = { IconAction(Icons.Default.Close, stringResource(SettingsRes.string.voice_cancel, voiceTitle(model)), { events.cancel(model) }) }
    when (download) {
        is ModelDownload.Running -> ModelRow(
            model,
            stringResource(SettingsRes.string.voice_progress, megabytes(download.doneBytes), megabytes(download.totalBytes)),
            // why: the numbers over it say the same to a screen reader
            supporting = { LinearProgressIndicator({ download.doneBytes.toFloat() / download.totalBytes.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = Spacing.sm).clearAndSetSemantics {}) },
            trailing = cancel,
        )

        is ModelDownload.Failed -> ModelRow(model, downloadProblem(download.problem), supporting = {
            TextButton({ events.download(model, download.problem == ModelProblem.METERED) }) { Text(downloadAgain(download.problem)) }
        }, trailing = cancel)
    }
}

@Composable
private fun ModelRow(model: VoiceModel, detail: String, supporting: (@Composable () -> Unit)? = null, trailing: @Composable RowScope.() -> Unit) = SettingRow(voiceTitle(model), detail, Modifier.testTag("voice-${model.name}"), supporting = supporting, trailing = trailing)

@Composable
private fun StartIn(prefs: PrefStore, here: List<VoiceLanguages>) {
    val language = rememberPref(prefs, VoiceLanguagePref)
    val codes = here.flatMap { it.model.languages }.distinct().sortedBy { languageName(it).lowercase() }
    val options = listOf<Pair<String?, String>>(null to stringResource(SettingsRes.string.voice_app_language)) + codes.map { it to languageName(it) }
    ChoiceRow(stringResource(SettingsRes.string.voice_start_in), null, options, language.value?.takeIf { it in codes }, onPick = language::set)
}

@Composable
private fun ImportRow(running: Boolean, onPick: (List<suspend () -> Source?>) -> Unit) {
    val picker = rememberFilePickerLauncher(type = FileKitType.File(), mode = FileKitMode.Multiple()) { files -> onPick(files.orEmpty().map { file -> { file.open() } }) }
    SettingRow(
        stringResource(SettingsRes.string.voice_import),
        stringResource(if (running) SettingsRes.string.voice_importing else SettingsRes.string.voice_import_hint),
        Modifier.testTag("voice-import"),
        { picker.launch() },
        enabled = !running,
    ) { OpensIcon() }
}

/** The bytes of a picked file; null for one too large to be of the models, which must not be read whole. */
private suspend fun PlatformFile.open(): Source? = if (size() > LARGEST_FILE) null else Buffer().write(readBytes())

private const val LARGEST_FILE = 100_000_000L

/** What was wrong with the files the person picked, or what they still lack. */
@Composable
private fun ImportNotice(picked: VoiceImport, detector: String) {
    val (title, text) = when (picked.problem) {
        ModelProblem.MISMATCH -> stringResource(SettingsRes.string.voice_import_mismatch) to stringResource(SettingsRes.string.voice_import_mismatch_text)

        ModelProblem.STORAGE -> stringResource(CoreRes.string.voice_storage) to stringResource(SettingsRes.string.voice_import_storage_text)

        ModelProblem.STOPPED, ModelProblem.METERED -> stringResource(SettingsRes.string.voice_import_unread) to stringResource(SettingsRes.string.voice_import_unread_text)

        null -> {
            val text = when (picked.gap ?: return) {
                VoiceGap.DETECTOR -> stringResource(SettingsRes.string.voice_gap_detector, detector)
                VoiceGap.LANGUAGE -> stringResource(SettingsRes.string.voice_gap_language, detector)
            }
            stringResource(SettingsRes.string.voice_gap_title) to text
        }
    }
    val wrong = picked.problem != null
    Box(Modifier.padding(start = GroupInset, end = GroupInset, top = Spacing.md)) { ProviderNotice(if (wrong) Icons.Default.Warning else Icons.Default.Mic, title, text, if (wrong) NoticeTone.ERROR else NoticeTone.PLAIN) }
}

@Composable
private fun VoiceDialogs(dialog: VoiceDialog, state: VoiceTypingState, metered: Boolean, events: VoiceEvents, show: (VoiceDialog?) -> Unit) {
    val close = { show(null) }
    when (dialog) {
        VoiceDialog.Add -> AddLanguages(state.missing.filter { it.model !in state.downloads }, close) { languages ->
            if (metered) {
                show(VoiceDialog.Metered(languages))
            } else {
                close()
                events.download(languages.model, false)
            }
        }

        is VoiceDialog.Metered -> VoiceDownloadDialog(dialog.languages.model, dialog.languages.bytes, metered = true, close) {
            close()
            events.download(dialog.languages.model, true)
        }

        is VoiceDialog.Remove -> ConfirmDialog(
            stringResource(SettingsRes.string.voice_remove_ask, voiceTitle(dialog.languages.model)),
            stringResource(CoreRes.string.common_delete),
            { events.remove(dialog.languages.model) },
            close,
            stringResource(SettingsRes.string.voice_remove_text, voiceSize(dialog.languages.bytes)),
            destructive = true,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddLanguages(missing: List<VoiceLanguages>, onDismiss: () -> Unit, onPick: (VoiceLanguages) -> Unit) = AdaptiveDialog(
    stringResource(SettingsRes.string.voice_add),
    onDismiss,
    confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
    tag = "voice-add-languages",
) {
    val titled = missing.map { it to voiceTitle(it.model) }.sortedBy { it.second.lowercase() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        itemsIndexed(titled, key = { _, it -> it.first.model.name }) { index, (languages, title) ->
            SegmentedListItem(
                onClick = { onPick(languages) },
                shapes = segmentShapes(index, titled.size),
                modifier = Modifier.testTag("voice-add-${languages.model.name}").fillMaxWidth(),
                supportingContent = { Text(voiceSize(languages.bytes)) },
                trailingContent = { Icon(Icons.Default.Download, null) },
                verticalAlignment = Alignment.CenterVertically,
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) { Text(title) }
        }
    }
}
