package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_ask
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_by_hand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_example
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_describe_sent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_no_answer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val LONGEST_SENTENCE = 500

/**
 * The [sentence] that describes a new list (docs/ui.md), and the button that asks the [describer] for its rules, which go to [onRules] when there is one at least. It says what is sent and to
 * whom, and why nothing came of it. To leave it with [onByHand] ends a request that is under way.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ListDescription(describer: ListDescriber, collection: TrackingUiState, sentence: String, onSentence: (String) -> Unit, onByHand: () -> Unit, onRules: (DescribedRules) -> Unit) {
    val scope = rememberCoroutineScope()
    val gate = LocalContentGate.current
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<StringResource?>(null) }

    suspend fun ask() {
        problem = null
        when (val answer = describer.ask(sentence, collection.facts)) {
            is AiAnswer.Failed -> problem = if (answer.reason == TranslationFailure.LIMIT) CoreRes.string.ai_text_limit else CoreRes.string.ai_text_no_answer

            is AiAnswer.Text -> {
                val rules = describedRules(answer.text, collection.shown(gate).rows.orEmpty(), collection.facts)
                if (rules == null || rules.picks.activeCount == 0) problem = Res.string.lists_describe_none else onRules(rules)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        VoiceTextField(
            sentence,
            { onSentence(it.take(LONGEST_SENTENCE)) },
            Modifier.fillMaxWidth(),
            fieldModifier = Modifier.testTag("list-sentence"),
            enabled = !asking,
            label = { Text(stringResource(Res.string.lists_describe_label)) },
            placeholder = { Text(stringResource(Res.string.lists_describe_example)) },
            supportingText = {
                Column {
                    problem?.let { Text(stringResource(it, describer.provider)) }
                    // why: a failure colours all of this in red, and what is sent is none
                    Text(stringResource(Res.string.lists_describe_sent, describer.provider), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            isError = problem != null,
            minLines = 2,
        )
        if (asking) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ConfirmButton(stringResource(Res.string.lists_describe_ask), Icons.Outlined.AutoAwesome, {
                asking = true
                scope.launch {
                    ask()
                    asking = false
                }
            }, Modifier.testTag("list-ask"), enabled = sentence.isNotBlank() && !asking)
            TextButton(onByHand, Modifier.testTag("list-by-hand")) { Text(stringResource(Res.string.lists_describe_by_hand)) }
        }
    }
}
