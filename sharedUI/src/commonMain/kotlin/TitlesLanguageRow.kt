package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedui.player.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_language_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_romanized
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_titles_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_captions_app
import org.jetbrains.compose.resources.stringResource

private const val ROMANIZED = "-ro"
private val ROMANIZABLE = listOf("ja", "ko", "zh")

/** [TitlesLanguageRow] over [library]'s settings; a screen on a ViewModel takes the form with the stored values. */
@Composable
internal fun TitlesLanguageRow(library: Library, extensionId: String, sourceLanguages: List<String>) {
    val own = rememberPref(library.prefs, sourceTitlesLanguagePref(extensionId))
    val global = rememberPref(library.prefs, TitlesLanguagePref).value
    TitlesLanguageRow(sourceLanguages, own.value, global, own::set)
}

/**
 * The extension page's "Titles language" row (docs/library.md): the source's own pick [own] (`sourceTitlesLanguagePref`), or the global
 * default [global] (`TitlesLanguagePref`); [onSet] stores a pick. [sourceLanguages] are the tags the source publishes in.
 */
@Composable
internal fun TitlesLanguageRow(sourceLanguages: List<String>, own: String, global: String, onSet: (String) -> Unit) {
    val appLabel = stringResource(Res.string.playback_captions_app, displayLanguage(Locale.current.language))
    val originalLabel = stringResource(Res.string.lang_titles_original)
    val tags = (sourceLanguages + CONTENT_LANGUAGES).distinct().let { base -> (base + ROMANIZABLE.filter { it in base }.map { "$it$ROMANIZED" }).distinct() }
    val current = own.takeIf { it.isNotEmpty() && it != APP_LANGUAGE && it != ORIGINAL_TEXT }
    val languages = (tags + listOfNotNull(current)).distinct()
    // why: a romanized tag is not a locale Java knows, so it is named from its base language
    val romanized = languages.filter { it.endsWith(ROMANIZED) }.associateWith { stringResource(Res.string.ext_titles_romanized, languageName(it.removeSuffix(ROMANIZED))) }
    val label: (String) -> String = { romanized[it] ?: languageEntryLabel(it) }
    val globalLabel = when (val g = global) {
        "", APP_LANGUAGE -> appLabel
        ORIGINAL_TEXT -> originalLabel
        else -> label(g)
    }
    val extras = listOf("" to stringResource(Res.string.ext_titles_default, globalLabel), APP_LANGUAGE to appLabel, ORIGINAL_TEXT to originalLabel)
    LanguageRow(stringResource(Res.string.ext_titles_language), stringResource(Res.string.ext_titles_language_hint), languages, own, extras, label, onSet)
}
