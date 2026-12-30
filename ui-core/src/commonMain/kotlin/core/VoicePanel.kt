package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceStep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTyping
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_ask_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_ask_text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_ask_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_dictate
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_downloading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_downloading_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_finishing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_list_last
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_list_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_listening
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_megabytes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_metered_do
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_microphone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_mismatch
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_mismatch_do
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_no_microphone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_not_allowed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_not_allowed_text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_not_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_open_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_recognition
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_speak_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_stop
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_stopped
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_storage
import org.jetbrains.compose.resources.stringResource

/** The widest the panel gets over a page, from the approved frames. */
private val PanelMax = 420.dp
private val BarHeight = 56.dp

/** The microphone of [field], a stop while it listens; nothing while voice typing is off. [onPress] is what else its press does. */
@Composable
fun VoiceButton(field: SpokenField, modifier: Modifier = Modifier, onPress: () -> Unit = {}) {
    val voice = LocalVoiceTyping.current ?: return
    val step = rememberVoiceStep(voice, field)
    val language = Locale.current.toLanguageTag()
    if (step is VoiceStep.Opening || step is VoiceStep.Listening) {
        StopButton(enabled = (step as? VoiceStep.Listening)?.finishing != true, voice::stop, modifier)
    } else {
        IconAction(
            Icons.Default.Mic,
            stringResource(CoreRes.string.voice_dictate),
            {
                field.press(voice, language)
                onPress()
            },
            modifier.testTag("voice-mic"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StopButton(enabled: Boolean, onStop: () -> Unit, modifier: Modifier) {
    val label = stringResource(CoreRes.string.voice_stop)
    Tip(label, TooltipAnchorPosition.Below) { FilledIconButton(onStop, IconButtonDefaults.shapes(), modifier.testTag("voice-stop"), enabled) { Icon(Icons.Default.Stop, label) } }
}

/** What voice typing says of the search bar of the page, over the page; [modifier] places it. */
@Composable
fun FloatingVoicePanel(modifier: Modifier = Modifier) {
    val voice = LocalVoiceTyping.current ?: return
    val session by voice.session.collectAsStateWithLifecycle()
    val field = (session?.input as? SpokenField)?.takeIf { it.floats } ?: return
    VoicePanel(field, modifier.imePadding().padding(horizontal = Spacing.gutter).padding(bottom = Spacing.lg).widthIn(max = PanelMax))
}

/** What voice typing says of [field]: that it listens and in which language, the download it needs, or what went wrong. */
@Composable
fun VoicePanel(field: SpokenField, modifier: Modifier = Modifier) {
    val voice = LocalVoiceTyping.current ?: return
    when (val step = rememberVoiceStep(voice, field)) {
        null, VoiceStep.Opening -> Unit

        is VoiceStep.Listening -> ListeningBar(voice, step, modifier)

        is VoiceStep.Confirm -> DownloadQuestion(voice, step)

        VoiceStep.NotAllowed -> NotAllowedDialog(voice)

        is VoiceStep.Downloading -> VoiceCard(
            stringResource(CoreRes.string.voice_downloading, megabytes(step.doneBytes), megabytes(step.totalBytes)),
            stringResource(CoreRes.string.voice_downloading_cancel),
            voice::close,
            modifier,
            progress = if (step.totalBytes > 0) step.doneBytes.toFloat() / step.totalBytes else 0f,
        )

        is VoiceStep.DownloadFailed -> VoiceCard(downloadProblem(step.problem), stringResource(CoreRes.string.common_close), voice::close, modifier) {
            TextButton(voice::download) { Text(downloadAgain(step.problem)) }
        }

        is VoiceStep.Failed -> VoiceCard(
            when (step.failure) {
                VoiceFailure.NO_MICROPHONE -> stringResource(CoreRes.string.voice_no_microphone)
                VoiceFailure.MICROPHONE -> stringResource(CoreRes.string.voice_microphone)
                VoiceFailure.RECOGNITION -> stringResource(CoreRes.string.voice_recognition)
            },
            stringResource(CoreRes.string.common_close),
            voice::close,
            modifier,
        )
    }
}

/** What went wrong with a download of voice typing. */
@Composable
fun downloadProblem(problem: ModelProblem): String = when (problem) {
    ModelProblem.METERED -> stringResource(CoreRes.string.voice_metered)
    ModelProblem.STOPPED -> stringResource(CoreRes.string.voice_stopped)
    ModelProblem.MISMATCH -> stringResource(CoreRes.string.voice_mismatch)
    ModelProblem.STORAGE -> stringResource(CoreRes.string.voice_storage)
}

/** The button that starts a download again after [problem]. */
@Composable
fun downloadAgain(problem: ModelProblem): String = when (problem) {
    ModelProblem.METERED -> stringResource(CoreRes.string.voice_metered_do)
    ModelProblem.MISMATCH -> stringResource(CoreRes.string.voice_mismatch_do)
    ModelProblem.STOPPED, ModelProblem.STORAGE -> stringResource(CoreRes.string.error_try_again)
}

@Composable
private fun ListeningBar(voice: VoiceTyping, step: VoiceStep.Listening, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(modifier.testTag("voice-listening").fillMaxWidth(), shape = RoundedCornerShape(BarHeight / 2), color = MaterialTheme.colorScheme.primaryContainer, contentColor = ink) {
        Row(Modifier.heightIn(min = BarHeight).padding(start = 20.dp, top = Spacing.xs, end = Spacing.lg, bottom = Spacing.xs), Arrangement.spacedBy(Spacing.lg), Alignment.CenterVertically) {
            LevelBars(voice, ink)
            // why: a narrow field or a large font puts the language under the word instead of cutting it short
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (step.finishing) CoreRes.string.voice_finishing else CoreRes.string.voice_listening),
                    Modifier.padding(end = Spacing.sm).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge,
                )
                SpeakIn(voice, step, ink)
            }
        }
    }
}

/** How tall each bar is at the loudest. */
private val LEVELS = listOf(10.dp, 20.dp, 28.dp, 16.dp, 8.dp)
private val LevelWidth = 4.dp

/** How loud it is; only to see, since a screen reader is told that it listens. */
@Composable
private fun LevelBars(voice: VoiceTyping, ink: Color) {
    val level by voice.level.collectAsStateWithLifecycle()
    val shown by animateFloatAsState(level, if (reduceMotion()) snap() else MaterialTheme.motionScheme.fastSpatialSpec())
    Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
        LEVELS.forEach { tallest -> Box(Modifier.size(LevelWidth, levelHeight(tallest, shown)).background(ink, CircleShape)) }
    }
}

private fun levelHeight(tallest: Dp, level: Float): Dp = LevelWidth + (tallest - LevelWidth) * level.coerceIn(0f, 1f)

/** The language it listens in, which opens the ones that are here to choose from. */
@Composable
private fun SpeakIn(voice: VoiceTyping, step: VoiceStep.Listening, ink: Color) {
    var open by remember { mutableStateOf(false) }
    val language = voice.language(step.language) ?: step.language
    AssistChip(
        { open = true },
        { Text(ownName(language), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        Modifier.testTag("voice-language").widthIn(max = 180.dp),
        enabled = !step.finishing,
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(AssistChipDefaults.IconSize)) },
        colors = AssistChipDefaults.assistChipColors(labelColor = ink, trailingIconContentColor = ink),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = ink),
    )
    if (open) {
        SpeakInDialog(voice, language, { open = false }) {
            open = false
            if (it != language) voice.speakIn(it)
        }
    }
}

private fun ownName(language: String): String = nativeLanguageName(language) ?: languageName(language)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpeakInDialog(voice: VoiceTyping, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val installed by voice.installed.collectAsStateWithLifecycle(emptyList())
    val languages = installed.flatMap { it.model.languages }.distinct().sortedWith(compareBy({ it != selected }, { ownName(it).lowercase() }))
    AdaptiveDialog(
        stringResource(CoreRes.string.voice_speak_in),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "voice-speak-in",
    ) {
        val scheme = MaterialTheme.colorScheme
        LazyColumn(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            itemsIndexed(languages, key = { _, it -> it }) { index, language ->
                SegmentedListItem(
                    selected = language == selected,
                    onClick = { onPick(language) },
                    shapes = segmentShapes(index, languages.size),
                    modifier = Modifier.testTag("voice-in-$language").fillMaxWidth(),
                    leadingContent = { RadioButton(language == selected, null) },
                    verticalAlignment = Alignment.CenterVertically,
                    colors = ListItemDefaults.segmentedColors(containerColor = scheme.surfaceContainer, selectedContainerColor = scheme.secondaryContainer, selectedContentColor = scheme.onSecondaryContainer),
                ) { Text(ownName(language)) }
            }
        }
    }
}

/** A [message] over the page with a way to close it, how far a download is ([progress]) and an [action]. */
@Composable
private fun VoiceCard(message: String, closeLabel: String, onClose: () -> Unit, modifier: Modifier, progress: Float? = null, action: @Composable () -> Unit = {}) = Surface(
    modifier.testTag("voice-card").fillMaxWidth(),
    shape = MaterialTheme.shapes.largeIncreased,
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor = MaterialTheme.colorScheme.onSurface,
) {
    Column(Modifier.padding(start = 20.dp, end = Spacing.sm, bottom = if (progress == null) 0.dp else Spacing.lg)) {
        Row(Modifier.heightIn(min = BarHeight), verticalAlignment = Alignment.CenterVertically) {
            // why: the numbers of a download change all the time, which a screen reader would read out each time
            val spoken = if (progress == null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
            // why: with a large font the message and the action do not fit side by side, and words would be split
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(message, Modifier.padding(vertical = Spacing.sm).then(spoken), style = MaterialTheme.typography.titleSmall)
                action()
            }
            IconAction(Icons.Default.Close, closeLabel, onClose, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // why: the numbers above say the same to a screen reader
        if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(end = Spacing.md).clearAndSetSemantics {})
    }
}

@Composable
private fun DownloadQuestion(voice: VoiceTyping, step: VoiceStep.Confirm) = VoiceDownloadDialog(step.languages.model, step.languages.bytes, step.metered, voice::close, voice::download)

/** Asks to download [model], [bytes] large; [onDownload] is the yes and every other way out is [onDismiss]. */
@Composable
fun VoiceDownloadDialog(model: VoiceModel, bytes: Long, metered: Boolean, onDismiss: () -> Unit, onDownload: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("voice-ask"),
    icon = { Icon(Icons.Default.Mic, null) },
    title = { Text(stringResource(CoreRes.string.voice_ask_title)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(stringResource(CoreRes.string.voice_ask_text, voiceSize(bytes), sentenceList(voiceLanguages(model).map(::languageNameInText))))
            if (metered) Text(stringResource(CoreRes.string.voice_ask_metered))
        }
    },
    confirmButton = { TextButton(onDownload, Modifier.testTag("voice-ask-download")) { Text(stringResource(if (metered) CoreRes.string.voice_metered_do else CoreRes.string.dlmenu_download)) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
)

@Composable
private fun NotAllowedDialog(voice: VoiceTyping) = AlertDialog(
    onDismissRequest = voice::close,
    modifier = Modifier.testTag("voice-not-allowed"),
    icon = { Icon(Icons.Default.Mic, null) },
    title = { Text(stringResource(CoreRes.string.voice_not_allowed)) },
    text = { Text(stringResource(CoreRes.string.voice_not_allowed_text)) },
    confirmButton = { TextButton(voice::openSettings) { Text(stringResource(CoreRes.string.voice_open_settings)) } },
    dismissButton = { TextButton(voice::close) { Text(stringResource(CoreRes.string.voice_not_now)) } },
)

/** The languages of [model], the app's own first. */
private fun voiceLanguages(model: VoiceModel): List<String> {
    val own = Locale.current.language
    return model.languages.sortedBy { it != own }
}

/** The names of [model]'s languages, one after the other. */
@Composable
fun voiceTitle(model: VoiceModel): String = plainList(voiceLanguages(model).map(::languageName))

/** [voiceTitle] as a sentence, "and" before the last. */
@Composable
fun voiceSentence(model: VoiceModel): String = sentenceList(voiceLanguages(model).map(::languageNameInText)).replaceFirstChar { it.uppercase() }

@Composable
private fun plainList(names: List<String>): String = names.drop(1).fold(names.first()) { list, name -> stringResource(CoreRes.string.voice_list_more, list, name) }

/** [names] as a sentence lists them, "and" before the last. */
@Composable
private fun sentenceList(names: List<String>): String = if (names.size == 1) names.single() else stringResource(CoreRes.string.voice_list_last, plainList(names.dropLast(1)), names.last())

/** [bytes] as the start of "18 of 34 MB". */
fun megabytes(bytes: Long): String = localized("%.0f", bytes / BYTES_IN_MB)

private const val BYTES_IN_MB = 1e6

/** [bytes] as "34 MB". */
@Composable
fun voiceSize(bytes: Long): String = stringResource(CoreRes.string.voice_megabytes, megabytes(bytes))
