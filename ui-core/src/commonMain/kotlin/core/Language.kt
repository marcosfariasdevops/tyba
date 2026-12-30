package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.intl.Locale
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.translate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ORIGINAL_AUDIO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_section_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_section_files
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_section_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_section_videos
import org.jetbrains.compose.resources.stringResource

// why: the language belongs to the device, and backups skip device.* keys
const val LANGUAGE_SETTING = "device.language"

// why: the new language rebuilds the whole tree, navigation included, so the app reopens the page the language was picked on
var reopenLanguageSettings: Boolean = false

// why: every ISO 3166 country, named in the app's language and sorted by that name
expect fun regionNames(): List<Pair<String, String>>

/** [builtIn]: the texts of the app's own sources in the app's language, by source id. */
class ExtensionTexts(private val manifests: Map<String, Manifest>, private val tag: String, private val builtIn: Map<String, Map<String, String>> = emptyMap()) {
    fun of(source: String, text: String): String = builtIn[source]?.get(text) ?: manifests[source]?.translate(text, tag) ?: text
    fun anySource(text: String): String? = manifests.values.firstNotNullOfOrNull { it.translate(text, tag) }
}

val LocalExtensionTexts = compositionLocalOf { ExtensionTexts(emptyMap(), "en") }

@Composable
expect fun appLocale(tag: String?): ProvidedValue<*>

/** The BCP 47 tag of the language the app is in now: the one last given to [appLocale], or the device's. */
internal expect fun currentLanguageTag(): String

/** The app's language. */
// why: Compose's LocalLocale is the device's language, and the app can be in another
val LocalAppLocale = compositionLocalWithComputedDefaultOf { Locale(currentLanguageTag()) }

val LanguagePref = optionalStringPref(LANGUAGE_SETTING, PrefScope.DEVICE)

@Composable
private fun telegramTexts(): Map<String, String> = mapOf(
    TelegramSection.NEWEST.title to stringResource(CoreRes.string.telegram_section_newest),
    TelegramSection.VIDEOS.title to stringResource(CoreRes.string.telegram_section_videos),
    TelegramSection.AUDIO.title to stringResource(CoreRes.string.telegram_section_audio),
    TelegramSection.FILES.title to stringResource(CoreRes.string.telegram_section_files),
)

/** The app in the language [tag] (null follows the system), with the installed extensions' texts translated through their [manifests]. */
@Composable
fun AppLanguage(tag: String?, manifests: Map<String, Manifest>, content: @Composable () -> Unit) {
    CompositionLocalProvider(appLocale(tag), LocalAppLocale provides Locale(currentLanguageTag())) {
        // why: Compose resources read the locale once per composition, so a new language needs a fresh tree
        key(tag) {
            val telegram = telegramTexts()
            val shown = tag ?: LocalAppLocale.current.toLanguageTag()
            val texts = remember(manifests, telegram, shown) { ExtensionTexts(manifests, shown, mapOf(TELEGRAM_SOURCE to telegram)) }
            CompositionLocalProvider(LocalExtensionTexts provides texts) { content() }
        }
    }
}
