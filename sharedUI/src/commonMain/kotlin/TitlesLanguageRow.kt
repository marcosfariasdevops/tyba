package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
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

// shortcut: a copy of Language.kt's CAPTION_LANGUAGES; plan 002.1 replaces it with that list
private val TITLE_LANGUAGES = listOf("ar", "de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt", "ru", "sv", "th", "tr", "uk", "vi", "zh")

private const val ROMANIZED = "-ro"
private val ROMANIZABLE = listOf("ja", "ko", "zh")

/** The extension page's "Titles language" row (ADR 0117): the source's own pick, or the global default. [sourceLanguages] are the tags the source publishes in. */
@Composable
internal fun TitlesLanguageRow(library: Library, extensionId: String, sourceLanguages: List<String>) {
    val own = rememberPref(library, sourceTitlesLanguagePref(extensionId))
    val global = rememberPref(library, TitlesLanguagePref)
    val appLabel = stringResource(Res.string.playback_captions_app, displayLanguage(Locale.current.language))
    val originalLabel = stringResource(Res.string.lang_titles_original)
    val tags = (sourceLanguages + TITLE_LANGUAGES).distinct().let { base -> (base + ROMANIZABLE.filter { it in base }.map { "$it$ROMANIZED" }).distinct() }
    val current = own.value.takeIf { it.isNotEmpty() && it != APP_LANGUAGE && it != ORIGINAL_TEXT }
    val languages = (tags + listOfNotNull(current)).distinct()
    val names = languages.associateWith { tag ->
        if (tag.endsWith(ROMANIZED)) stringResource(Res.string.ext_titles_romanized, languageName(tag.removeSuffix(ROMANIZED))) else languageName(tag)
    }
    val globalLabel = when (val g = global.value) {
        "", APP_LANGUAGE -> appLabel
        ORIGINAL_TEXT -> originalLabel
        else -> names[g] ?: languageName(g)
    }
    val options = listOf("" to stringResource(Res.string.ext_titles_default, globalLabel), APP_LANGUAGE to appLabel, ORIGINAL_TEXT to originalLabel) +
        languages.map { it to names.getValue(it) }.sortedBy { it.second }
    ChoiceRow(stringResource(Res.string.ext_titles_language), stringResource(Res.string.ext_titles_language_hint), options, own.value) { own.set(it) }
}
