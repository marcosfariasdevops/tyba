package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.text.Normalizer

/**
 * A searchable setting: the section it lives in and the string resources of its row's title and hint.
 * why: each settings file lists its own entries beside its rows, so a new row is added to the index where it is written; SettingsSearchTest fails on a row that is missing.
 */
internal class SettingEntry(val section: SettingsSection, val title: StringResource, val hint: StringResource? = null)

/** Every settings file's entries, in the order of the categories. */
internal val SettingsIndex: List<SettingEntry> = listOf(
    PlaybackSearch,
    LanguageSearch,
    DistractionsSearch,
    IntegrationsSearch,
    DataSearch,
    DownloadsSearch,
    UpdatesSearch,
    ExtensionsSearch,
    AppearanceSearch,
    AccessibilitySearch,
    DataSaverSearch,
    PrivacySearch,
    NetworkSearch,
    DevicesSearch,
    AboutSearch,
).flatten()

/** An [entry] with its strings in the current language, and the names of the category and section it sits under. */
internal class SettingText(val entry: SettingEntry, val title: String, val hint: String?, val category: String, val section: String?) {
    /** "Title — Category › Section"; a category with one section has no section to name. */
    val label: String get() = "$title — $category" + (section?.let { " › $it" } ?: "")
}

/** Lower case with accents removed, so "audio" finds "Áudio" and "ÁUDIO". */
internal fun searchKey(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

private val MARKS = Regex("\\p{M}+")

/** The entries whose title and hint hold every word of [query]; those with the words in the title come first. */
internal fun searchSettings(query: String, texts: List<SettingText>): List<SettingText> {
    val words = searchKey(query).split(' ', '\t').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val keyed = texts.map { Triple(it, searchKey(it.title), searchKey(it.hint.orEmpty())) }
    val hits = keyed.filter { (_, title, hint) -> words.all { it in title || it in hint } }
    return hits.filter { (_, title, _) -> words.all { it in title } }.map { it.first } +
        hits.filterNot { (_, title, _) -> words.all { it in title } }.map { it.first }
}

/** The index in the current language; empty for the first frame, and again when the language changes. */
@Composable
internal fun rememberSettingTexts(): List<SettingText> {
    val language = stringResource(Res.string.nav_settings)
    return produceState(emptyList(), language) {
        value = SettingsIndex.map { e ->
            SettingText(
                e, getString(e.title), e.hint?.let { getString(it) }, getString(e.section.category.title),
                if (e.section.category.sections.size > 1) getString(e.section.title) else null,
            )
        }
    }.value
}

/** The row a picked search result brings into view and flashes: the row in [section] titled [title]. */
@Stable
internal class SettingFocus {
    class Target(val section: SettingsSection, val title: String)
    var target by mutableStateOf<Target?>(null)
}

internal val LocalSettingFocus = staticCompositionLocalOf { SettingFocus() }
internal val LocalSettingSection = staticCompositionLocalOf<SettingsSection?> { null }

@Composable
internal fun SettingsSearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        query, onQuery, modifier.testTag("settings-search").fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
        placeholder = { Text(stringResource(Res.string.settings_search)) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton({ onQuery("") }) { Icon(Icons.Default.Close, stringResource(Res.string.settings_search_clear)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(),
    )
}

/** The results of [query] as rows; [onPick] gets the one tapped. */
@Composable
internal fun SettingsSearchResults(query: String, onPick: (SettingText) -> Unit) {
    val hits = searchSettings(query, rememberSettingTexts())
    if (hits.isEmpty()) SettingNote(stringResource(Res.string.settings_search_none, query.trim()))
    else SettingsGroup { hits.forEach { SettingRow(it.label, onClick = { onPick(it) }) } }
}
