package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerCommand
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SLEEP_MINUTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepTimer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedui.core.COMMON_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.pickers_unknown_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles_translate
import org.jetbrains.compose.resources.stringResource

internal fun displayLanguage(tag: String): String = java.util.Locale.forLanguageTag(tag).getDisplayLanguage().ifEmpty { tag }.replaceFirstChar { it.uppercase() }

@Composable
internal fun languageLabel(tag: String?): String = if (tag.isNullOrBlank()) stringResource(Res.string.pickers_unknown_language) else displayLanguage(tag)

@Composable
private fun PickerMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<Triple<String, Boolean, () -> Unit>>,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    ScrollMenu(expanded, onDismiss, entries.indexOfFirst { it.second }) {
        entries.forEach { (label, current, pick) ->
            DropdownMenuItem(
                text = { Text(label) },
                onClick = {
                    pick()
                    onDismiss()
                },
                modifier = Modifier.semantics { selected = current },
                trailingIcon = if (current) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
        footer()
    }
}

/** An audio track as the options menu lists it. */
data class AudioOption(val id: String, val label: String)

/** [onTranslate]: opens the machine-translation languages; null when the source offers none. */
@Composable
internal fun SubtitleMenu(expanded: Boolean, onDismiss: () -> Unit, tracks: List<Track>, selected: String?, onPick: (String?) -> Unit, onTranslate: (() -> Unit)? = null) {
    val off = stringResource(Res.string.common_off)
    val labels = tracks.map { it.label ?: languageLabel(it.language) }
    PickerMenu(
        expanded,
        onDismiss,
        listOf(Triple(off, selected == null) { onPick(null) }) +
            tracks.mapIndexed { i, t -> Triple(labels[i], t.id == selected) { onPick(t.id) } },
    ) {
        if (onTranslate != null) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.player_subtitles_translate)) },
                onClick = onTranslate,
                leadingIcon = { Icon(Icons.Default.Translate, null) },
                trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )
        }
    }
}

/** Machine-translation targets in the language picker (docs/ui.md): the current one first, then the app's language and the common ones, then by name. */
@Composable
internal fun TranslateMenu(expanded: Boolean, onDismiss: () -> Unit, languages: List<String>, current: String?, onPick: (String) -> Unit) {
    if (!expanded) return
    LanguagePicker(
        stringResource(Res.string.player_subtitles_translate),
        languages,
        current.orEmpty(),
        onDismiss,
        common = listOf(Locale.current.language) + COMMON_LANGUAGES,
        tagPrefix = "translate",
    ) {
        onPick(it)
        onDismiss()
    }
}

@Composable
internal fun SpeedMenu(expanded: Boolean, onDismiss: () -> Unit, row: OptionRow.Menu, onPick: (PlayerCommand) -> Unit) {
    PickerMenu(expanded, onDismiss, row.choices.map { Triple(choiceLabel(it.command), it.checked) { onPick(it.command) } })
}
