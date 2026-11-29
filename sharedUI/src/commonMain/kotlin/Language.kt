package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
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

// why: the languages most platforms caption, translate or dub into; the app's own language is always offered first
private val CAPTION_LANGUAGES = listOf("ar", "de", "en", "es", "fr", "hi", "id", "it", "ja", "ko", "nl", "pl", "pt", "ru", "sv", "th", "tr", "uk", "vi", "zh")

// why: native names, so someone stuck in a language they cannot read still finds their own
internal val Languages = listOf("en" to "English", "pt-BR" to "Português (Brasil)", "zh-CN" to "简体中文")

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

@Composable
internal fun LanguageSettings(library: Library, shown: SettingsSection?) {
    val language = rememberPref(library, LanguagePref)
    val tag = language.value
    Section(SettingsSection.LANGUAGE, shown) {
        ChoiceRow(
            Setting.langTitle,
            listOf<Pair<String?, String>>(null to stringResource(Res.string.lang_system)) + Languages,
            tag,
            leading = { code -> if (code != null) LanguageFlag(code, height = 16.dp) },
        ) { picked ->
            reopenLanguageSettings = picked != tag
            language.set(picked)
        }
    }
    Section(SettingsSection.AUDIO, shown) {
        val audio = rememberPref(library, AudioLanguagePref)
        // why: the player saves the track's full tag (pt-BR); the row lists primary languages
        val current = audio.value.let { if (it == ORIGINAL_AUDIO) it else it.substringBefore('-').substringBefore('_').lowercase() }
        val languages = (CAPTION_LANGUAGES + listOfNotNull(current.takeIf { it.isNotEmpty() && it != ORIGINAL_AUDIO })).distinct()
        val options = listOf("" to stringResource(Res.string.playback_audio_auto), ORIGINAL_AUDIO to stringResource(Res.string.playback_audio_original)) +
            languages.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(Setting.playbackAudio, options, current) { audio.set(it) }
    }
    Section(SettingsSection.CAPTIONS, shown) {
        val captions = rememberPref(library, CaptionsLanguagePref)
        val app = Locale.current.language
        val options = listOf("" to stringResource(Res.string.common_off), APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app))) +
            CAPTION_LANGUAGES.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(Setting.playbackCaptions, options, captions.value) { captions.set(it) }
    }
    Section(SettingsSection.TITLES, shown) {
        val titles = rememberPref(library, TitlesLanguagePref)
        val app = Locale.current.language
        val options = listOf(APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app)), ORIGINAL_TEXT to stringResource(Res.string.lang_titles_original)) +
            CAPTION_LANGUAGES.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(Setting.titlesLanguage, options, titles.value.ifEmpty { APP_LANGUAGE }) { titles.set(it) }
    }
    Section(SettingsSection.READING, shown) {
        val reading = rememberPref(library, ReadingLanguagesPref)
        val picked = readingLanguagesFor(reading.value, Locale.current.toLanguageTag())
        SettingRow(Setting.readingLanguages)
        // why: the picked languages first, in the order the source is asked for them, then the rest by name
        val rest = CAPTION_LANGUAGES.filter { it !in picked }.sortedBy { displayLanguage(it) }
        for (code in picked + rest) {
            val on = code in picked
            SwitchRow(languageName(code), checked = on, enabled = !(on && picked.size == 1), leading = { LanguageFlag(code, height = 16.dp) }) { now ->
                reading.set((if (now) picked + code else picked - code).joinToString(","))
            }
        }
    }
}
