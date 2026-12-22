package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search_depends
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.settings_search_none
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.words
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * A [setting] with its strings in the current language, and the names of the [category] and [section] it sits under; a category with one section has none to name.
 * [words] and [sectionWords] are the other names of the setting and of its section, which match and do not show. [note]: when the row shows, for one that does not always.
 */
class SettingText(
    val setting: Setting,
    val title: String,
    val hint: String?,
    val category: String,
    val section: String?,
    val help: String? = null,
    words: String = "",
    sectionWords: String = "",
    val note: String? = null,
) {
    /** Where the setting is: "Category › Section". */
    val place: String get() = listOfNotNull(category, section).joinToString(" › ")

    // why: worked out by the first search and kept, as every letter typed reads them again
    private val titleKey by lazy { searchKey(title) }
    private val nameKey by lazy { searchKey(listOfNotNull(title, words, category, section).joinToString("\n")) }
    private val fullKey by lazy { nameKey + "\n" + searchKey(listOfNotNull(hint, help, sectionWords).joinToString("\n")) }

    /** How well the setting answers a query, 0 best: its title is [phrase], starts with it or holds its [words]; then its names and place do, then everything it says; null when a word is missing. */
    internal fun rank(phrase: String, words: List<String>): Int? = when {
        titleKey == phrase -> 0
        titleKey.startsWith(phrase) -> 1
        words.all { it in titleKey } -> 2
        words.all { it in nameKey } -> 3
        words.all { it in fullKey } -> 4
        else -> null
    }
}

/** Lower case with accents removed, so "audio" finds "Áudio" and "ÁUDIO". */
fun searchKey(text: String): String = decomposeNfd(text).replace(MARKS, "").lowercase()

private val MARKS = Regex("\\p{M}+")

// why: "Downloads & data" and "Wi-Fi" are searched by their words, whatever stands between them
private val BETWEEN_WORDS = Regex("[\\s\\p{P}\\p{S}]+")

/** The settings that hold every word of [query], the best answer first; equal answers keep the order of [texts]. */
fun searchSettings(query: String, texts: List<SettingText>): List<SettingText> {
    val phrase = searchKey(query).trim()
    val words = phrase.split(BETWEEN_WORDS).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return texts.mapNotNull { t -> t.rank(phrase, words)?.let { it to t } }.sortedBy { it.first }.map { it.second }
}

/** [setting] as the search reads it, in the current language. It holds the app's own strings alone: no stored value. */
suspend fun settingText(setting: Setting): SettingText = SettingText(
    setting,
    getString(setting.title),
    setting.searchHint?.let { getString(it) },
    getString(setting.section.category.title),
    if (setting.section.named) getString(setting.section.title) else null,
    setting.help?.let { getString(it) },
    setting.words?.let { getString(it) }.orEmpty(),
    getString(setting.section.words),
    setting.note?.let { getString(it) } ?: setting.under?.let { getString(SettingsRes.string.settings_search_depends, getString(it.title)) },
)

/** The index in the current language, of the settings this platform has; null until it is read. */
@Composable
fun rememberSettingTexts(): List<SettingText>? {
    val language = stringResource(CoreRes.string.nav_settings)
    val desktop = LocalDesktop.current
    return produceState<List<SettingText>?>(null, language, desktop) {
        value = Setting.all.filter { it.shownOn(desktop) }.map { settingText(it) }
    }.value
}

/** The results of [query] as rows; [onPick] gets the one tapped. */
@Composable
fun SettingsSearchResults(query: String, onPick: (SettingText) -> Unit) {
    val texts = rememberSettingTexts()
    // why: nothing typed, or nothing to search yet, is not a search without results
    if (texts == null || query.isBlank()) return
    val hits = remember(query, texts) { searchSettings(query, texts) }
    if (hits.isEmpty()) {
        SettingNote(stringResource(SettingsRes.string.settings_search_none, query.trim()))
    } else {
        SettingsGroup {
            hits.forEach { hit ->
                val note = hit.note
                SettingRow(hit.title, hit.place, onClick = { onPick(hit) }, supporting = if (note == null) null else ({ Text(note, style = MaterialTheme.typography.bodySmall) }))
            }
        }
    }
}
