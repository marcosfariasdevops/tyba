package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.lang_system
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_audio_auto
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_audio_original
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.keptLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.otherLanguagesRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.translate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.APP_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CONTENT_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagesRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reopenLanguageSettings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_titles_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_captions_app
import org.jetbrains.compose.resources.stringResource

/** Appearance & accessibility › App language. */
@Composable
fun AppLanguageSection(model: SettingsModel, shown: SettingsSection?) {
    val language = rememberPref(model.prefs, LanguagePref)
    val tag = language.value
    Section(SettingsSection.LANGUAGE, shown) {
        // why: the native name beside each one, so someone stuck in a language they cannot read still finds their own
        LanguageRow(
            Setting.langTitle,
            APP_LANGUAGES,
            tag.orEmpty(),
            extras = listOf("" to stringResource(SettingsRes.string.lang_system)),
            common = emptyList(),
            modifier = Modifier.testTag("app-language"),
        ) { picked ->
            val next = picked.ifEmpty { null }
            reopenLanguageSettings = next != tag
            language.set(next)
        }
    }
}

/** Watching & listening › Audio language. */
@Composable
fun AudioLanguageSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.AUDIO, shown) {
    val audio = rememberPref(model.prefs, AudioLanguagePref)
    // why: the player saves the track's full tag (en-US); one the list lacks shows as its primary language
    val current = audio.value.let { v -> if (v == ORIGINAL_AUDIO || CONTENT_LANGUAGES.any { it.equals(v, ignoreCase = true) }) v else v.substringBefore('-').substringBefore('_').lowercase() }
    val extras = listOf("" to stringResource(SettingsRes.string.playback_audio_auto), ORIGINAL_AUDIO to stringResource(SettingsRes.string.playback_audio_original))
    LanguageRow(Setting.playbackAudio, CONTENT_LANGUAGES, current, extras = extras, modifier = Modifier.testTag("audio-language")) { audio.set(it) }
}

/** Watching & listening › Subtitles. */
@Composable
fun CaptionsLanguageSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.CAPTIONS, shown) {
    val captions = rememberPref(model.prefs, CaptionsLanguagePref)
    val app = Locale.current.language
    val extras = listOf("" to stringResource(CoreRes.string.common_off), APP_LANGUAGE to stringResource(CoreRes.string.playback_captions_app, displayLanguage(app)))
    LanguageRow(Setting.playbackCaptions, CONTENT_LANGUAGES, captions.value, extras = extras, modifier = Modifier.testTag("captions-language")) { captions.set(it) }
}

/** Content & filters › Titles and descriptions. */
@Composable
fun TitlesLanguageSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.TITLES, shown) {
    val kept = rememberPref(model.prefs, KeptLanguagesPref)
    val other = rememberPref(model.prefs, OtherLanguagesPref)
    val legacy = rememberPref(model.prefs, TitlesLanguagePref)
    val appTag = Locale.current.toLanguageTag()
    val app = Locale.current.language
    LanguagesRow(
        Setting.keptLanguages,
        CONTENT_LANGUAGES,
        keptLanguagesFor(kept.value, appTag),
        Modifier.testTag("kept-languages"),
    ) { kept.set(it.joinToString(",")) }
    val extras = listOf(APP_LANGUAGE to stringResource(CoreRes.string.playback_captions_app, displayLanguage(app)), ORIGINAL_TEXT to stringResource(CoreRes.string.lang_titles_original))
    LanguageRow(
        Setting.otherLanguages,
        CONTENT_LANGUAGES,
        otherLanguagesRule(other.value, legacy.value),
        extras = extras,
        modifier = Modifier.testTag("other-languages"),
    ) { picked -> other.set(picked.ifEmpty { APP_LANGUAGE }) }
}

/** Content & filters › Reading languages. */
@Composable
fun ReadingLanguagesSection(model: SettingsModel, shown: SettingsSection?) = Section(SettingsSection.READING, shown) {
    val reading = rememberPref(model.prefs, ReadingLanguagesPref)
    val picked = readingLanguagesFor(reading.value, Locale.current.toLanguageTag())
    LanguagesRow(Setting.readingLanguages, CONTENT_LANGUAGES, picked, Modifier.testTag("reading-languages")) { reading.set(it.joinToString(",")) }
}
