package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_languages_default
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The series page's language button (ADR 0089): a checkbox per language the work lists, saved for this work only; "Use default" clears the pick. [onChanged] reloads the entries. */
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
    DropdownMenu(open, { open = false }) {
        series.languages.forEach { tag ->
            val on = checked.any { it.equals(tag, ignoreCase = true) }
            DropdownMenuItem(
                {
                    Row {
                        LanguageFlag(tag, height = 16.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(languageName(tag))
                    }
                },
                { save(series.languages.filter { t -> if (t == tag) !on else checked.any { it.equals(t, ignoreCase = true) } }) },
                leadingIcon = { Checkbox(on, null) },
                enabled = !(on && checked.size == 1),
                modifier = Modifier.testTag("work-language-${tag.lowercase()}").semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(on)
                },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            { Text(stringResource(Res.string.series_languages_default)) },
            {
                save(emptyList())
                open = false
            },
            enabled = pick.value.isNotBlank(),
            modifier = Modifier.testTag("work-language-default"),
        )
    }
}
