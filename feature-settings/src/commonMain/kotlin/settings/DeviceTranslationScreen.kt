package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_about
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_about_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_add_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_again
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_anyway
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_arrived
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_cancel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_check
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_download
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_downloading
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_from
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_from_other
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_import
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_import_hint
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_importing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_into
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_metered
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_metered_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_mismatch
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_mismatch_picked
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_mismatch_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_missing
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_more
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_none
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_none_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_remove
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_remove_ask
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_remove_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_stopped
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_storage
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_storage_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unread
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unread_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unused
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unused_ask
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unused_do
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_device_unused_text
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ai_provider_retry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguagesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DownloadLanguageDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FIRST_DEVICE_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MoreDeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageNameInText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.modelSize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_to_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import okio.Buffer
import okio.Source
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the person is asked on the page. */
private sealed interface DeviceDialog {
    data object More : DeviceDialog

    data object RemoveUnused : DeviceDialog

    class Download(val language: DeviceLanguage) : DeviceDialog

    class Remove(val language: DeviceLanguage) : DeviceDialog
}

/** Settings › Artificial intelligence › This device: what it can translate from, with the download of each language and the files a person brings (docs/ui.md). */
@Composable
internal fun DeviceTranslationScreen(vm: DeviceTranslationViewModel, back: () -> Unit) = SubPage(stringResource(CoreRes.string.ai_device), back) {
    val loaded by vm.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<DeviceDialog?>(null) }
    loaded?.let { state ->
        val now = state.languages
        val failed = now.languages.firstOrNull { it.download is ModelDownload.Failed }
        Box(Modifier.padding(horizontal = GroupInset)) { DeviceNotice(state, failed) { vm.download(it.code, overMetered = (it.download as? ModelDownload.Failed)?.problem == ModelProblem.METERED) } }
        SectionHeader(stringResource(SettingsRes.string.ai_device_into, languageNameInText(now.target)), GroupInset)
        SettingsGroup {
            DeviceLanguageRows(now, vm::cancel) { dialog = it }
            if (failed != null || state.picked.problem != null) ImportRow(state.picked.running, vm::import)
            if (now.unusedBytes > 0) {
                SettingRow(stringResource(SettingsRes.string.ai_device_unused), modelSize(now.unusedBytes)) {
                    IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.ai_device_unused_do), { dialog = DeviceDialog.RemoveUnused })
                }
            }
        }
        dialog?.let { DeviceDialogs(it, now, vm) { next -> dialog = next } }
    }
}

/** What went wrong last, else what to expect of the translations. */
@Composable
private fun DeviceNotice(state: DeviceTranslationState, failed: DeviceLanguage?, onRetry: (DeviceLanguage) -> Unit) {
    val picked = state.picked.problem
    val problem = (failed?.download as? ModelDownload.Failed)?.problem
    when {
        picked != null -> PickedNotice(picked)

        failed != null && problem != null -> FailedDownload(problem, state.arrived[failed.code], { onRetry(failed) })

        state.languages.languages.isEmpty() -> ProviderNotice(
            Icons.Default.Warning,
            stringResource(SettingsRes.string.ai_device_none, languageNameInText(state.languages.target)),
            stringResource(SettingsRes.string.ai_device_none_text),
        )

        else -> ProviderNotice(Icons.Outlined.PhoneAndroid, stringResource(SettingsRes.string.ai_device_about), stringResource(SettingsRes.string.ai_device_about_text))
    }
}

@Composable
private fun PickedNotice(problem: ModelProblem) = when (problem) {
    ModelProblem.MISMATCH -> ProviderNotice(Icons.Default.Warning, stringResource(SettingsRes.string.ai_device_mismatch), stringResource(SettingsRes.string.ai_device_mismatch_picked), NoticeTone.ERROR)
    ModelProblem.STORAGE -> ProviderNotice(Icons.Default.Warning, stringResource(SettingsRes.string.ai_device_storage), stringResource(SettingsRes.string.ai_device_storage_text), NoticeTone.ERROR)
    ModelProblem.STOPPED, ModelProblem.METERED -> ProviderNotice(Icons.Default.Warning, stringResource(SettingsRes.string.ai_device_unread), stringResource(SettingsRes.string.ai_device_unread_text), NoticeTone.ERROR)
}

@Composable
private fun FailedDownload(problem: ModelProblem, arrived: ModelDownload.Running?, onRetry: () -> Unit) {
    val (title, action) = when (problem) {
        ModelProblem.METERED -> SettingsRes.string.ai_device_metered to SettingsRes.string.ai_device_anyway
        ModelProblem.STOPPED -> SettingsRes.string.ai_device_stopped to SettingsRes.string.ai_provider_retry
        ModelProblem.MISMATCH -> SettingsRes.string.ai_device_mismatch to SettingsRes.string.ai_device_again
        ModelProblem.STORAGE -> SettingsRes.string.ai_device_storage to SettingsRes.string.ai_provider_retry
    }
    val text = when (problem) {
        ModelProblem.METERED -> stringResource(SettingsRes.string.ai_device_metered_text)
        ModelProblem.STOPPED -> listOfNotNull(arrived?.let { stringResource(SettingsRes.string.ai_device_arrived, megabytes(it.doneBytes), modelSize(it.totalBytes)) }, stringResource(SettingsRes.string.ai_device_check)).joinToString(" ")
        ModelProblem.MISMATCH -> stringResource(SettingsRes.string.ai_device_mismatch_text)
        ModelProblem.STORAGE -> stringResource(SettingsRes.string.ai_device_storage_text)
    }
    ProviderNotice(Icons.Default.Warning, stringResource(title), text, NoticeTone.ERROR) { NoticeAction(stringResource(action), onClick = onRetry) }
}

/** The languages that are here and those on their way, then the way to more; while there is none, the one most people start with. */
@Composable
private fun DeviceLanguageRows(state: DeviceLanguagesState, onCancel: (String) -> Unit, onAsk: (DeviceDialog) -> Unit) {
    val ready = state.languages.filter { it.ready }.sortedBy { languageName(it.code) }
    val asked = state.languages.filter { !it.ready && it.download != null }.sortedBy { languageName(it.code) }
    val rest = state.languages.filter { !it.ready && it.download == null }
    ready.forEachIndexed { i, language ->
        key(language.code) {
            // why: the files every language uses are counted once, on the first, so the rows add up to what the device gives
            FromRow(language, modelSize(language.bytes + if (i == 0) state.sharedBytes else 0)) {
                IconAction(Icons.Default.Delete, stringResource(SettingsRes.string.ai_device_remove, languageNameInText(language.code)), { onAsk(DeviceDialog.Remove(language)) })
            }
        }
    }
    asked.forEach { language ->
        key(language.code) {
            when (val download = language.download) {
                is ModelDownload.Running -> DownloadingRow(language, download) { onCancel(language.code) }
                else -> FromRow(language, stringResource(SettingsRes.string.ai_device_missing), { onAsk(DeviceDialog.Download(language)) }) { Icon(Icons.Default.Download, stringResource(SettingsRes.string.ai_device_download)) }
            }
        }
    }
    val more = { onAsk(DeviceDialog.More) }
    val smallest = rest.minOfOrNull { it.ownBytes } ?: return
    if (ready.isNotEmpty()) {
        SettingRow(stringResource(SettingsRes.string.ai_device_add), stringResource(SettingsRes.string.ai_device_add_hint, modelSize(smallest)), Modifier.testTag("ai-device-add"), more) { Icon(Icons.Default.Add, null) }
        return
    }
    val first = rest.firstOrNull { it.code == FIRST_DEVICE_LANGUAGE }.takeIf { asked.isEmpty() }
    first?.let { language ->
        FromRow(language, stringResource(CoreRes.string.ai_device_to_download, modelSize(language.missingBytes)), { onAsk(DeviceDialog.Download(language)) }) { Icon(Icons.Default.Download, stringResource(SettingsRes.string.ai_device_download)) }
    }
    if (asked.none { it.download is ModelDownload.Running }) NavRow(stringResource(SettingsRes.string.ai_device_from_other), examples(rest - listOfNotNull(first).toSet()), more)
}

/** The languages that most of what sources have is in, after English. */
private val EXAMPLES = listOf("ja", "es", "ko", "zh", "fr", "de")

/** Two of the [EXAMPLES] among [languages], and how many more there are. */
@Composable
private fun examples(languages: List<DeviceLanguage>): String? {
    val codes = languages.map { it.code }
    val known = EXAMPLES.filter { it in codes }.take(2)
    if (known.size < 2) return null
    return pluralStringResource(SettingsRes.plurals.ai_device_more, codes.size - 2, languageName(known[0]), languageNameInText(known[1]), codes.size - 2)
}

@Composable
private fun FromRow(language: DeviceLanguage, detail: String, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit) = SettingRow(stringResource(SettingsRes.string.ai_device_from, languageNameInText(language.code)), detail, Modifier.testTag("ai-device-${language.code}"), onClick, trailing = trailing)

@Composable
private fun DownloadingRow(language: DeviceLanguage, download: ModelDownload.Running, onCancel: () -> Unit) {
    val name = languageNameInText(language.code)
    SettingRow(
        stringResource(SettingsRes.string.ai_device_from, name),
        stringResource(SettingsRes.string.ai_device_downloading, megabytes(download.doneBytes), modelSize(download.totalBytes)),
        Modifier.testTag("ai-device-${language.code}"),
        // why: the numbers over it say the same to a screen reader
        supporting = { LinearProgressIndicator({ download.doneBytes.toFloat() / download.totalBytes.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = Spacing.sm).clearAndSetSemantics {}) },
    ) { IconAction(Icons.Default.Close, stringResource(SettingsRes.string.ai_device_cancel, name), onCancel) }
}

@Composable
private fun ImportRow(running: Boolean, onPick: (List<suspend () -> Source?>) -> Unit) {
    val picker = rememberFilePickerLauncher(type = FileKitType.File(), mode = FileKitMode.Multiple()) { files -> onPick(files.orEmpty().map { file -> { file.open() } }) }
    SettingRow(
        stringResource(SettingsRes.string.ai_device_import),
        stringResource(if (running) SettingsRes.string.ai_device_importing else SettingsRes.string.ai_device_import_hint),
        Modifier.testTag("ai-device-import"),
        { picker.launch() },
        enabled = !running,
    ) { OpensIcon() }
}

/** [bytes] as the start of "18 of 45 MB". */
private fun megabytes(bytes: Long): String = localized("%.0f", bytes / 1e6)

/** The bytes of a picked file; null for one too large to be of the models, which must not be read whole. */
private suspend fun PlatformFile.open(): Source? = if (size() > LARGEST_FILE) null else Buffer().write(readBytes())

private const val LARGEST_FILE = 100_000_000L

@Composable
private fun DeviceDialogs(dialog: DeviceDialog, state: DeviceLanguagesState, vm: DeviceTranslationViewModel, show: (DeviceDialog?) -> Unit) {
    val close = { show(null) }
    when (dialog) {
        DeviceDialog.More -> MoreDeviceLanguages(state, stringResource(SettingsRes.string.ai_device_add), close) { show(DeviceDialog.Download(it)) }

        is DeviceDialog.Download -> DownloadLanguageDialog(state, dialog.language, close) { vm.download(dialog.language.code, overMetered = state.metered) }

        is DeviceDialog.Remove -> {
            // why: the last language takes the files that all of them share with it
            val last = state.languages.count { it.ready } == 1
            ConfirmDialog(
                stringResource(SettingsRes.string.ai_device_remove_ask, languageNameInText(dialog.language.code)),
                stringResource(CoreRes.string.common_delete),
                { vm.remove(dialog.language.code) },
                close,
                stringResource(SettingsRes.string.ai_device_remove_text, modelSize(dialog.language.bytes + if (last) state.sharedBytes else 0)),
                destructive = true,
            )
        }

        DeviceDialog.RemoveUnused -> ConfirmDialog(
            stringResource(SettingsRes.string.ai_device_unused_ask),
            stringResource(CoreRes.string.common_delete),
            vm::removeUnused,
            close,
            stringResource(SettingsRes.string.ai_device_unused_text, modelSize(state.unusedBytes)),
            destructive = true,
        )
    }
}
