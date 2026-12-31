package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_channel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_field
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_invalid
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_kind_channel
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_kind_regex
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_regex
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.hidden_words_remove
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_unhide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_words_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_words_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun HiddenWordsSettings(model: SettingsModel) {
    val scope = rememberCoroutineScope()
    val words = rememberPref(model.prefs, HiddenWordsPref).value
    val channels = rememberPref(model.prefs, HiddenChannelsPref).value
    var text by remember { mutableStateOf("") }
    var regex by remember { mutableStateOf(false) }
    var inChannel by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    SettingNote(stringResource(CoreRes.string.hidden_words_title) + ": " + stringResource(CoreRes.string.hidden_words_hint), Modifier.landsOn(Setting.hiddenWordsTitle))
    Column(Modifier.groupTile().fillMaxWidth().padding(horizontal = TileInset, vertical = Spacing.md).testTag("hidden-words-form"), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        VoiceTextField(
            value = text,
            onValueChange = {
                text = it
                invalid = false
            },
            modifier = Modifier.fillMaxWidth(),
            fieldModifier = Modifier.testTag("hidden-word-field"),
            singleLine = true,
            label = { Text(stringResource(SettingsRes.string.hidden_words_field)) },
            isError = invalid,
            supportingText = if (invalid) ({ Text(stringResource(SettingsRes.string.hidden_words_invalid)) }) else null,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(regex, {
                regex = it
                invalid = false
            })
            Text(stringResource(SettingsRes.string.hidden_words_regex))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(inChannel, { inChannel = it })
            Text(stringResource(SettingsRes.string.hidden_words_channel))
        }
        TextButton(
            {
                scope.launch {
                    try {
                        model.addHiddenWord(HiddenWord(text, regex, inChannel))
                        text = ""
                    } catch (ignored: IllegalArgumentException) {
                        invalid = true
                    }
                }
            },
            Modifier.testTag("hidden-word-add"),
            enabled = text.isNotBlank(),
        ) { Text(stringResource(SettingsRes.string.hidden_words_add)) }
    }
    words.forEach { w ->
        val kind = listOfNotNull(
            if (w.regex) stringResource(SettingsRes.string.hidden_words_kind_regex) else null,
            if (w.inChannel) stringResource(SettingsRes.string.hidden_words_kind_channel) else null,
        ).joinToString(", ").ifEmpty { null }
        SettingRow(w.text, kind) {
            IconAction(Icons.Default.Close, stringResource(SettingsRes.string.hidden_words_remove), { scope.launch { model.removeHiddenWord(w) } }, TrailingIcon)
        }
    }
    if (channels.isNotEmpty()) {
        SettingNote(stringResource(CoreRes.string.hidden_channels_title) + ": " + stringResource(CoreRes.string.hidden_channels_hint), Modifier.landsOn(Setting.hiddenChannelsTitle))
        val gate = LocalContentGate.current
        val left = channels.map { it to gate.visibility(it.source, null, it.creatorId, stored = true) }.filter { it.second != ContentVisibility.HIDE }
        left.forEach { (c: HiddenChannel, seen) ->
            val name = c.name.ifEmpty { c.creatorId }
            SettingRow(if (seen == ContentVisibility.BLUR) name.masked() else name, c.source) {
                TextButton({ scope.launch { model.unhide(c.key) } }) { Text(stringResource(CoreRes.string.hidden_channels_unhide)) }
            }
        }
        LeftOutNote(channels.size - left.size, Modifier.padding(horizontal = TileInset, vertical = Spacing.sm))
    }
}
