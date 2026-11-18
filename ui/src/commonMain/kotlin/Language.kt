package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.extension.translate
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlinx.coroutines.flow.map
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.core.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.core.player.AUDIO_SETTING
import io.gitlab.marcosfariasdev.tyba.core.player.CAPTIONS_SETTING
import io.gitlab.marcosfariasdev.tyba.core.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.ui.player.displayLanguage
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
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

internal expect object LocalAppLocale {
    @Composable infix fun provides(tag: String?): ProvidedValue<*>
}

@Composable
internal fun AppLanguage(library: Library, content: @Composable () -> Unit) {
    val tag by remember { library.db.settings().observe(LANGUAGE_SETTING) }.collectAsState(null)
    val manifests by remember(library) {
        library.db.extensions().observeInstalled().map { list -> list.mapNotNull { e -> runCatching { e.id to e.parsedManifest() }.getOrNull() }.toMap() }
    }.collectAsState(emptyMap())
    CompositionLocalProvider(LocalAppLocale provides tag) {
        // why: Compose resources read the locale once per composition, so a new language needs a fresh tree
        key(tag) {
            val texts = remember(manifests) { ExtensionTexts(manifests, tag ?: Locale.current.toLanguageTag()) }
            CompositionLocalProvider(LocalExtensionTexts provides texts) { content() }
        }
    }
}

@Composable
internal fun LanguageSettings(library: Library, shown: SettingsSection?) {
    val tag by remember { library.db.settings().observe(LANGUAGE_SETTING) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    Section(SettingsSection.LANGUAGE, shown) {
        ChoiceRow(
            stringResource(Res.string.lang_title), stringResource(Res.string.lang_hint),
            listOf<Pair<String?, String>>(null to stringResource(Res.string.lang_system)) + Languages, tag,
        ) { picked ->
            reopenLanguageSettings = picked != tag
            scope.launch { if (picked == null) library.db.settings().delete(LANGUAGE_SETTING) else library.db.settings().put(Setting(LANGUAGE_SETTING, picked)) }
        }
    }
    Section(SettingsSection.AUDIO, shown) {
        val audio by remember { library.db.settings().observe(AUDIO_SETTING) }.collectAsState(null)
        // why: the player saves the track's full tag (pt-BR); the row lists primary languages
        val current = audio.orEmpty().let { if (it == ORIGINAL_AUDIO) it else it.substringBefore('-').substringBefore('_').lowercase() }
        val languages = (CAPTION_LANGUAGES + listOfNotNull(current.takeIf { it.isNotEmpty() && it != ORIGINAL_AUDIO })).distinct()
        val options = listOf("" to stringResource(Res.string.playback_audio_auto), ORIGINAL_AUDIO to stringResource(Res.string.playback_audio_original)) +
            languages.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(stringResource(Res.string.playback_audio), stringResource(Res.string.playback_audio_hint), options, current) {
            scope.launch { if (it.isEmpty()) library.db.settings().delete(AUDIO_SETTING) else library.db.settings().put(Setting(AUDIO_SETTING, it)) }
        }
    }
    Section(SettingsSection.CAPTIONS, shown) {
        val captions by remember { library.db.settings().observe(CAPTIONS_SETTING) }.collectAsState(null)
        val app = java.util.Locale.getDefault().language
        val options = listOf("" to stringResource(Res.string.common_off), APP_LANGUAGE to stringResource(Res.string.playback_captions_app, displayLanguage(app))) +
            CAPTION_LANGUAGES.map { it to displayLanguage(it) }.sortedBy { it.second }
        ChoiceRow(stringResource(Res.string.playback_captions), stringResource(Res.string.playback_captions_hint), options, captions.orEmpty()) {
            scope.launch { if (it.isEmpty()) library.db.settings().delete(CAPTIONS_SETTING) else library.db.settings().put(Setting(CAPTIONS_SETTING, it)) }
        }
    }
}
