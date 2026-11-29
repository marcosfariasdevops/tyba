package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addHiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeHiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.unhideChannel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_unhide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_field
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_invalid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_kind_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_kind_regex
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_regex
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HiddenWordsSettings(library: Library) {
    val scope = rememberCoroutineScope()
    val words by remember(library) { library.pref(HiddenWordsPref) }.collectAsState(emptyList())
    val channels by remember(library) { library.pref(HiddenChannelsPref) }.collectAsState(emptyList())
    var text by remember { mutableStateOf("") }
    var regex by remember { mutableStateOf(false) }
    var inChannel by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    SettingNote(stringResource(Res.string.hidden_words_title) + ": " + stringResource(Res.string.hidden_words_hint))
    Column(Modifier.groupTile().fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.md).testTag("hidden-words-form"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                invalid = false
            },
            modifier = Modifier.fillMaxWidth().testTag("hidden-word-field"),
            singleLine = true,
            label = { Text(stringResource(Res.string.hidden_words_field)) },
            isError = invalid,
            supportingText = if (invalid) ({ Text(stringResource(Res.string.hidden_words_invalid)) }) else null,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(regex, {
                regex = it
                invalid = false
            })
            Text(stringResource(Res.string.hidden_words_regex))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(inChannel, { inChannel = it })
            Text(stringResource(Res.string.hidden_words_channel))
        }
        TextButton(
            {
                scope.launch {
                    try {
                        library.addHiddenWord(HiddenWord(text, regex, inChannel))
                        text = ""
                    } catch (ignored: IllegalArgumentException) {
                        invalid = true
                    }
                }
            },
            Modifier.testTag("hidden-word-add"),
            enabled = text.isNotBlank(),
        ) { Text(stringResource(Res.string.hidden_words_add)) }
    }
    words.forEach { w ->
        val kind = listOfNotNull(
            if (w.regex) stringResource(Res.string.hidden_words_kind_regex) else null,
            if (w.inChannel) stringResource(Res.string.hidden_words_kind_channel) else null,
        ).joinToString(", ").ifEmpty { null }
        SettingRow(w.text, kind) {
            IconAction(Icons.Default.Close, stringResource(Res.string.hidden_words_remove), { scope.launch { library.removeHiddenWord(w) } }, TrailingIcon)
        }
    }
    if (channels.isNotEmpty()) {
        SettingNote(stringResource(Res.string.hidden_channels_title) + ": " + stringResource(Res.string.hidden_channels_hint))
        channels.forEach { c: HiddenChannel ->
            SettingRow(c.name.ifEmpty { c.creatorId }, c.source) {
                TextButton({ scope.launch { library.unhideChannel(c.key) } }) { Text(stringResource(Res.string.hidden_channels_unhide)) }
            }
        }
    }
}
