package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.pickers_unknown_language
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedui.core.COMMON_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import org.jetbrains.compose.resources.stringResource

@Composable
fun languageLabel(tag: String?): String = if (tag.isNullOrBlank()) stringResource(PlayerRes.string.pickers_unknown_language) else displayLanguage(tag)

/** [label] of an audio or subtitle track after the flag of its language [tag]. */
@Composable
fun LanguageText(tag: String?, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    LanguageFlag(tag, height = 16.dp)
    Text(label)
}

private class PickerEntry(val selected: Boolean, val text: @Composable () -> Unit, val pick: () -> Unit)

@Composable
private fun PickerMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<PickerEntry>,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    ScrollMenu(expanded, onDismiss, entries.indexOfFirst { it.selected }) {
        entries.forEach { entry ->
            DropdownMenuItem(
                text = entry.text,
                onClick = {
                    entry.pick()
                    onDismiss()
                },
                modifier = Modifier.semantics { selected = entry.selected },
                trailingIcon = if (entry.selected) ({ Icon(Icons.Default.Check, null) }) else null,
            )
        }
        footer()
    }
}

/** [onTranslate]: opens the machine-translation languages; null when the source offers none. */
@Composable
fun SubtitleMenu(expanded: Boolean, onDismiss: () -> Unit, tracks: List<Track>, selected: String?, onPick: (String?) -> Unit, onTranslate: (() -> Unit)? = null) {
    val off = stringResource(CoreRes.string.common_off)
    PickerMenu(
        expanded,
        onDismiss,
        listOf(PickerEntry(selected == null, { Text(off) }) { onPick(null) }) +
            tracks.map { t -> PickerEntry(t.id == selected, { LanguageText(t.language, t.label ?: languageLabel(t.language)) }) { onPick(t.id) } },
    ) {
        if (onTranslate != null) {
            DropdownMenuItem(
                text = { Text(stringResource(PlayerRes.string.player_subtitles_translate)) },
                onClick = onTranslate,
                leadingIcon = { Icon(Icons.Default.Translate, null) },
                trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
            )
        }
    }
}

/** Machine-translation targets in the language picker (docs/ui.md): the current one first, then the app's language and the common ones, then by name. */
@Composable
fun TranslateMenu(expanded: Boolean, onDismiss: () -> Unit, languages: List<String>, current: String?, onPick: (String) -> Unit) {
    if (!expanded) return
    LanguagePicker(
        stringResource(PlayerRes.string.player_subtitles_translate),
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
