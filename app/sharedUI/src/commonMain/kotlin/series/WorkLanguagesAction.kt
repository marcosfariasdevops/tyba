package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePicker
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages_default
import org.jetbrains.compose.resources.stringResource

/**
 * The series page's language button (docs/library.md and docs/ui.md): the language picker over the languages the work lists, the checked ones in
 * the order they are asked for and reorderable, saved for this work only. [pick] is the work's stored pick (`workLanguagesPref`, blank for the
 * default) and [readingLanguages] the global `ReadingLanguagesPref`; [onPick] saves the tags (`SeriesRepository.pickWorkLanguages`, empty for
 * "Use default") and reloads the entries.
 */
@Composable
internal fun WorkLanguagesAction(series: Series, pick: String, readingLanguages: String, onPick: (List<String>) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val global = readingLanguagesFor(readingLanguages, LocalAppLocale.current.toLanguageTag())
    val checked = effectiveWorkLanguages(pick, global, series.languages)
    BarAction(Icons.Default.Translate, stringResource(Res.string.series_languages), { open = true })
    if (open) {
        LanguagePicker(
            stringResource(Res.string.series_languages),
            series.languages,
            checked,
            { open = false },
            tagPrefix = "work-language",
            dismissButton = {
                TextButton(
                    {
                        onPick(emptyList())
                        open = false
                    },
                    Modifier.testTag("work-language-default"),
                    enabled = pick.isNotBlank(),
                ) { Text(stringResource(Res.string.series_languages_default)) }
            },
        ) { onPick(it) }
    }
}
