package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.translate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedui.player.displayLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_system
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_titles_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_captions_app
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

// why: the language belongs to the device, and backups skip device.* keys
internal const val LANGUAGE_SETTING = "device.language"

// why: the new language rebuilds the whole tree, navigation included, so the app reopens the page the language was picked on
internal var reopenLanguageSettings: Boolean = false

// why: every ISO 3166 country, named in the app's language and sorted by that name
internal expect fun regionNames(): List<Pair<String, String>>

internal class ExtensionTexts(private val manifests: Map<String, Manifest>, private val tag: String) {
    fun of(source: String, text: String): String = manifests[source]?.translate(text, tag) ?: text
    fun anySource(text: String): String? = manifests.values.firstNotNullOfOrNull { it.translate(text, tag) }
}

internal val LocalExtensionTexts = compositionLocalOf { ExtensionTexts(emptyMap(), "en") }

@Composable
internal expect fun appLocale(tag: String?): ProvidedValue<*>

internal val LanguagePref = optionalStringPref(LANGUAGE_SETTING, PrefScope.DEVICE)

@Composable
internal fun AppLanguage(library: Library, content: @Composable () -> Unit) {
    val tag = rememberPref(library, LanguagePref).value
    val manifests by remember(library) {
        library.installedExtensions().map { list -> list.mapNotNull { e -> runCatching { e.id to e.parsedManifest() }.getOrNull() }.toMap() }
    }.collectAsState(emptyMap())
    CompositionLocalProvider(appLocale(tag)) {
        // why: Compose resources read the locale once per composition, so a new language needs a fresh tree
        key(tag) {
            val texts = remember(manifests) { ExtensionTexts(manifests, tag ?: Locale.current.toLanguageTag()) }
            CompositionLocalProvider(LocalExtensionTexts provides texts) { content() }
        }
    }
}

/** Appearance & accessibility › App language. */
@Composable
internal fun AppLanguageSection(library: Library, shown: SettingsSection?) {
    val language = rememberPref(library, LanguagePref)
    val tag = language.value
    Section(SettingsSection.LANGUAGE, shown) {
        // why: the native name beside each one, so someone stuck in a language they cannot read still finds their own
        LanguageRow(
            Setting.langTitle,
            APP_LANGUAGES,
            tag.orEmpty(),
            extras = listOf("" to stringResource(Res.string.lang_system)),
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
internal fun AudioLanguageSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.AUDIO, shown) {
    val audio = rememberPref(library, AudioLanguagePref)
    // why: the player saves the track's full tag (en-US); one the list lacks shows as its primary language
    val current = audio.value.let { v -> if (v == ORIGINAL_AUDIO || CONTENT_LANGUAGES.any { it.equals(v, ignoreCase = true) }) v else v.substringBefore('-').substringBefore('_').lowercase() }
    val extras = listOf("" to stringResource(Res.string.playback_audio_auto), ORIGINAL_AUDIO to stringResource(Res.string.playback_audio_original))
    LanguageRow(Setting.playbackAudio, CONTENT_LANGUAGES, current, extras = extras, modifier = Modifier.testTag("audio-language")) { audio.set(it) }
}

/** Watching & listening › Subtitles. */
@Composable
internal fun CaptionsLanguageSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.CAPTIONS, shown) {
    val captions = rememberPref(library, CaptionsLanguagePref)
    val app = Locale.current.language
    val extras = listOf("" to stringResource(Res.string.common_off), APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app)))
    LanguageRow(Setting.playbackCaptions, CONTENT_LANGUAGES, captions.value, extras = extras, modifier = Modifier.testTag("captions-language")) { captions.set(it) }
}

/** Content & filters › Titles and descriptions. */
@Composable
internal fun TitlesLanguageSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.TITLES, shown) {
    val titles = rememberPref(library, TitlesLanguagePref)
    val app = Locale.current.language
    val extras = listOf(APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app)), ORIGINAL_TEXT to stringResource(Res.string.lang_titles_original))
    LanguageRow(Setting.titlesLanguage, CONTENT_LANGUAGES, titles.value.ifEmpty { APP_LANGUAGE }, extras = extras, modifier = Modifier.testTag("titles-language")) { titles.set(it) }
}

/** Content & filters › Reading languages. */
@Composable
internal fun ReadingLanguagesSection(library: Library, shown: SettingsSection?) = Section(SettingsSection.READING, shown) {
    val reading = rememberPref(library, ReadingLanguagesPref)
    val picked = readingLanguagesFor(reading.value, Locale.current.toLanguageTag())
    LanguagesRow(Setting.readingLanguages, CONTENT_LANGUAGES, picked, Modifier.testTag("reading-languages")) { reading.set(it.joinToString(",")) }
}
