package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.pickers_unknown_language
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.COMMON_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import org.jetbrains.compose.resources.stringResource

@Composable
fun languageLabel(tag: String?): String = if (tag.isNullOrBlank()) stringResource(PlayerRes.string.pickers_unknown_language) else displayLanguage(tag)

/** [label] of an audio or subtitle track after the flag of its language [tag]. */
@Composable
fun LanguageText(tag: String?, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    LanguageFlag(tag, height = 16.dp)
    Text(label)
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
        common = listOf(LocalAppLocale.current.language) + COMMON_LANGUAGES,
        tagPrefix = "translate",
    ) {
        onPick(it)
        onDismiss()
    }
}
