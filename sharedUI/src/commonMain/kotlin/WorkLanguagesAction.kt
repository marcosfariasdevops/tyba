package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pickWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages_default
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The series page's language button (ADR 0089, 0116): a dialog with a checkbox per language the work lists, the checked ones in the order they are asked for and reorderable, saved for this work only; "Use default" clears the pick. [onChanged] reloads the entries. */
@Composable
internal fun WorkLanguagesAction(library: Library, source: String, series: Series, onChanged: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val pick = rememberPref(library, workLanguagesPref(source, series.id))
    val global = readingLanguagesFor(rememberPref(library, ReadingLanguagesPref).value, Locale.current.toLanguageTag())
    val checked = effectiveWorkLanguages(pick.value, global, series.languages)
    val scope = rememberCoroutineScope()
    fun save(tags: List<String>) {
        scope.launch {
            library.pickWorkLanguages(source, series.id, tags)
            onChanged()
        }
    }
    BarAction(Icons.Default.Translate, stringResource(Res.string.series_languages), { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(Res.string.series_languages)) },
            text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { LanguageOrderRows(series.languages, checked, "work-language") { save(it) } } },
            dismissButton = {
                TextButton(
                    {
                        save(emptyList())
                        open = false
                    },
                    Modifier.testTag("work-language-default"),
                    enabled = pick.value.isNotBlank(),
                ) { Text(stringResource(Res.string.series_languages_default)) }
            },
            confirmButton = { TextButton({ open = false }) { Text(stringResource(Res.string.lang_order_close)) } },
        )
    }
}
