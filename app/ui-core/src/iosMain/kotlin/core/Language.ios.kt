package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import platform.Foundation.ISOCountryCodes
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.localizedStringForCountryCode
import platform.Foundation.preferredLanguages

// why: the app's own override of the device's languages; Compose, its resources and Foundation all read the language through it
private const val LANGUAGES_KEY = "AppleLanguages"

// why: the last run's override is still stored at start, and would read as the device's language
private val systemLanguage: String by lazy {
    NSUserDefaults.standardUserDefaults.removeObjectForKey(LANGUAGES_KEY)
    NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"
}

private val appLocaleLocal = staticCompositionLocalOf { systemLanguage }

/** The app's language now, for names and numbers. */
internal fun appNsLocale(): NSLocale = NSLocale(currentLanguageTag())

internal actual fun currentLanguageTag(): String = NSLocale.preferredLanguages.firstOrNull() as? String ?: "en"

@Composable
actual fun appLocale(tag: String?): ProvidedValue<*> {
    val language = tag ?: systemLanguage
    if (tag == null) {
        NSUserDefaults.standardUserDefaults.removeObjectForKey(LANGUAGES_KEY)
    } else {
        NSUserDefaults.standardUserDefaults.setObject(listOf(language), LANGUAGES_KEY)
    }
    return appLocaleLocal provides language
}

actual fun regionNames(): List<Pair<String, String>> {
    val locale = appNsLocale()
    return NSLocale.ISOCountryCodes.filterIsInstance<String>().map { it to (locale.localizedStringForCountryCode(it) ?: it) }.sortedBy { it.second }
}
