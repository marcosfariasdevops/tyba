package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_search_none
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** A [setting] with its strings in the current language, and the names of the category and section it sits under. */
internal class SettingText(val setting: Setting, val title: String, val hint: String?, val category: String, val section: String?, val help: String? = null) {
    /** "Title — Category › Section"; a category with one section has no section to name. */
    val label: String get() = "$title — $category" + (section?.let { " › $it" } ?: "")
}

/** Lower case with accents removed, so "audio" finds "Áudio" and "ÁUDIO". */
internal fun searchKey(text: String): String = decomposeNfd(text).replace(MARKS, "").lowercase()

private val MARKS = Regex("\\p{M}+")

/** The settings whose title, hint and help hold every word of [query]; those with the words in the title come first. */
internal fun searchSettings(query: String, texts: List<SettingText>): List<SettingText> {
    val words = searchKey(query).split(' ', '\t').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val keyed = texts.map { Triple(it, searchKey(it.title), searchKey(it.hint.orEmpty() + "\n" + it.help.orEmpty())) }
    val hits = keyed.filter { (_, title, hint) -> words.all { it in title || it in hint } }
    return hits.filter { (_, title, _) -> words.all { it in title } }.map { it.first } +
        hits.filterNot { (_, title, _) -> words.all { it in title } }.map { it.first }
}

/** The index in the current language; empty for the first frame, and again when the language changes. */
@Composable
internal fun rememberSettingTexts(): List<SettingText> {
    val language = stringResource(Res.string.nav_settings)
    val desktop = LocalDesktop.current
    return produceState(emptyList(), language, desktop) {
        value = Setting.all.filter { it.shownOn(desktop) }.map { e ->
            SettingText(
                e,
                getString(e.title),
                e.searchHint?.let { getString(it) },
                getString(e.section.category.title),
                if (e.section.category.sections.size > 1) getString(e.section.title) else null,
                e.help?.let { getString(it) },
            )
        }
    }.value
}

/** The row a picked search result brings into view and flashes (the one written from [target]), or the [section] whose header a link lands on. */
@Stable
internal class SettingFocus {
    var target by mutableStateOf<Setting?>(null)
    var section by mutableStateOf<SettingsSection?>(null)
}

internal val LocalSettingFocus = staticCompositionLocalOf { SettingFocus() }

/** The results of [query] as rows; [onPick] gets the one tapped. */
@Composable
internal fun SettingsSearchResults(query: String, onPick: (SettingText) -> Unit) {
    val hits = searchSettings(query, rememberSettingTexts())
    if (hits.isEmpty()) {
        SettingNote(stringResource(Res.string.settings_search_none, query.trim()))
    } else {
        SettingsGroup { hits.forEach { SettingRow(it.label, onClick = { onPick(it) }) } }
    }
}
