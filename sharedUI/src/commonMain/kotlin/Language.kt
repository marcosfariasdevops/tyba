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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.translate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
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
internal fun AppLanguage(prefs: PrefStore, extensions: ExtensionRepository, content: @Composable () -> Unit) {
    val tag = rememberPref(prefs, LanguagePref).value
    val manifests by remember(extensions) {
        extensions.installed().map { list -> list.mapNotNull { e -> runCatching { e.id to e.parsedManifest() }.getOrNull() }.toMap() }
    }.collectAsState(emptyMap())
    CompositionLocalProvider(appLocale(tag)) {
        // why: Compose resources read the locale once per composition, so a new language needs a fresh tree
        key(tag) {
            val texts = remember(manifests) { ExtensionTexts(manifests, tag ?: Locale.current.toLanguageTag()) }
            CompositionLocalProvider(LocalExtensionTexts provides texts) { content() }
        }
    }
}
