package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_DEFAULT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_MANUAL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CONTENT_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalAppLocale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageEntryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_ai
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_ai_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_ai_manual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_ai_never
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_ai_same
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_language_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_titles_romanized
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_titles_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_captions_app
import org.jetbrains.compose.resources.stringResource

private const val ROMANIZED = "-ro"
private val ROMANIZABLE = listOf("ja", "ko", "zh")

/**
 * The extension page's "Other languages" row (docs/library.md): the source's own pick [own] (`sourceTitlesLanguagePref`), or the global
 * default [global] (the other-languages rule); [onSet] stores a pick. [sourceLanguages] are the tags the source publishes in.
 */
@Composable
internal fun TitlesLanguageRow(sourceLanguages: List<String>, own: String, global: String, onSet: (String) -> Unit) {
    val appLabel = stringResource(CoreRes.string.playback_captions_app, displayLanguage(LocalAppLocale.current.language))
    val originalLabel = stringResource(CoreRes.string.lang_titles_original)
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

/** Whether AI translates the text of one source (docs/library.md): [own] is the source's own choice, which [onSet] changes. */
@Composable
internal fun SourceAiRow(own: String, onSet: (String) -> Unit) {
    val choices = listOf(
        AI_FOR_SOURCE_DEFAULT to stringResource(Res.string.ext_ai_same),
        AI_FOR_SOURCE_MANUAL to stringResource(Res.string.ext_ai_manual),
        AI_FOR_SOURCE_NEVER to stringResource(Res.string.ext_ai_never),
    )
    ChoiceRow(stringResource(Res.string.ext_ai), stringResource(Res.string.ext_ai_hint), choices, own, onPick = onSet)
}
