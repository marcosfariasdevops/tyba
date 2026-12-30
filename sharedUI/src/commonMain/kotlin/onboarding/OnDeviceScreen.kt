package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DownloadLanguageDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceDownloadDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.downloadAgain
import io.gitlab.marcosfariasdev.tyba.sharedui.core.downloadProblem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageNameInText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.megabytes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.modelSize
import io.gitlab.marcosfariasdev.tyba.sharedui.core.voiceSentence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_dictation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_dictation_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_dictation_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_download
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_hint_dictation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_hint_translation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_note_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_note_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_note_running
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_translation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_translation_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_translation_ready
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.onboarding_device_translation_text
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TranslationHubViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.TranslatorRow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The introduction's step for what runs on this device (docs/ui.md): a card for translation and one for dictation, each with the download
 * it needs. Nothing is fetched without a press, and what the device cannot do has no card.
 */
@Composable
internal fun OnDeviceScreen(page: FirstRunPage, modifier: Modifier = Modifier, viewModel: OnDeviceViewModel = koinViewModel(), translators: TranslationHubViewModel = koinViewModel()) {
    val prefs = koinInject<PrefStore>()
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    val hub by translators.state.collectAsStateWithLifecycle()
    val metered by viewModel.metered.collectAsStateWithLifecycle()
    val state = loaded ?: return
    val hint = when {
        state.dictation == null -> Res.string.onboarding_device_hint_translation
        state.translation == null -> Res.string.onboarding_device_hint_dictation
        else -> Res.string.onboarding_device_hint
    }
    StepPage(page, Res.string.onboarding_device_title, hint, modifier) {
        state.translation?.let { offer ->
            TranslationCard(offer, { viewModel.translate(offer, it) }, { viewModel.cancel(offer) }) {
                TranslatorRow(prefs, hub?.providers) { id, automatic, allow -> translators.choose(id, TranslatedField.entries, automatic, allow) }
            }
        }
        state.dictation?.let { offer -> DictationCard(offer, metered, { viewModel.dictate(offer, it) }) { viewModel.cancel(offer) } }
        val note = when {
            state.downloading -> Res.string.onboarding_device_note_running
            state.ready -> Res.string.onboarding_device_note_ready
            else -> Res.string.onboarding_device_note_later
        }
        Text(stringResource(note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Translation; once it is here, [choice] is the way to who translates and when. */
@Composable
private fun TranslationCard(offer: TranslationOffer, onDownload: (overMetered: Boolean) -> Unit, onCancel: () -> Unit, choice: @Composable () -> Unit) {
    val from = offer.from
    val pair = stringResource(Res.string.onboarding_device_translation_pair, languageNameInText(from.code), languageNameInText(offer.languages.target))
    var asking by rememberSaveable { mutableStateOf(false) }
    OnDeviceCard(Icons.Default.Translate, Res.string.onboarding_device_translation, pair, from.ready) {
        if (from.ready) {
            ReadyText(Res.string.onboarding_device_translation_ready)
            choice()
        } else {
            CardText(Res.string.onboarding_device_translation_text)
            DownloadPart(from.missingBytes, from.download, "device-translation", { if (offer.languages.metered && !it) asking = true else onDownload(it) }, onCancel)
        }
    }
    if (asking) DownloadLanguageDialog(offer.languages, from, { asking = false }) { onDownload(true) }
}

@Composable
private fun DictationCard(offer: DictationOffer, metered: Boolean, onDownload: (overMetered: Boolean) -> Unit, onCancel: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    OnDeviceCard(Icons.Default.Mic, Res.string.onboarding_device_dictation, voiceSentence(offer.model), offer.ready) {
        if (offer.ready) {
            ReadyText(Res.string.onboarding_device_dictation_ready)
        } else {
            CardText(Res.string.onboarding_device_dictation_text)
            DownloadPart(offer.missingBytes, offer.download, "device-dictation", { if (metered && !it) asking = true else onDownload(it) }, onCancel)
        }
    }
    if (asking) {
        VoiceDownloadDialog(offer.model, offer.missingBytes, metered = true, { asking = false }) {
            asking = false
            onDownload(true)
        }
    }
}

/** One thing this device can do: what it is and in which languages, a check in place of its [icon] once it is [ready], and [content] under them. */
@Composable
private fun OnDeviceCard(icon: ImageVector, title: StringResource, languages: String, ready: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(if (ready) colors.primary else colors.primaryContainer, CircleShape), Alignment.Center) {
                    Icon(if (ready) Icons.Default.Check else icon, null, tint = if (ready) colors.onPrimary else colors.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(languages, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            content()
        }
    }
}

@Composable
private fun CardText(text: StringResource) = Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ReadyText(text: StringResource) = Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)

/** The button that fetches [bytes], how the [download] goes, or why it ended; [onDownload] is told whether the press also allows a metered connection. */
@Composable
private fun DownloadPart(bytes: Long, download: ModelDownload?, tag: String, onDownload: (overMetered: Boolean) -> Unit, onCancel: () -> Unit) = when (download) {
    null -> FilledTonalButton({ onDownload(false) }, Modifier.testTag("$tag-download"), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(Icons.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
        Text(stringResource(Res.string.onboarding_device_download, modelSize(bytes)), Modifier.padding(start = ButtonDefaults.IconSpacing))
    }

    is ModelDownload.Running -> Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.onboarding_device_progress, megabytes(download.doneBytes), megabytes(download.totalBytes)), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            TextButton(onCancel, Modifier.testTag("$tag-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
        }
        // why: the numbers over it say the same to a screen reader
        LinearProgressIndicator({ download.doneBytes.toFloat() / download.totalBytes.coerceAtLeast(1) }, Modifier.fillMaxWidth().clearAndSetSemantics {})
    }

    is ModelDownload.Failed -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(downloadProblem(download.problem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        FilledTonalButton({ onDownload(download.problem == ModelProblem.METERED) }, Modifier.testTag("$tag-again")) { Text(downloadAgain(download.problem)) }
    }
}
