package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguagesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelDownload
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_download_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_download_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_download_text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_download_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_downloaded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_to_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_which
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_device_which_text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import org.jetbrains.compose.resources.stringResource

/** The language offered first while this device has none; it is what most sources write in. */
const val FIRST_DEVICE_LANGUAGE = "en"

/** The size of the models of on-device translation, which are of a few whole megabytes. */
fun modelSize(bytes: Long): String = localized("%.0f MB", (bytes / 1e6).coerceAtLeast(1.0))

/** The name of the provider [id], stored as [name]: this device has it in the app's language. */
@Composable
fun translatorName(id: String?, name: String): String = if (id == DEVICE_PROVIDER) stringResource(CoreRes.string.ai_device) else name

/** Asks before the files that translate from [language] are fetched, whose size [state] knows, and says it when the connection is metered (docs/ui.md). */
@Composable
fun DownloadLanguageDialog(state: DeviceLanguagesState, language: DeviceLanguage, onDismiss: () -> Unit, onDownload: () -> Unit) {
    val text = listOfNotNull(
        stringResource(CoreRes.string.ai_device_download_text, languageNameInText(language.code), languageNameInText(state.target)),
        // why: once the shared files are here, every language is a download of this size, and this one says it already
        if (language.missingBytes > language.ownBytes) stringResource(CoreRes.string.ai_device_download_more, modelSize(language.ownBytes)) else null,
        if (state.metered) stringResource(CoreRes.string.ai_device_download_metered) else null,
    ).joinToString(" ")
    ConfirmDialog(stringResource(CoreRes.string.ai_device_download_title, modelSize(language.missingBytes)), stringResource(CoreRes.string.dlmenu_download), onDownload, onDismiss, text, icon = Icons.Default.Download)
}

/** The languages of [state] that are not here, in one [LanguagePicker]. */
@Composable
fun MoreDeviceLanguages(state: DeviceLanguagesState, title: String, onDismiss: () -> Unit, onPick: (DeviceLanguage) -> Unit) {
    val missing = remember(state) { state.languages.filter { !it.ready }.associateBy { it.code } }
    LanguagePicker(title, missing.keys.toList(), "", onDismiss) { missing[it]?.let(onPick) }
}

/** What [DeviceNeeds] is at. */
private sealed interface Asking {
    data object Language : Asking

    data object Others : Asking

    class Download(val language: DeviceLanguage) : Asking
}

/** Asks the person what this device lacks to translate [fields], as for one text. */
@Composable
internal fun DeviceNeeds(fields: List<AiField>, languages: DeviceLanguages, onDismiss: () -> Unit, onReady: (from: String?) -> Unit) {
    val stated = fields.firstOrNull { it.state.need == DeviceNeed.FILES }?.state?.language?.takeIf { fields.none { f -> f.state.need == DeviceNeed.LANGUAGE } }
    DeviceNeeds(stated, fields.first().state.target, languages, onDismiss, onReady)
}

/**
 * Asks the person what this device lacks to translate a text to [target], one thing after the other: its language where nothing [stated] it, then the download of that. [onReady]
 * gets the language they named, or null where the source did, once nothing is left to ask; a download that runs is waited for by the text itself.
 */
@Composable
fun DeviceNeeds(stated: String?, target: String, languages: DeviceLanguages, onDismiss: () -> Unit, onReady: (from: String?) -> Unit) {
    val state by remember(languages, target) { languages.state(target) }.collectAsStateWithLifecycle(null)
    var asking by remember { mutableStateOf<Asking?>(null) }
    val goOn by rememberUpdatedState(onReady)
    val now = state ?: return
    val said = stated?.takeIf { it != UNKNOWN_LANGUAGE }
    val named = said?.let { now[it] }

    fun take(language: DeviceLanguage, from: String?) {
        if (language.ready || language.download is ModelDownload.Running) onReady(from) else asking = Asking.Download(language)
    }
    if (asking == null && named != null && (named.ready || named.download is ModelDownload.Running)) {
        SideEffect(Unit) { goOn(null) }
        return
    }
    when (val step = asking ?: if (named == null) Asking.Language else Asking.Download(named)) {
        Asking.Language -> LanguageQuestion(now, onDismiss, { asking = Asking.Others }) { take(it, it.code) }

        Asking.Others -> MoreDeviceLanguages(now, stringResource(CoreRes.string.ai_device_which), onDismiss) { take(it, it.code) }

        is Asking.Download -> DownloadLanguageDialog(now, step.language, onDismiss) {
            languages.download(step.language.code, target, overMetered = now.metered)
            onReady(if (said == null) step.language.code else null)
        }
    }
}

/** The languages this device has, the first of them picked, and the way to the others; a tap goes on at once, as in every picker of one language. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LanguageQuestion(state: DeviceLanguagesState, onDismiss: () -> Unit, onOther: () -> Unit, onPick: (DeviceLanguage) -> Unit) {
    val ready = state.languages.filter { it.ready }.sortedBy { languageName(it.code) }
    val listed = ready.ifEmpty { listOfNotNull(state[FIRST_DEVICE_LANGUAGE]) }
    val others = state.languages - listed.toSet()
    AdaptiveDialog(
        stringResource(CoreRes.string.ai_device_which),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "device-language",
        header = { Text(stringResource(CoreRes.string.ai_device_which_text), Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium) },
    ) {
        val rows = listed.size + if (others.isEmpty()) 0 else 1
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState()), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            listed.forEachIndexed { i, language ->
                val detail = if (language.ready) stringResource(CoreRes.string.ai_device_downloaded) else stringResource(CoreRes.string.ai_device_to_download, modelSize(language.missingBytes))
                OptionTile(languageName(language.code), detail, i == 0 && language.ready, ListItemDefaults.segmentedShapes(i, rows), "device-language-${language.code}") { onPick(language) }
            }
            others.minOfOrNull { it.missingBytes }?.let { bytes ->
                OptionTile(stringResource(CoreRes.string.ai_device_other), stringResource(CoreRes.string.ai_device_to_download, modelSize(bytes)), selected = false, ListItemDefaults.segmentedShapes(rows - 1, rows), "device-language-other", onOther)
            }
        }
    }
}

/** One option of a dialog that asks for one of a few, with what to know of it in [detail]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OptionTile(name: String, detail: String, selected: Boolean, shapes: ListItemShapes, tag: String, onClick: () -> Unit) = SegmentedListItem(
    selected,
    onClick,
    shapes,
    Modifier.fillMaxWidth().testTag(tag),
    leadingContent = { RadioButton(selected, null) },
    supportingContent = { Text(detail) },
    verticalAlignment = Alignment.CenterVertically,
) { Text(name) }
